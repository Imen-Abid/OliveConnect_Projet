# OliveConnect — Choix techniques : base de données, indexation et référencement

10 décembre 2026

## Contexte et périmètre

OliveConnect stocke ses données dans **MongoDB 7** (replica set `rs0`), accédé depuis **Spring Boot** via Spring Data MongoDB, avec un front **Angular** servi par **Nginx**. Ce document justifie trois choix : la base de données, la stratégie d'indexation et le référencement (SEO) de la partie publique.

Chaque choix est relié à une exigence du cahier des charges (ex. « recherche carte < 10 s », « agrégation sur les données massives ») et illustré par un extrait réel du dépôt. Les chemins cités sont relatifs à la racine du projet.

![Architecture des données · 4 couches + sauvegardes](images/architecture-donnees.png)

Une requête passe par Nginx (cache, compression) puis Spring Boot, qui interroge MongoDB uniquement via des champs indexés.

## Choix de la base de données : MongoDB

MongoDB a été retenu parce que les données d'OliveConnect sont hiérarchiques, polymorphes, géolocalisées et en partie des séries temporelles : un SGBD relationnel les aurait éclatées en nombreuses tables et jointures.

### Comparatif avec une base relationnelle

| Besoin du projet | Relationnel (PostgreSQL/MySQL) | MongoDB (retenu) |
| --- | --- | --- |
| Pesées rattachées à une réception (composition UML 1 → 0..*) | Table `pesees` + clé étrangère + jointure à chaque lecture | Sous-documents dans `Reception.pesees` : une seule lecture, écriture atomique sur le document |
| 6 profils d'utilisateurs (Agriculteur, ChefEquipe, RC, RL, RP, Admin) | Héritage simulé : table unique avec colonnes NULL, ou une table par profil + jointures | Une collection `utilisateurs`, champ `_class` lu automatiquement par Spring Data |
| 4 types de ressources (Ouvrier, Tracteur, Benne, Equipement) | Même problème d'héritage | Une collection `ressources`, champs propres à chaque type |
| Carte interactive des vergers (« recherche < 10 s ») | Extension PostGIS à installer et maintenir | Index `2dsphere` natif + `GeoJsonPoint` |
| Mesures météo / maturité importées en continu | Tables volumineuses, schéma rigide si une source ajoute un champ | Schéma souple, index composé `(source, date desc)` |
| Tableau de bord des pressoirs | `GROUP BY` SQL | Pipeline d'agrégation `$match` + `$group` côté serveur |
| Inscriptions abandonnées à purger | Tâche planifiée (cron) à écrire | Index TTL : MongoDB supprime seul les documents expirés |
| Transactions multi-documents | Natif | Natif depuis MongoDB 4.0 sur replica set (activé ici) |

### Arguments clés

1. **Modèle document = modèle objet.** Les entités Java (`@Document`) sont stockées telles quelles, sans couche ORM ni mapping de jointures.
2. **Géospatial natif.** La fonctionnalité phare (carte des vergers) repose sur `$near` avec index `2dsphere`, sans extension.
3. **Cohérence garantie quand il le faut.** Le replica set `rs0` active les transactions ACID (`@Transactional`) et le champ `@Version` empêche les mises à jour perdues (verrouillage optimiste).
4. **Évolutivité.** Les mesures externes peuvent croître fortement ; MongoDB supporte le sharding horizontal et Atlas permet de passer d'un cluster gratuit `M0` à un cluster plus grand sans changer le code.
5. **Partage d'équipe.** Une seule variable `MONGODB_URI` bascule entre le MongoDB local (Docker) et un cluster Atlas partagé.

### Configuration : le replica set rend les transactions possibles

Sans `MongoTransactionManager`, `@Transactional` serait ignoré silencieusement. Extrait de `src/main/java/com/oliveconnect/config/MongoConfig.java` :

```java
@Configuration
public class MongoConfig {

    @Bean
    MongoTransactionManager transactionManager(MongoDatabaseFactory dbFactory) {
        return new MongoTransactionManager(dbFactory);
    }
}
```

Connexion et création automatique des index (`src/main/resources/application.yml`) :

```yaml
spring:
  data:
    mongodb:
      uri: ${MONGODB_URI:mongodb://oliveconnect:oliveconnect@localhost:27017/oliveconnect?authSource=admin&replicaSet=rs0}
      auto-index-creation: true
```

Utilisation : accepter une demande d'inscription crée le compte **et** met à jour la demande dans une seule transaction (`DemandeInscriptionService.accepter`) :

