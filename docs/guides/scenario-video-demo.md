# Scénario de la vidéo de démonstration — OliveConnect

Durée cible : **12 à 15 minutes**. Résolution : 1920×1080. Langue : français.

## Fil conducteur (scénario nominal)

> Une campagne de récolte à la coopérative oléicole de Sfax : **un nouvel agriculteur s'inscrit,
> son verger arrive à maturité, sa demande de récolte est validée, une tournée est planifiée et
> équipée, l'équipe récolte sur le terrain, les olives sont pesées au pressoir, et chacun suit le
> résultat sur son tableau de bord.**

Chaque profil n'intervient qu'une fois, dans l'ordre réel du processus :

```
Visiteur → Agriculteur → Administrateur → Agriculteur → Resp. Collecte → Resp. Logistique
        → Chef d'équipe → Resp. Pressoir → Agriculteur / Resp. Collecte / Administrateur (bilan)
```

## Préparation (avant d'enregistrer)

1. Lancer la stack : `docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build`
   puis charger les données de démo (`db/seed`).
2. Vérifier : `./scripts/verify-deployment.ps1` (tout doit être `[PASS]`).
3. Préparer les comptes de démonstration (un par profil) et les noter ici :

| Profil | E-mail | Mot de passe |
|---|---|---|
| Administrateur | admin@oliveconnect.tn | … |
| Responsable collecte | … | … |
| Responsable logistique | … | … |
| Chef d'équipe | … | … |
| Responsable pressoir | … | … |
| Agriculteur (nouveau) | créé pendant la vidéo, ex. `agri.demo@…` | … |

4. **Navigateur** : Chrome, zoom 110 %, barre de favoris masquée, une **fenêtre privée par
   profil** (ou des profils Chrome différents) pour changer de rôle sans se déconnecter.
5. Ouvrir Mailpit (`http://localhost:8025`) dans un onglet : il affiche le code de vérification
   et les liens d'invitation.
6. Couper les notifications Windows (mode *Ne pas déranger*).

**Outils gratuits** : enregistrement avec **OBS Studio** ou **Xbox Game Bar** (`Win + Alt + R`) ;
montage, sous-titres et musique avec **Clipchamp** (fourni avec Windows 11).
Conseil : enregistrer **une séquence par scène**, puis assembler au montage.

---

## Scènes

### Scène 0 — Introduction (≈ 30 s)
- **Écran** : page d'accueil publique `/`.
- **Voix off** : « OliveConnect est la plateforme de la coopérative oléicole de Sfax. Elle
  coordonne toute la chaîne de récolte : de la maturité des vergers jusqu'à la pesée au
  pressoir, avec six profils d'utilisateurs. Suivons une campagne complète. »

### Scène 1 — Visiteur : découverte publique (≈ 45 s)
| Action | Ce qu'on montre |
|---|---|
| Ouvrir **Carte** (`/carte`) | Carte des vergers |
| Cliquer **Ma position GPS** | Vergers triés **par proximité** |
| Ouvrir **Aide** (`/aide`) | Centre d'aide accessible sans compte |

### Scène 2 — Inscription d'un agriculteur (≈ 1 min 15)
| Action | Ce qu'on montre |
|---|---|
| **Inscription** (`/inscription`) : remplir le formulaire | Demande d'inscription agriculteur |
| Onglet Mailpit : ouvrir l'e-mail, copier le **code à 6 chiffres** | Vérification de l'adresse e-mail |
| Saisir le code | Demande envoyée, **en attente de validation** |
| Tenter de se connecter | Accès refusé tant que l'admin n'a pas validé (sécurité) |

### Scène 3 — Administrateur : validation et comptes (≈ 1 min 30)
| Action | Ce qu'on montre |
|---|---|
| Connexion admin → **Tableau de bord** | Vue globale de la coopérative |
| **Inscriptions** → **Accepter** la demande | Instruction des demandes d'adhésion |
| **Comptes** → Rechercher l'agriculteur | Compte actif, rôle attribué |
| Montrer **Activer / Désactiver**, **Renvoyer l'invitation** | Gestion des droits d'accès |
| *(Option)* créer un compte interne → lien d'invitation dans Mailpit → `/activer-compte` | Le collaborateur choisit lui-même son mot de passe |

