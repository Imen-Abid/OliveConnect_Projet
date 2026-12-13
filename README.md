# OliveConnect

Plateforme de gestion des récoltes d'olives de la coopérative oléicole de Sfax : de la maturité
des vergers jusqu'à la pesée au pressoir, avec six profils d'utilisateurs.

| Couche | Technologies |
|---|---|
| Interface | Angular 22 (TypeScript), cartes Leaflet / OpenStreetMap |
| API | Spring Boot 3.3, Java 17, Spring Security + JWT, Maven |
| Base de données | MongoDB 7 (replica set) |
| Serveur web | Nginx (HTTPS, en-têtes de sécurité, limitation de débit, cache, gzip) |
| Déploiement | Docker Compose ; supervision Prometheus + Grafana |

## Documentation

- **[Déploiement, configuration du serveur et gestion des utilisateurs et des droits d'accès](docs/DEPLOIEMENT-ET-ADMINISTRATION.md)** — document principal
- [Guide technique Nginx : sécurité, performances, supervision](docs/guides/deployment.md)
- [Architecture de la base de données](docs/guides/database-setup.md)
- [Choix techniques : base de données, indexation, référencement](docs/guides/choix-techniques-bdd-indexation-seo.md)

## Démarrage rapide

Prérequis : Docker (Docker Desktop sous Windows/macOS) et Git.

```bash
git clone -b livraison <url-du-dépôt> oliveconnect
cd oliveconnect
cp .env.prod.example .env.prod          # puis définir JWT_SECRET (32+ caractères) et les mots de passe
./scripts/generate-certs.sh             # Windows : .\scripts\generate-certs.ps1
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

Ouvrir ensuite **http://localhost** (redirigé vers https). Le chargement des données de
démonstration et la liste des comptes de test (mot de passe `Demo@2026`) sont décrits aux
sections 2.7 et 4.4 de la [documentation](docs/DEPLOIEMENT-ET-ADMINISTRATION.md).

## Profils

| Profil | Rôle dans l'application |
|---|---|
| Visiteur | Carte publique des vergers, demande d'inscription |
| Agriculteur | Vergers, signalements de maturité, demandes de récolte |
| Responsable de collecte | Arbitrage des demandes, planification et suivi des tournées |
| Responsable logistique | Ouvriers, matériel, affectations, incidents |
| Chef d'équipe | Exécution des tournées sur le terrain |
| Responsable pressoir | Réception, pesée et contrôle qualité |
| Administrateur | Comptes, droits d'accès, pressoirs, sources externes |

## Organisation du dépôt

```
src/                     API Spring Boot (controller / service / repository / entity) et tests
frontend/                Application Angular
nginx/                   Configuration du serveur web (fichiers de sécurité et de performance)
monitoring/              Prometheus et Grafana
scripts/                 Certificats, sauvegarde / restauration, vérification du déploiement
db/seed/                 Données de démonstration (mongodump)
docs/                    Documentation
docker-compose.prod.yml  Pile de production complète
docker-compose.atlas.yml Variante avec une base MongoDB Atlas
docker-compose.yml       MongoDB + Mailpit seuls, pour le développement local
```

## Développement local

Prérequis supplémentaires : JDK 17, Maven, Node.js 20+.

```bash
docker compose up -d                       # MongoDB + Mailpit (e-mails : http://localhost:8025)
mvn spring-boot:run                        # API : http://localhost:8081 (Swagger : /swagger-ui.html)
cd frontend && npm install && npm start    # interface : http://localhost:4200
mvn test                                   # tests (base dédiée oliveconnect_test)
```