```java
@Transactional
public Agriculteur accepter(String demandeId, String administrateurId) {
    DemandeInscription demande = trouverOuEchouer(demandeId);
    exigerEnAttente(demande);
    Agriculteur agriculteur = compteService.creerAgriculteurAvecMotDePasseHache(...);
    demande.setStatut(StatutDemandeInscription.ACCEPTEE);
    demande.setAdministrateurId(administrateurId);
    demandeInscriptionRepository.save(demande);
    return agriculteur; // les deux écritures réussissent ensemble ou pas du tout
}
```

## Modélisation des données (Spring Data MongoDB)

Le schéma compte 16 collections ; trois règles de modélisation guident le passage du diagramme de classes UML aux documents.

| Collection | Contenu | Règle appliquée |
| --- | --- | --- |
| `utilisateurs` | 6 profils (Agriculteur, ChefEquipe, RC, RL, RP, Admin) | Héritage polymorphe, champ `_class` |
| `ressources` | Ouvrier, Tracteur, Benne, Equipement | Héritage polymorphe |
| `sources_externes` | Capteurs, services météo, systèmes pressoir | Héritage polymorphe |
| `receptions` | Réception + liste de `pesees` | Composition → sous-documents embarqués |
| `vergers`, `demandes_recolte`, `alertes`, `tournees`, `affectations`, `incidents`, `pressoirs`, `notifications` | Entités métier | Référence manuelle par identifiant |
| `mesures_meteo`, `mesures_maturite` | Séries temporelles importées | Documents simples, index composé par date |
| `roles`, `demandes_inscription` | Rôles, inscriptions en attente | Référence manuelle ; TTL sur les inscriptions |

### Règle 1 — Embarquer quand la donnée n'a pas de vie propre

Une pesée n'existe que dans sa réception (composition UML). Elle est donc stockée **dans** le document `Reception` : pas de collection `pesees`, pas de jointure, et l'ajout d'une pesée est atomique.

```java
@Document(collection = "receptions")
public class Reception {
    @Id private String id;
    @Indexed private StatutReception statutReception;
    @Indexed private String pressoirId;
    @Indexed(unique = true, sparse = true) private String tourneeId;

    /** Sous-documents embarqués, pas de collection séparée. */
    private List<Pesee> pesees = new ArrayList<>();

    @Version private Long version; // verrouillage optimiste
}
```

### Règle 2 — Une collection par hiérarchie d'héritage

Les six profils partagent la collection `utilisateurs`. La connexion interroge le type de base ; Spring Data renvoie directement la bonne sous-classe grâce au champ `_class`.

```java
@Document(collection = "utilisateurs")
public abstract class Utilisateur {
    @Id private String id;
    @Indexed(unique = true) private String email;   // unique tous profils confondus
    @Indexed private String roleId;                  // référence manuelle, pas de @DBRef
    @Indexed(unique = true, sparse = true) private String invitationTokenHash;
}
```

### Règle 3 — Références manuelles plutôt que `@DBRef`

Les liens entre entités indépendantes (verger → agriculteur, réception → pressoir) sont des identifiants `String` indexés. `@DBRef` déclencherait une requête supplémentaire à chaque chargement ; l'identifiant indexé laisse le service décider quand charger l'objet lié.

### Verrouillage optimiste

Les entités modifiées en lecture-modification-écriture (`Reception`, `Tournee`, `Affectation`, `Alerte`, `DemandeRecolte`, `Pressoir`, `Ressource`) portent `@Version`. Deux pesées enregistrées simultanément sur la même réception ne peuvent plus s'écraser : la seconde échoue et est renvoyée en conflit HTTP 409 par `GlobalExceptionHandler`.

## Stratégie d'indexation

Chaque index du projet existe parce qu'une requête réelle d'un repository l'utilise : on indexe les champs filtrés ou triés, jamais « par précaution ». Sans index, MongoDB parcourt toute la collection (`COLLSCAN`) ; avec, il lit seulement les entrées utiles (`IXSCAN`).

### Principes retenus