### Scène 4 — Agriculteur : verger, maturité, demande de récolte (≈ 2 min)
| Action | Ce qu'on montre |
|---|---|
| Connexion agriculteur → **Tableau de bord** | « Bonjour, … », synthèse personnelle |
| **Mes vergers** : consulter / **Modifier** un verger | Gestion du verger (surface, localisation) |
| **Alertes** → **Détecter GPS** → **Signaler Maturité** | Signalement de terrain géolocalisé |
| **Collectes** → nouvelle demande → **Enregistrer** | Demande de récolte créée (statut *en attente*) |

### Scène 5 — Responsable de collecte : arbitrage et planification (≈ 2 min 30)
| Action | Ce qu'on montre |
|---|---|
| **Alertes** → **Prendre en charge** l'alerte de maturité | Traitement des alertes terrain |
| **Vergers** → **Mesures maturité** du verger | Indices de maturité (capteurs / météo) |
| **Demandes** → **Valider** la demande | Arbitrage des demandes de récolte |
| **Pressoirs** → filtrer **≥ kg** | Capacité des pressoirs et bennes disponibles |
| **Tournées** → **Planifier une tournée** (date, vergers, pressoir) | Planification de la tournée |
| **Demander des ressources** → **Envoyer** | Demande transmise à la logistique |

### Scène 6 — Responsable logistique : ressources et affectations (≈ 1 min 30)
| Action | Ce qu'on montre |
|---|---|
| **Tableau de bord** | Ressources, affectations, incidents |
| **Ressources** : filtres Tracteur / Benne / Ouvrier / Équipement | Parc matériel et humain |
| **Affectations** → calendrier **Cette semaine** | Équipe + tracteur + benne affectés à la tournée |
| *(Option)* **Signaler indisponible** puis **Remettre en service** | Cycle de vie d'une ressource |

### Scène 7 — Chef d'équipe : exécution sur le terrain (≈ 2 min)
| Action | Ce qu'on montre |
|---|---|
| **Mes tournées** → **Feuille de route PDF** | Document de terrain |
| **Démarrer la tournée** → **Commencer la récolte** sur le verger | Suivi en temps réel |
| **Envoyer le point d'avancement** | Remontée d'information |
| **Signaler l'incident** (ex. panne légère) puis **Résoudre** | Gestion des incidents |
| **Terminer ce verger** (quantité récoltée) → **Clôturer la tournée** | Fin de la collecte |

### Scène 8 — Responsable pressoir : réception et pesée (≈ 1 min 30)
| Action | Ce qu'on montre |
|---|---|
| **Tableau de bord** du pressoir (7 j / 30 j / saison) | Activité du pressoir |
| **Réceptions** → **Pesée par verger** → **Enregistrer** | Pesée de la livraison |
| **Bon PDF** | Bon de réception généré |
| **Export CSV** | Export des données |

### Scène 9 — Bilan et suivi (≈ 1 min 30)
| Profil | Action | Ce qu'on montre |
|---|---|---|
| Agriculteur | **Notifications**, puis **Collectes** | Il est informé à chaque étape ; sa demande est *terminée* avec la quantité pesée |
| Resp. collecte | **Performances**, puis **Tableau de bord → Bilan PDF** | Indicateurs de la campagne |
| Administrateur | **Sources externes** → **Historique Météo / Capteur** | Supervision des imports de données |
| Admin | **Pressoirs** | Référentiel et audit des réceptions |

### Scène 10 — Sécurité et déploiement (≈ 45 s)
- Agriculteur connecté qui tape `/admin/dashboard` dans l'URL → **page 403** : chaque profil ne
  voit que ses écrans.
- URL inexistante → **page 404**.
- *(Option)* Grafana : tableau de supervision (requêtes, temps de réponse).
- **Voix off de conclusion** : « En un seul outil, OliveConnect relie agriculteurs, logistique,
  équipes de terrain et pressoirs, accessible depuis n'importe quel navigateur, avec un compte
  personnel et des droits adaptés à chaque profil. »

---

## Checklist de couverture des fonctionnalités

- [ ] Public : accueil, carte et proximité GPS, aide, inscription avec code e-mail
- [ ] Admin : tableau de bord, inscriptions, comptes et invitation, pressoirs, sources externes
- [ ] Agriculteur : tableau de bord, vergers, alertes (maturité/problème), demandes de collecte
- [ ] Resp. collecte : alertes, vergers et maturité, demandes, pressoirs, tournées, performances, bilan PDF/CSV
- [ ] Resp. logistique : tableau de bord, ressources, affectations, incidents
- [ ] Chef d'équipe : tournée (démarrage, avancement, incident, clôture, PDF/CSV)
- [ ] Resp. pressoir : tableau de bord, réceptions, pesée, bon PDF, CSV
- [ ] Transversal : profil, notifications, 403/404
