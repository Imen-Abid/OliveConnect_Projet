# OliveConnect — Déploiement, configuration du serveur et gestion des accès

Ce document accompagne la mise en production d'OliveConnect. Une fois hébergé, le système est
accessible depuis n'importe quel navigateur à l'adresse `http://[nom-de-domaine-ou-IP]` (redirigée
automatiquement vers `https://`). Chaque utilisateur dispose d'un compte personnel et n'accède
qu'aux écrans et aux opérations autorisés par son profil.

Sommaire :

1. [Architecture](#1-architecture)
2. [Procédure de déploiement](#2-procédure-de-déploiement)
3. [Configuration du serveur](#3-configuration-du-serveur)
4. [Gestion des utilisateurs et des droits d'accès](#4-gestion-des-utilisateurs-et-des-droits-daccès)
5. [Exploitation : sauvegardes, supervision, mises à jour](#5-exploitation)
6. [Dépannage](#6-dépannage)

---

## 1. Architecture

```
            Navigateur (PC, tablette, smartphone)
                          │  HTTP :80 → redirection → HTTPS :443
                          ▼
┌──────────────────────── Serveur (Docker Compose) ────────────────────────┐
│  nginx         Serveur web + reverse proxy                                │
│                ├─ fichiers de l'application Angular (interface)           │
│                └─ /api/** → backend                                       │
│  backend       API REST Spring Boot 3 / Java 17 (sécurité JWT)  [interne] │
│  mongo         MongoDB 7 (replica set)                          [interne] │
│  mailpit       Serveur e-mail de démonstration           [127.0.0.1 seul] │
│  prometheus, grafana, nginx-exporter : supervision       [127.0.0.1 seul] │
└───────────────────────────────────────────────────────────────────────────┘
```

- **Seul Nginx est exposé** (ports 80 et 443). L'API et la base de données ne sont joignables
  qu'à l'intérieur du réseau Docker `oliveconnect_net`.
- Les outils d'administration (Mailpit, Prometheus, Grafana) n'écoutent que sur `127.0.0.1` du
  serveur : on y accède par un tunnel SSH (voir §5).

| Fichier | Rôle |
|---|---|
| `docker-compose.prod.yml` | Définition de toute la pile de production |
| `docker-compose.atlas.yml` | Variante : base hébergée sur MongoDB Atlas au lieu du conteneur `mongo` |
| `Dockerfile.backend` / `Dockerfile.frontend` | Construction des images de l'API et de l'interface + Nginx |
| `.env.prod.example` | Modèle de configuration (à copier en `.env.prod`) |
| `nginx/` | Configuration du serveur web (sécurité, performances) |
| `monitoring/` | Configuration Prometheus / Grafana |
| `scripts/` | Certificats, sauvegarde / restauration, vérification du déploiement |
| `db/seed/` | Données de démonstration (comptes des 6 profils) |

---

## 2. Procédure de déploiement

### 2.1 Prérequis

| Élément | Minimum conseillé |
|---|---|
| Serveur | Linux (Ubuntu 22.04/24.04) — ou Windows/macOS avec Docker Desktop pour un test local |
| Ressources | 2 vCPU, **4 Go de RAM**, 20 Go de disque |
| Logiciels | Docker Engine 24+ avec le plugin Docker Compose v2, Git |
| Réseau | Ports **80** et **443** ouverts en entrée (et 22 pour SSH) |

> Exemple d'hébergement : une machine virtuelle *Standard_B2s* (Ubuntu 24.04) sur Azure, avec
> une IP publique statique et les ports 22/80/443 autorisés dans le groupe de sécurité réseau.

### 2.2 Installer Docker (serveur Ubuntu)

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER      # puis se déconnecter / reconnecter
docker --version && docker compose version
```

### 2.3 Récupérer le projet

```bash
git clone -b livraison <url-du-dépôt> oliveconnect
cd oliveconnect
```

### 2.4 Configurer l'environnement

```bash
cp .env.prod.example .env.prod
nano .env.prod
```

Valeurs **obligatoires** à modifier (détail de chaque variable au §3.1) :

```ini
JWT_SECRET=<résultat de : openssl rand -base64 48>
MONGO_PASSWORD=<mot de passe fort>
APP_CORS_ALLOWED_ORIGINS=https://<nom-de-domaine-ou-IP>
APP_FRONTEND_URL=https://<nom-de-domaine-ou-IP>
GRAFANA_ADMIN_PASSWORD=<mot de passe fort>
```

`.env.prod` contient des secrets : il est exclu de Git (`.gitignore`) et ne doit jamais être partagé.

### 2.5 Générer le certificat HTTPS

```bash
chmod +x scripts/*.sh
./scripts/generate-certs.sh          # Windows : .\scripts\generate-certs.ps1
```

Le script crée un certificat **auto-signé** dans `nginx/certs/` (le navigateur affiche un
avertissement la première fois : *Avancé → Continuer*). Pour un certificat reconnu, voir §3.4.

### 2.6 Démarrer l'application

```bash
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

Le premier démarrage compile l'API (Maven) et l'interface (Angular) : 5 à 10 minutes. Les
démarrages suivants prennent quelques secondes. Vérifier l'état :

```bash
docker compose -f docker-compose.prod.yml ps
```

Tous les services doivent être `Up` / `healthy`. Le conteneur `mongo-init` s'arrête volontairement
après avoir initialisé le replica set (état `Exited (0)` normal).

### 2.7 Charger les données de démonstration (facultatif)

```bash
docker cp db/seed oliveconnect-prod-mongo:/tmp/seed
docker exec oliveconnect-prod-mongo mongorestore \
  -u oliveconnect -p "<MONGO_PASSWORD>" --authenticationDatabase admin \
  --db oliveconnect --drop /tmp/seed
```

`--drop` remplace les collections existantes par celles du jeu de démonstration. Les comptes
créés sont listés au §4.4.

### 2.8 Vérifier le déploiement

```bash
./scripts/verify-deployment.sh       # Windows : .\scripts\verify-deployment.ps1
```

Le script contrôle les mesures de sécurité, de performance et de supervision et affiche
`[PASS]` / `[FAIL]` pour chacune. Ouvrir ensuite `http://<nom-de-domaine-ou-IP>` dans un
navigateur : la page d'accueil publique s'affiche.

---

## 3. Configuration du serveur

### 3.1 Variables d'environnement (`.env.prod`)

| Variable | Obligatoire | Description |
|---|---|---|
| `JWT_SECRET` | **oui** | Clé de signature des jetons de connexion (32 caractères minimum). Sans elle, l'API refuse de démarrer en profil `prod`. |
| `MONGO_USER` / `MONGO_PASSWORD` | oui | Identifiants du compte administrateur MongoDB du conteneur `mongo`. |
| `MONGODB_URI` | non | Si renseignée (ex. MongoDB Atlas), remplace la base locale. Démarrer alors avec `-f docker-compose.prod.yml -f docker-compose.atlas.yml`. |
| `APP_CORS_ALLOWED_ORIGINS` | oui | Origine autorisée à appeler l'API : `https://<domaine-ou-IP>` (ajouter `:port` si `HTTPS_PORT` ≠ 443). |
| `APP_FRONTEND_URL` | oui | Adresse publique utilisée dans les liens envoyés par e-mail (invitations). |
| `HTTP_PORT` / `HTTPS_PORT` | non | Ports publics (80 / 443 par défaut). À changer si un autre serveur web les occupe. |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS` | non | Serveur SMTP. Par défaut : Mailpit (e-mails capturés, non envoyés). |
| `APP_MAIL_FROM` | non | Expéditeur des e-mails. |
| `MAILPIT_PORT`, `PROMETHEUS_PORT`, `GRAFANA_PORT` | non | Ports locaux (127.0.0.1) des outils d'administration. |
| `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` | oui | Compte d'accès au tableau de supervision Grafana. |
| `JWT_EXPIRATION_MS` | non | Durée de validité d'une session (défaut : 28 800 000 ms = 8 heures). |

### 3.2 Envoi réel des e-mails

Les e-mails (code de vérification à l'inscription, lien d'invitation) partent par défaut vers
Mailpit. Pour un envoi réel, par exemple avec Gmail (mot de passe d'application) :

```ini
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=adresse@gmail.com
MAIL_PASSWORD=<mot de passe d'application>
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS=true
APP_MAIL_FROM=OliveConnect <adresse@gmail.com>
```

puis relancer : `docker compose --env-file .env.prod -f docker-compose.prod.yml up -d`.
Le service `mailpit` peut alors être retiré de `docker-compose.prod.yml`.

### 3.3 Serveur web Nginx

La configuration est découpée en fichiers dans `nginx/snippets/`, chacun correspondant à une mesure :

**Sécurité**

| Mesure | Fichier |
|---|---|
| HTTPS obligatoire (redirection 80 → 443), TLS 1.2/1.3 uniquement | `sec-ssl-tls.conf`, `templates/https-redirect.conf.template` |
| En-têtes de sécurité : HSTS, `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy`, CSP | `sec-headers.conf` |
| Limitation de débit : connexion 10 req/min, inscription 10 req/min, API 30 req/s par IP | `sec-rate-limit-*.conf` |
| Blocage des fichiers sensibles (`.env`, `.git`…) et des routes internes (`/actuator/prometheus`) | `sec-block-sensitive.conf` |
| Masquage de la version de Nginx | `sec-hide-signature.conf` |

**Performances**

| Mesure | Fichier |
|---|---|
| Compression gzip | `perf-gzip.conf` |
| Cache navigateur longue durée des fichiers statiques | `perf-static-cache.conf` |
| Micro-cache des réponses API publiques | `perf-microcache-*.conf` |

### 3.4 Nom de domaine et certificat reconnu (facultatif)

1. Faire pointer un nom de domaine vers l'IP du serveur (enregistrement DNS `A`). Un
   sous-domaine gratuit est possible (ex. DuckDNS).
2. Obtenir un certificat Let's Encrypt :
   ```bash
   docker compose -f docker-compose.prod.yml stop nginx
   sudo apt install -y certbot
   sudo certbot certonly --standalone -d <domaine>
   sudo cp /etc/letsencrypt/live/<domaine>/fullchain.pem nginx/certs/oliveconnect.crt
   sudo cp /etc/letsencrypt/live/<domaine>/privkey.pem   nginx/certs/oliveconnect.key
   docker compose --env-file .env.prod -f docker-compose.prod.yml up -d
   ```
3. Mettre à jour `APP_CORS_ALLOWED_ORIGINS` et `APP_FRONTEND_URL` avec `https://<domaine>`.

### 3.5 Pare-feu

Seuls les ports 22 (SSH), 80 et 443 doivent être ouverts. Sur Ubuntu :

```bash
sudo ufw allow 22,80,443/tcp && sudo ufw enable
```

Sur un cloud (Azure, AWS…), ouvrir les mêmes ports dans le groupe de sécurité réseau.
**Ne jamais ouvrir** les ports 27017 (MongoDB), 8081 (API), 3000, 8025 et 9090.

---

## 4. Gestion des utilisateurs et des droits d'accès

### 4.1 Principe

- Chaque utilisateur se connecte avec **son adresse e-mail et son mot de passe personnel**.
  Les mots de passe sont stockés hachés (**BCrypt**), jamais en clair.
- À la connexion, l'API délivre un **jeton JWT** signé, valable 8 heures, qui contient le rôle
  de l'utilisateur. Chaque requête est vérifiée côté serveur.
- Les droits sont contrôlés **à deux niveaux** :
  - **Interface** : chaque profil ne voit que son menu ; une URL d'un autre espace affiche
    *Erreur 403 — Droits insuffisants* (gardes de routes Angular).
  - **API** (le contrôle qui fait foi) : chaque opération est protégée par
    `@PreAuthorize("hasRole(...)")` dans Spring Security. Un appel non autorisé est refusé
    (HTTP 401 sans jeton, 403 avec un rôle insuffisant), même en contournant l'interface.
- Un compte **désactivé** ne peut plus se connecter.

### 4.2 Les six profils et leurs droits

| Profil (rôle) | Espace | Droits principaux |
|---|---|---|
| **Visiteur** (sans compte) | `/`, `/carte`, `/inscription`, `/aide` | Consulter la page d'accueil et la carte publique des vergers, demander une inscription agriculteur |
| **Agriculteur** (`AGRICULTEUR`) | `/agri/...` | Gérer ses vergers, signaler une maturité ou un problème (géolocalisé), créer / modifier / annuler ses demandes de récolte, suivre leur avancement et ses notifications |
| **Responsable de collecte** (`RESPONSABLE_COLLECTE`) | `/rc/...` | Traiter les alertes terrain, suivre la maturité des vergers, valider ou refuser les demandes, planifier / réorganiser / annuler les tournées, demander des ressources, consulter capacités des pressoirs, performances et bilans (PDF/CSV) |
| **Responsable logistique** (`RESPONSABLE_LOGISTIQUE`) | `/rl/...` | Gérer ouvriers, tracteurs, bennes et équipements (création, indisponibilité, historique), affecter les ressources aux tournées, résoudre les incidents |
| **Chef d'équipe** (`CHEF_EQUIPE`) | `/ce/...` | Consulter ses tournées et la feuille de route, démarrer / clôturer une tournée, déclarer l'avancement verger par verger et les quantités, signaler des incidents |
| **Responsable pressoir** (`RESPONSABLE_PRESSOIR`) | `/rp/...` | Suivre la capacité de son pressoir, réceptionner les livraisons (pesée par verger ou globale, qualité), refuser une livraison, éditer bons de réception PDF et exports CSV |
| **Administrateur** (`ADMINISTRATEUR`) | `/admin/...` | Instruire les demandes d'inscription, créer / activer / désactiver les comptes de tous les profils, gérer le référentiel des pressoirs, superviser les sources de données externes (météo, capteurs) |

Tous les profils connectés ont aussi accès à **Mes notifications**, **Mon profil** et **Aide & visite guidée**.

### 4.3 Cycle de vie d'un compte

**a) Agriculteur — inscription en libre-service**

1. Sur `/inscription`, le candidat saisit ses coordonnées et un mot de passe (8 caractères min.).
2. Il reçoit par e-mail un **code à 6 chiffres** (valable 15 minutes, 5 essais maximum ;
   une demande non vérifiée est supprimée automatiquement après 24 h).
3. Une fois le code saisi, la demande passe **EN_ATTENTE** de validation.
4. L'administrateur l'**accepte** (le compte est créé avec le rôle `AGRICULTEUR` et un numéro
   d'adhérent) ou la **refuse** dans *Demandes inscription*.
5. L'agriculteur se connecte avec l'e-mail et le mot de passe choisis à l'étape 1.

**b) Personnel de la coopérative — compte créé par l'administrateur**

1. *Comptes utilisateurs → Créer un compte* : choisir le rôle, saisir nom, prénom, e-mail,
   téléphone (et matricule pour un chef d'équipe, numéro d'adhérent pour un agriculteur).
2. L'utilisateur reçoit un **lien d'invitation** par e-mail (valable 72 heures).
3. En ouvrant le lien (`/activer-compte`), il **choisit lui-même son mot de passe** :
   l'administrateur ne connaît jamais les mots de passe.
4. Lien expiré ou e-mail perdu : bouton **Renvoyer l'invitation**.

**c) Désactiver / réactiver un compte**

Dans *Comptes utilisateurs*, rechercher l'utilisateur puis **Désactiver** (départ, abus…) ou
**Activer**. La désactivation bloque immédiatement toute nouvelle connexion, sans supprimer
l'historique de l'utilisateur.

### 4.4 Comptes de démonstration (données `db/seed`)

Mot de passe commun : **`Demo@2026`**

| Profil | E-mail |
|---|---|
| Administrateur | `admin@oliveconnect.tn` |
| Responsable de collecte | `karim.mansour@oliveconnect.tn` |
| Agriculteur | `mouldi.trabelsi@oliveconnect.tn` |
| Chef d'équipe | `sami.gharbi@oliveconnect.tn` |
| Responsable logistique | `amel.jlassi@oliveconnect.tn` |
| Responsable pressoir | `hedi.bensalah@oliveconnect.tn` |

> En production réelle, désactiver ou supprimer ces comptes de démonstration et créer les
> vrais comptes via l'administrateur.

---

## 5. Exploitation

### 5.1 Sauvegardes et restauration

```bash
./scripts/backup-mongo.sh                                   # crée backups/oliveconnect-<date>.archive.gz
./scripts/restore-mongo.sh backups/oliveconnect-<date>.archive.gz
```

Le script conserve les 7 sauvegardes les plus récentes. Sauvegarde quotidienne automatique
(cron, tous les jours à 2 h) :

```bash
crontab -e
0 2 * * * cd /home/<utilisateur>/oliveconnect && ./scripts/backup-mongo.sh >> backups/cron.log 2>&1
```

### 5.2 Supervision

Prometheus collecte les métriques de l'API et de Nginx ; Grafana les affiche. Depuis votre
poste, ouvrir un tunnel SSH puis le navigateur :

```bash
ssh -L 3000:localhost:3000 -L 8025:localhost:8025 <utilisateur>@<IP-du-serveur>
```

- Grafana : http://localhost:3000 (identifiants `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD`)
- Mailpit : http://localhost:8025 (e-mails capturés, si aucun SMTP réel n'est configuré)
- Santé de l'API : `https://<domaine-ou-IP>/actuator/health`

### 5.3 Journaux

```bash
docker compose -f docker-compose.prod.yml logs -f backend     # API
docker compose -f docker-compose.prod.yml logs -f nginx       # serveur web
ls nginx/logs/                                                # access.log / error.log persistants
```

### 5.4 Mise à jour de l'application

```bash
./scripts/backup-mongo.sh
git pull
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

### 5.5 Arrêt

```bash
docker compose -f docker-compose.prod.yml down        # arrête, conserve les données
```

Les données MongoDB sont dans le volume Docker `oliveconnect_mongo-prod-data` ; `down -v`
**supprimerait** ce volume.

---

## 6. Dépannage

| Symptôme | Cause probable / solution |
|---|---|
| `ports are not available` au démarrage | Un autre serveur web (Apache, IIS, XAMPP) occupe 80/443 : l'arrêter, ou définir `HTTP_PORT`/`HTTPS_PORT` dans `.env.prod` (et ajouter le port dans les deux URL). |
| L'API redémarre en boucle | `docker compose logs backend` : `JWT_SECRET` absent/trop court, ou MongoDB injoignable. |
| Erreur CORS dans le navigateur | `APP_CORS_ALLOWED_ORIGINS` doit être exactement l'adresse affichée dans la barre du navigateur (schéma, domaine, port). |
| *429 Too Many Requests* | Limitation de débit Nginx : trop de tentatives de connexion depuis la même IP ; attendre une minute. |
| Aucun e-mail reçu | Sans SMTP configuré, les e-mails sont dans Mailpit (§5.2). Sinon vérifier les variables `MAIL_*`. |
| Lien d'invitation expiré | L'administrateur clique sur *Renvoyer l'invitation*. |
| Avertissement de certificat | Normal avec le certificat auto-signé ; utiliser Let's Encrypt (§3.4). |