1. **Indexer selon les requêtes, pas selon le modèle.** Chaque `@Indexed` est documenté par la méthode de repository et le cas d'usage (RC08, RP03…) qu'il sert.
2. **Index composé quand la requête filtre ET trie.** MongoDB n'utilise qu'un index par requête : `{utilisateurId: 1, dateEnvoi: -1}` filtre et trie en une seule passe, sans tri en mémoire.
3. **Préfixe d'index.** Un index composé `{vergerId, dateMesure}` sert aussi la requête `vergerId = ?` seule : on a donc supprimé les index simples devenus redondants (moins d'espace, écritures plus rapides).
4. **Contraintes d'intégrité dans la base.** Les index `unique`, `sparse` et partiels garantissent l'unicité même si deux requêtes arrivent en même temps, ce qu'un contrôle applicatif seul ne garantit pas.
5. **Création automatique et idempotente.** `auto-index-creation: true` crée les index au démarrage ; l'index partiel est créé par `RessourceIndexInitializer`.

### Inventaire des index et requêtes servies

| Collection | Index | Type | Requête / cas d'usage servi |
| --- | --- | --- | --- |
| `vergers` | `localisation` | `2dsphere` | `findByLocalisationNear` — carte interactive (< 10 s) |
| `vergers` | `statutVerger`, `agriculteurId` | simple | RC08 prioriser les vergers ; « mes vergers » |
| `alertes` | `localisation` | `2dsphere` | Alertes géolocalisées sur la carte |
| `alertes` | `statutAlerte`, `vergerId`, `responsableCollecteId` | simple | Listes d'alertes par statut / verger / RC |
| `notifications` | `{utilisateurId: 1, dateEnvoi: -1}` | composé | « Mes notifications », plus récentes d'abord |
| `notifications` | `{utilisateurId: 1, lu: 1}` | composé | Filtre non lues + badge compteur |
| `mesures_maturite` | `{vergerId: 1, dateMesure: -1}` | composé | Dernière mesure de maturité (RC08) |
| `mesures_meteo` | `{sourceId: 1, dateMesure: -1}` | composé | Dernière mesure météo par source |
| `utilisateurs` | `email` | unique | Connexion, unicité tous profils confondus |
| `utilisateurs` | `invitationTokenHash` | unique + sparse | Lien d'invitation (seuls les comptes en attente sont indexés) |
| `demandes_inscription` | `email` | unique | Une seule demande par adresse |
| `demandes_inscription` | `expireAt` | TTL (0 s) | Purge automatique des inscriptions non vérifiées |
| `receptions` | `tourneeId` | unique + sparse | Au plus une réception par tournée (UML 1 → 0..1) |
| `receptions` | `statutReception`, `pressoirId`, `responsablePressoirId` | simple | RP03 en attente ; RP07 historique ; agrégation RP10 |
| `pressoirs` | `responsableId` | unique | Un responsable pour un seul pressoir |
| `ressources` | `immatriculation` | unique + partiel | Plaque unique, uniquement pour les tracteurs |
| `ressources` | `typeRessource`, `statutRessource`, `disponibilite`… | simple | Ressources disponibles pour une tournée |
| `tournees` | `datePrevue`, `statutTournee`, `chefEquipeId` | simple | Planning du jour, tournées d'un chef d'équipe |

### Index géospatial `2dsphere` — la carte des vergers

Le diagramme UML modélisait la localisation comme une simple chaîne ; elle devient un `GeoJsonPoint` pour que MongoDB réponde à « vergers à moins de X km » via l'index, au lieu de calculer chaque distance en Java.

```java
@Document(collection = "vergers")
public class Verger {
    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint localisation;

    @Indexed private StatutVerger statutVerger; // RC08
    @Indexed private String agriculteurId;
}

// VergerRepository
List<Verger> findByLocalisationNear(Point point, Distance distance);

// VergerService — appel réel
vergerRepository.findByLocalisationNear(new Point(longitude, latitude),
        new Distance(rayonKm, Metrics.KILOMETERS));
```

### Index composés — les notifications

```java
@Document(collection = "notifications")
@CompoundIndexes({
    @CompoundIndex(name = "utilisateur_lu_idx",        def = "{'utilisateurId': 1, 'lu': 1}"),
    @CompoundIndex(name = "utilisateur_dateEnvoi_idx", def = "{'utilisateurId': 1, 'dateEnvoi': -1}")
})
public class Notification { ... }

// NotificationRepository : chaque méthode correspond à un index
List<Notification> findByUtilisateurIdOrderByDateEnvoiDesc(String utilisateurId); // utilisateur_dateEnvoi_idx
long countByUtilisateurIdAndLuFalse(String utilisateurId);                         // utilisateur_lu_idx
```

L'index simple sur `utilisateurId` a été supprimé : les deux index composés le couvrent par préfixe.

### Index partiel — plaque d'immatriculation

Ouvriers, bennes, équipements et tracteurs partagent la collection `ressources`. Un index unique classique considère « pas de plaque » comme une valeur et refuse donc la deuxième benne. L'index partiel n'inclut que les documents dont `immatriculation` est une chaîne.

```java
index.ensureIndex(new Index()
        .on("immatriculation", Sort.Direction.ASC)
        .named("immatriculation")
        .unique()
        .partial(PartialIndexFilter.of(
                new Document("immatriculation", new Document("$type", "string")))));
```

### Index TTL — purge automatique

```java
/** MongoDB supprime le document dès que cet instant est passé. */
@Indexed(expireAfter = "0s")
private Instant expireAt;
```

Une inscription dont l'e-mail n'est jamais vérifié disparaît seule et libère l'adresse. Une fois l'e-mail vérifié, `expireAt` passe à `null` et le document sort de la portée du TTL. Aucune tâche planifiée à écrire ni à surveiller.

### Preuve par `explain()` — commandes pour les captures

À exécuter dans `mongosh` (conteneur `oliveconnect-prod-mongo` ou Atlas). Le plan gagnant doit afficher `IXSCAN` / `GEO_NEAR_2DSPHERE` et un `totalDocsExamined` proche de `nReturned`.

```javascript
use oliveconnect

// 1. Lister les index créés automatiquement
db.vergers.getIndexes()
db.notifications.getIndexes()

// 2. Recherche géospatiale (carte) : attendu GEO_NEAR_2DSPHERE
db.vergers.find({ localisation: { $near: {
  $geometry: { type: "Point", coordinates: [10.18, 36.80] },
  $maxDistance: 20000 } } }).explain("executionStats")

// 3. Notifications triées : attendu IXSCAN utilisateur_dateEnvoi_idx, aucun SORT en mémoire
db.notifications.find({ utilisateurId: "<id>" }).sort({ dateEnvoi: -1 })
  .explain("executionStats")

// 4. Contre-exemple sans index : attendu COLLSCAN, docsExamined = taille de la collection
db.vergers.find({ superficie: { $gt: 5 } }).explain("executionStats")
```

Comparer les captures 3 et 4 montre l'effet de l'index : `IXSCAN` n'examine que les documents renvoyés, `COLLSCAN` les examine tous.

## Référencement (SEO)

Seules les pages publiques (`/`, `/carte`, `/inscription`, `/aide`) sont à référencer ; tout l'espace métier est derrière authentification et doit rester hors des moteurs. Le socle technique (HTTPS, HTTP/2, compression, cache, lazy loading) est en place ; les balises SEO éditoriales (description, robots.txt, sitemap) restent à ajouter.

### Ce qui est en place et pourquoi cela aide le référencement

| Élément | Où | Effet SEO |
| --- | --- | --- |
| HTTPS obligatoire, redirection `301` de HTTP | `nginx/nginx.conf` | HTTPS est un signal de classement Google ; le `301` transmet l'autorité sans contenu dupliqué HTTP/HTTPS |
| HTTP/2 + TLS 1.2/1.3 avec cache de session | `nginx/nginx.conf`, `sec-ssl-tls.conf` | Requêtes multiplexées : meilleur temps de chargement (Core Web Vitals) |
| Compression gzip (niveau 5) | `perf-gzip.conf` | JS/CSS/JSON 3 à 5 fois plus légers sur le réseau |
| Cache navigateur 1 an `immutable` sur les bundles hachés | `perf-static-cache.conf` + `outputHashing: all` | Visites suivantes quasi instantanées ; `index.html` en `no-cache` pour toujours servir la dernière version |
| Micro-cache 15 s sur `/api/vergers/recherche` | `perf-microcache-*.conf` | La carte publique répond depuis Nginx sans solliciter MongoDB à chaque visite |
| Lazy loading de chaque page (`loadComponent`) | `app.routes.ts` | Bundle initial réduit ; budget de 500 kB (avertissement) / 1 MB (erreur) |
| `<title>`, `viewport`, `theme-color`, manifest PWA | `index.html`, `manifest.webmanifest` | Titre affiché dans les résultats ; page adaptée au mobile (indexation mobile-first) |
| Fallback SPA `try_files … /index.html` | `nginx/nginx.conf` | Toutes les URL publiques répondent `200` au lieu de `404` |
| Pages techniques bloquées (`/actuator`, Swagger, fichiers `.env`/`.yml`) | `sec-block-sensitive.conf` | Aucune page technique ne peut être indexée |

Extrait — compression et cache des ressources statiques :

```nginx
gzip on;
gzip_comp_level 5;
gzip_types text/css application/javascript application/json image/svg+xml font/woff2;

location ~* \.(?:js|css|woff2?|svg|png|jpe?g|webp|ico)$ {
    add_header Cache-Control "public, max-age=31536000, immutable" always;
}
location = /index.html {
    add_header Cache-Control "no-store, no-cache, must-revalidate" always;
}
```

### Limites actuelles

- `index.html` déclare `lang="en"` alors que le contenu est en français : mauvais signal de langue pour les moteurs et les lecteurs d'écran.
- Aucune `meta description` ni balise Open Graph : Google génère un extrait au hasard et les partages (WhatsApp, Facebook) n'ont pas d'aperçu.
- Pas de `robots.txt` ni de `sitemap.xml`.
- Le titre est identique sur toutes les pages.
- Application rendue côté client (pas de SSR) : Google exécute le JavaScript, mais d'autres robots et les aperçus de partage ne voient qu'un `<app-root>` vide.

### Plan recommandé

1. **Langue et métadonnées de base** dans `frontend/src/index.html` :

```html
<html lang="fr">
<head>
  <title>OliveConnect – Collecte des olives, coopérative de Sfax</title>
  <meta name="description" content="Plateforme de la coopérative oléicole de Sfax : carte des vergers, demandes de récolte, suivi des collectes et des pressoirs.">
  <link rel="canonical" href="https://<domaine>/">
  <meta property="og:title" content="OliveConnect">
  <meta property="og:description" content="Gestion intelligente de la collecte des olives.">
  <meta property="og:type" content="website">
</head>
```

2. **Titre et description par page** avec les services `Title` et `Meta` d'Angular, déclarés dans les routes :

```typescript
// app.routes.ts
{ path: 'carte', title: 'Carte des vergers – OliveConnect',
  data: { description: 'Carte interactive des vergers de la coopérative de Sfax.' },
  loadComponent: () => import('./pages/public/carte-publique/carte-publique.component')
    .then(m => m.CartePubliqueComponent) },

// app.ts — mise à jour de la description à chaque navigation
this.router.events.pipe(filter(e => e instanceof NavigationEnd)).subscribe(() => {
  let r = this.route.snapshot; while (r.firstChild) r = r.firstChild;
  this.meta.updateTag({ name: 'description', content: r.data['description'] ?? DESCRIPTION_PAR_DEFAUT });
});
```

3. **`frontend/public/robots.txt`** : ouvrir les pages publiques, fermer l'espace métier et l'API.

```text
User-agent: *
Allow: /
Allow: /carte
Allow: /inscription
Allow: /aide
Disallow: /api/
Disallow: /agri/
Disallow: /rc/
Disallow: /rl/
Disallow: /rp/
Disallow: /ce/
Disallow: /admin/
Disallow: /login
Sitemap: https://<domaine>/sitemap.xml
```

4. **`frontend/public/sitemap.xml`** listant les 4 URL publiques.
5. **Pré-rendu (SSG)** des pages publiques avec `@angular/ssr` (`outputMode: "static"`) : le HTML arrive complet aux robots et aux aperçus de partage, sans serveur Node à exploiter. Les pages connectées restent en rendu client.
6. **Mesure** : audit Lighthouse (onglet SEO et Performance) avant / après, et soumission du sitemap dans Google Search Console.

## Performance, sécurité et sauvegarde des données

Les calculs lourds sont faits par MongoDB, l'accès à la base est fermé depuis l'extérieur et une sauvegarde compressée est restaurable en une commande.

### Agrégation côté serveur (RP10 « Consulter les performances »)

Au lieu de charger toutes les réceptions dans la JVM pour les additionner, un pipeline `$match` + `$group` calcule nombre, total et moyenne dans MongoDB. Le `$match` s'appuie sur l'index `pressoirId`.

```java
Aggregation aggregation = Aggregation.newAggregation(Reception.class,
        Aggregation.match(Criteria.where("pressoirId").is(pressoirId)
                .and("statutReception").is(StatutReception.CONFIRMEE.name())),
        Aggregation.group()
                .count().as("nombreReceptions")
                .sum("poidsNet").as("quantiteTotale")
                .avg("indiceMaturite").as("qualiteMoyenne"));
mongoTemplate.aggregate(aggregation, Reception.class, PerformancePressoir.class);
```

### Pagination de la liste des comptes

La recherche administrateur renvoie une `Page<Utilisateur>` bornée (`PageRequest` avec taille maximale) au lieu de toute la collection. Spring Data échappe les caractères regex du texte saisi, ce qui empêche une injection d'expression régulière.

### Sécurité de la base

| Mesure | Mise en œuvre | Risque évité |
| --- | --- | --- |
| Aucun port MongoDB publié en production | `docker-compose.prod.yml` : `mongo` joignable seulement sur le réseau Docker interne | Accès direct à la base depuis Internet |
| Authentification + `keyFile` du replica set | `mongod --replSet rs0 --keyFile /tmp/keyfile`, identifiants `MONGO_USER` / `MONGO_PASSWORD` | Connexion anonyme, nœud étranger dans le replica set |
| Secrets hors du dépôt | `.env.prod` ignoré par Git, modèle `.env.prod.example` | Fuite de `MONGODB_URI` sur GitHub |
| Aucun secret en clair en base | Mots de passe BCrypt, code e-mail BCrypt, jeton d'invitation SHA-256 | Exploitation d'une copie de la base |
| Base de test séparée | `oliveconnect_test` pour `mvn test` | Tests qui corrompent les données de l'équipe |

### Sauvegarde et restauration

`scripts/backup-mongo.ps1` (ou `.sh`) produit une archive `mongodump --gzip` horodatée et conserve les 7 plus récentes ; il fonctionne contre le MongoDB local comme contre Atlas selon `MONGODB_URI`.

```powershell
.\scripts\backup-mongo.ps1
.\scripts\restore-mongo.ps1 -ArchivePath .\backups\oliveconnect-AAAAMMJJ-HHMMSS.archive.gz
```

## Captures d'utilisation à joindre

Les extraits de code ci-dessus viennent du dépôt ; les captures d'écran ci-dessous prouvent le fonctionnement réel et sont à insérer sous chaque ligne.

| # | Capture | Où la prendre | Ce qu'elle prouve |
| --- | --- | --- | --- |
| 1 | Liste des 16 collections | MongoDB Compass ou `show collections` dans `mongosh` | Modèle document, une collection par agrégat |
| 2 | Un document `receptions` avec son tableau `pesees` | Compass, onglet Documents | Sous-documents embarqués (règle 1) |
| 3 | Deux documents `utilisateurs` de profils différents, champ `_class` visible | Compass | Héritage polymorphe (règle 2) |
| 4 | Onglet Indexes de `vergers`, `notifications`, `ressources` | Compass ou `getIndexes()` | Index `2dsphere`, composés, partiel créés automatiquement |
| 5 | `explain("executionStats")` de la recherche carte | `mongosh` (commande 2) | `GEO_NEAR_2DSPHERE`, pas de `COLLSCAN` |
| 6 | `explain` notifications vs contre-exemple sans index | `mongosh` (commandes 3 et 4) | `IXSCAN` vs `COLLSCAN`, documents examinés |
| 7 | Carte publique filtrée par rayon | Navigateur, page `/carte` | Requête géospatiale côté utilisateur |
| 8 | En-tête `X-Cache-Status: HIT` sur `/api/vergers/recherche` | Outils de développement, onglet Réseau | Micro-cache Nginx devant MongoDB |
| 9 | Tableau de bord performances d'un pressoir | Espace RP, tableau de bord | Résultat de l'agrégation `$group` |
| 10 | Rapport Lighthouse (Performance + SEO) | Chrome DevTools, onglet Lighthouse, sur `/` | Score de départ, puis après le plan SEO |
| 11 | Réponses gzip et `Cache-Control` d'un bundle JS | Onglet Réseau, en-têtes de réponse | Compression et cache 1 an |
| 12 | Exécution de `backup-mongo.ps1` et dossier `backups/` | Terminal | Sauvegarde horodatée, rétention 7 |

## Conclusion

- **MongoDB** correspond à la forme des données (compositions, héritages, géolocalisation, séries temporelles) sans renoncer aux transactions ACID grâce au replica set.
- **L'indexation** est pilotée par les requêtes : 2dsphere pour la carte, composés pour filtrer et trier en une passe, unique/sparse/partiel pour l'intégrité, TTL pour la purge ; chaque index se vérifie par `explain()`.
- **Le référencement** dispose d'un socle technique solide (HTTPS, HTTP/2, gzip, cache, lazy loading) ; les métadonnées, `robots.txt`, `sitemap.xml` et le pré-rendu des pages publiques sont les prochaines étapes.
