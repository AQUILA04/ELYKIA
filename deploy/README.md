README déploiement — ELYKIA
=================================

Ce dossier contient les scripts et les fichiers docker-compose pour déployer l'infrastructure ELYKIA (frontend, backend, base de données, **MinIO S3**) sur un serveur Ubuntu, en utilisant **Traefik** comme reverse proxy.

## Architecture de Déploiement

L'architecture repose sur un reverse proxy Traefik unique qui gère le routage et les certificats SSL Let's Encrypt pour deux environnements totalement isolés (`test` et `prod`).

```mermaid
graph TD
    Client(("Client Web / Mobile")) -->|HTTPS| CF[Cloudflare Proxy]
    CF -->|HTTPS| Traefik[Traefik v3 Reverse Proxy]
    
    subgraph VPS Ubuntu
        Traefik
        
        subgraph Stack Test
            FE_Test[Frontend Test]
            BE_Test[Backend Test]
            DB_Test[("Postgres Test")]
            MinIO_Test[("MinIO S3 Test")]
            FE_Test -.-> BE_Test
            BE_Test -.-> DB_Test
            BE_Test -.->|photos / rapports| MinIO_Test
        end
        
        subgraph Stack Prod
            FE_Prod[Frontend Prod]
            BE_Prod[Backend Prod]
            DB_Prod[("Postgres Prod")]
            MinIO_Prod[("MinIO S3 Prod")]
            FE_Prod -.-> BE_Prod
            BE_Prod -.-> DB_Prod
            BE_Prod -.->|photos / rapports| MinIO_Prod
        end

        subgraph Stack Tools
            PgAdmin[PgAdmin 4]
        end
    end
    
    Traefik -->|elykia-test.domain| FE_Test
    Traefik -->|elykia-test.domain/api| BE_Test
    Traefik -->|minio-test.domain| MinIO_Test
    
    Traefik -->|elykia.domain| FE_Prod
    Traefik -->|elykia.domain/api| BE_Prod
    Traefik -->|minio.domain| MinIO_Prod

    Traefik -->|db.domain| PgAdmin
    PgAdmin -.-> DB_Test
    PgAdmin -.-> DB_Prod
    
    classDef proxy fill:#f9f,stroke:#333,stroke-width:2px;
    classDef test fill:#eef,stroke:#333,stroke-width:1px;
    classDef prod fill:#fee,stroke:#333,stroke-width:1px;
    classDef tools fill:#efe,stroke:#333,stroke-width:1px;
    
    class Traefik proxy;
    class FE_Test,BE_Test,MinIO_Test,DB_Test test;
    class FE_Prod,BE_Prod,MinIO_Prod,DB_Prod prod;
    class PgAdmin tools;
```

## Structure du dossier
- `docker-compose.traefik.yml` - Compose pour le reverse proxy Traefik (à lancer une seule fois).
- `docker-compose.test.yml` - Compose Contabo test (FE/BE/DB, MinIO partagé common-infra).
- `docker-compose.prod.yml` - Compose Contabo prod (FE/BE/DB, MinIO partagé common-infra).
- `docker-compose.DO.yml` / `docker-compose.DO-test.yml` - Legacy DigitalOcean (MinIO embarqué), conservés pour historique.
- `docker-compose.tools.yml` - Compose pour les outils (PgAdmin 4).
- `docker-compose.dev.yml` - MinIO local pour le développement (ports 9000/9001, sans Traefik).
- `setup-server.sh` - Script de configuration initiale du serveur (création des dossiers, réseau Docker, templates `.env`, répertoires `photos/pending`).
- `setup-rclone.sh` - Installation de rclone et déploiement de `rclone.conf` (une seule fois, depuis `RCLONE_CONF`).
- `db_backup_upload.sh` - Compression et upload du backup prod vers Google Drive (après le cron du soir).
- `db_restore_from_drive.sh` - Reprise d'activité : télécharge le dernier backup prod depuis Drive et restaure via `import-db.sh`.
- `deploy.sh` - Script pour déployer frontend et/ou backend (`--only frontend|backend`) et enregistrer la release.
- `redeploy-stack.sh` - Relance en une commande toutes les stacks d'un environnement (principale, espace client web, site) avec les images déjà enregistrées dans `/opt/elykia/<env>/.env`.
- `rollback.sh` - Script pour revenir à une release précédente.
- `import-db.sh` - Script pour importer un dump SQL dans le container Postgres.
- `migrate-do-to-contabo.sh` - Migration DigitalOcean → Contabo (consommateur OCI + shared-traefik).
- `mirror-minio-do-to-contabo.sh` - Reprise mirror MinIO DO → OCI Contabo (objets seuls).
- `docker-compose.DO.yml` / `docker-compose.DO-test.yml` - Legacy DigitalOcean (MinIO embarqué).
- `CONTABO_MIGRATION.md` - Guide de migration Contabo.
- `VERTEX_AI_CONTABO.md` - Activation Elykia IA (Vertex AI Gemini 3.8 Flash) sur Contabo test/prod.
- `.env.contabo.test.example` / `.env.contabo.prod.example` - Templates `.env` Contabo (MinIO, OTEL, Vertex AI).
- `INSTRUCTION_SETUP.md` - Guide détaillé pour l'installation initiale du serveur.
- `INSTRUCTION_BOOTSTRAP.md` - Guide pour la création de l'utilisateur de déploiement et configuration CI/CD.

### Services par stack

| Service | Rôle | Dépend de |
|---------|------|-----------|
| **Traefik** | Reverse proxy HTTPS, certificats Let's Encrypt | — |
| **db** | PostgreSQL 15 | — |
| **minio** | Stockage S3 (photos clients + rapports mensuels PDF) | — |
| **backend** | API Spring Boot | `db` (healthcheck), `minio` (optionnel — fallback filesystem si indisponible) |
| **frontend** | Application Angular (Nginx) | `backend` |
| **pgadmin** | Interface d'admin PostgreSQL | `db` |

## Développement local (MinIO)

Pour tester les photos clients et les rapports mensuels sans Traefik :

```bash
# Depuis la racine du dépôt
docker compose -f deploy/docker-compose.dev.yml up -d

# Console web : http://localhost:19001  (minioadmin / minioadmin)
# API S3      : http://localhost:19000
```

Les ports **19000/19001** évitent les conflits courants avec d'autres services sur 9000. Pour forcer 9000/9001 si libres :
```bash
MINIO_API_PORT=9000 MINIO_CONSOLE_PORT=9001 docker compose -f deploy/docker-compose.dev.yml up -d
```

Configurer le backend local (Run Configuration ou variables d'environnement) :
```
MINIO_ENDPOINT=http://localhost:19000
MINIO_PUBLIC_URL=http://localhost:19000
```

Les buckets `elykia-clients` et `elykia-reports` sont créés automatiquement au démarrage du backend.

```bash
docker compose -f deploy/docker-compose.dev.yml down   # arrêter
docker compose -f deploy/docker-compose.dev.yml down -v  # arrêter + supprimer les données
```

## Processus de déploiement

### 1. Installation Initiale (Une seule fois)
Avant le premier déploiement, vous devez préparer le serveur. Consultez le fichier **`INSTRUCTION_SETUP.md`** pour les étapes détaillées (mise à jour Docker, exécution de `setup-server.sh`, configuration des mots de passe).

**Migration DigitalOcean → Contabo** (shared-traefik + optimize-common-infra déjà présents) : voir **`CONTABO_MIGRATION.md`** et le script `migrate-do-to-contabo.sh`.

### 2. Déploiement d'une version
Une fois le serveur configuré, le déploiement se fait via le script `deploy.sh` :

```bash
# Déployer l'environnement de test
./deploy.sh test ghcr.io/OWNER/ELYKIA-frontend:TAG ghcr.io/OWNER/ELYKIA-backend:TAG

# Déployer l'environnement de production
./deploy.sh prod ghcr.io/OWNER/ELYKIA-frontend:TAG ghcr.io/OWNER/ELYKIA-backend:TAG

# Déployer un seul service (l'autre image reste celle du .env)
./deploy.sh --only frontend prod ghcr.io/OWNER/ELYKIA-frontend:TAG
./deploy.sh --only backend prod '' ghcr.io/OWNER/ELYKIA-backend:TAG
```

> **Astuce :** Vous pouvez ajouter l'option `-fu` (ou `--force-update`) en tout premier paramètre pour forcer la mise à jour des scripts de déploiement (le dossier `deploy` complet) depuis GitHub avant de lancer le déploiement :
> `./deploy.sh -fu prod ghcr.io/OWNER/ELYKIA-frontend:TAG ghcr.io/OWNER/ELYKIA-backend:TAG`

### Relancer tout un environnement (sans nouvelle image)
Un promote d’une seule stack n’arrête plus TEST. Après un arrêt manuel (`cd-backend.yml`, action `stop_test`), relancer tout l’environnement en une commande, avec les images déjà enregistrées dans `/opt/elykia/<env>/.env` :

```bash
/opt/elykia/deploy/redeploy-stack.sh test
# avec mise à jour préalable des scripts deploy/ depuis GitHub :
/opt/elykia/deploy/redeploy-stack.sh -fu test
```

Le script enchaîne `deploy.sh <env>` (frontend / backend / db, avec réalignement des bind mounts et trace de release), `deploy-customer-space.sh <env>` si `CUSTOMER_SPACE_IMAGE` est défini, puis `deploy-website.sh <env>` si `WEBSITE_IMAGE` est défini (enregistré par chaque déploiement du site). Une stack jamais déployée sur l'environnement est simplement ignorée.

Avant `up -d`, `deploy.sh` (et `rollback.sh`) exécute `fix-backend-bind-mounts.sh` : les répertoires hôte `LOG_PATH` et `PHOTO_FALLBACK_PATH_HOST` sont `chown` vers **UID/GID 999** (`app` dans l’image Debian). L’entrypoint backend refait le même `chown` au démarrage du conteneur, puis passe sous l’utilisateur `app`. Ne pas poser `user:` dans le compose backend.

### 3. Rollback (en cas de problème)
```bash
# revenir au dernier déploiement précédent
./rollback.sh prod --last

# revenir à une release spécifique
./rollback.sh prod /opt/elykia/prod/releases/prod_20260427T120000Z.txt
```

## Importer un dump de la base de données
1) Copier le dump depuis votre machine locale vers le serveur :
```bash
scp /local/path/dump.sql.gz user@server:/tmp/dump.sql.gz
```

2) Se connecter au serveur et lancer l'import :
```bash
ssh user@server
# Usage: ./deploy/import-db.sh <env> <dump-path-on-server> [target-container]
# Examples:
# - restore using compose detection (preferred):
./deploy/import-db.sh test /tmp/dump.sql.gz
# - force a specific container (useful when multiple stacks exist):
./deploy/import-db.sh test /tmp/dump.sql.gz elykia-test-db-1
```

Le script `import-db.sh` :
- tente d'abord d'identifier le container cible via `docker compose -f docker-compose.<env>.yml` (service `db`)
- si aucune détection n'est possible, une logique heuristique essaie de choisir un container PostgreSQL approprié
- avant d'exécuter la restauration, le script crée automatiquement une sauvegarde de la base actuelle (via `db_backup.sh`, **sur le même container** que l'import)
- par défaut le script vous demandera une confirmation interactive avant de lancer la sauvegarde et la restauration ;
  pour lancer en mode non interactif (p.ex. dans un job automatisé), utilisez `NONINTERACTIVE=1`.

> **Fichiers `.env`** : les secrets (Postgres, `JWT_SECRET`, MinIO, Paygate, Notification Hub, `FIREBASE_API_KEY`) sont dans `/opt/elykia/test/.env` et `/opt/elykia/prod/.env` (pas dans Git). `JWT_SECRET` est obligatoire : sans lui le backend ne démarre pas. Le générer avec `openssl rand -base64 48`, une valeur par environnement. Ne pas réutiliser une clé déjà publiée dans Git. `FIREBASE_API_KEY` est la clé web du frontend admin ; sans elle la configuration à distance Firebase reste sur ses valeurs par défaut. Ne pas définir `SECURITY_CONFIG_AUTO_INITIALIZE_ENABLED` sur le VPS.

### Dépannage import / backup

| Symptôme | Cause probable | Action |
|---|---|---|
| `deploy/.env: No such file or directory` | Scripts `deploy/` obsolètes sur le serveur | `./update-deploy.sh` ou `git pull` puis recopier `deploy/` |
| `role "elykia_prod" does not exist` | `db_backup.sh` ciblait un autre container Postgres, ou variables héritées du shell parent | Mettre à jour les scripts ; passer le container explicitement : `./import-db.sh prod /path/dump elykia-prod-db-1` |
| Backend OK mais backup échoue | L'utilisateur Postgres du **volume** peut différer de celui dans `.env` (init au premier démarrage) | Les scripts relisent `POSTGRES_USER` depuis le container ; vérifier avec `docker exec elykia-prod-db-1 psql -U postgres -c '\du'` |
| Connexion / login échoue, conteneur `deploy-db-1` actif | Ancienne stack Compose projet `deploy` (avant split test/prod), souvent relancée par `elykia.service` | Arrêter la stack fantôme : `docker compose -f docker-compose.prod.yml down` (sans `--project-name`) ; désactiver ou corriger `/etc/systemd/system/elykia.service` pour utiliser `--project-name elykia-prod` |

Sauvegarde manuelle (même container que prod) :
```bash
cd /opt/elykia/deploy
./db_backup.sh prod elykia-prod-db-1
```

## Backups automatiques de la base
Un script `db_backup.sh` est fourni pour effectuer des sauvegardes de la base Postgres. Il est recommandé de planifier son exécution via `cron` sur le serveur hôte :

```cron
# Matin : sauvegarde locale uniquement
0 8 * * 1-6 cd /opt/elykia/deploy && /opt/elykia/deploy/db_backup.sh prod >> /var/log/elykia_db_backup.log 2>&1

# Soir : sauvegarde locale puis réplication sur Google Drive
0 19 * * 1-6 cd /opt/elykia/deploy && /opt/elykia/deploy/db_backup.sh prod >> /var/log/elykia_db_backup.log 2>&1 && /opt/elykia/deploy/db_backup_upload.sh >> /var/log/elykia_db_backup_upload.log 2>&1
```

### Réplication off-site (Google Drive via rclone)

Les sauvegardes du soir sont compressées (`.gz`) et uploadées vers **Mon Drive → ELYKIA → backup**. Les fichiers de plus de 30 jours sont supprimés automatiquement sur Drive.

**Configuration initiale (une seule fois)** — le secret `RCLONE_CONF` (contenu de `rclone.conf`) est déployé uniquement lors du setup :

```bash
# Nouveau serveur (avec init-server.sh)
sudo ./init-server.sh \
    --ssh-key "..." \
    --db-test "..." \
    --db-prod "..." \
    --traefik-user "admin" \
    --traefik-password "..." \
    --pgadmin-password "..." \
    --sftp-password "..." \
    --rclone-conf-file /chemin/vers/rclone.conf

# Serveur existant
cd /opt/elykia/deploy
sudo RCLONE_CONF="$(cat /chemin/vers/rclone.conf)" ./setup-rclone.sh
```

Test manuel de l'upload :
```bash
cd /opt/elykia/deploy
./db_backup_upload.sh
```

Restauration manuelle depuis le dernier backup Drive (incident) :
```bash
cd /opt/elykia/deploy
RCLONE_CONFIG=/home/deploy/.config/rclone/rclone.conf ./db_restore_from_drive.sh prod
# ou avec container explicite :
RCLONE_CONFIG=/home/deploy/.config/rclone/rclone.conf ./db_restore_from_drive.sh prod elykia-prod-db-1
```

## Monitoring et Alerting

### Contabo (production actuelle)

Observabilité via **optimize-common-infra** (ne pas démarrer le stack produit ci-dessous) :

| Couche | Où |
|--------|-----|
| UI | `https://grafana.optimizesolux.com` — dossiers **OptimizeSolux** (infra) + **Elykia** (métier) |
| Actuator | Job Prometheus OCI `elykia-backend` → `elykia-backend:8080/actuator/prometheus` |
| Conteneurs / logs | cAdvisor + Promtail → Loki (automatique sur le VPS) |
| Dashboard métier + alertes | Provisionnés dans common-infra (`deploy/observability/grafana/`) |

Après maj common-infra sur le VPS : `install.sh --force-update prometheus` puis `grafana`.

### Legacy DigitalOcean uniquement — `monitoring/`

Le dossier [`monitoring/`](monitoring/) + `docker-compose.monitoring.yml` est le **ancien** stack produit (Prometheus/Grafana/Loki ELYKIA sur `*.amenouveve-yaveh.com`). **Ne pas le lancer sur Contabo** (doublon / conflit avec OCI).

| Service | Description | Accès (DO only) |
|---|---|---|
| **Prometheus** | `/actuator/prometheus` + système | `prometheus.amenouveve-yaveh.com` |
| **Loki** / **Promtail** | Logs Docker | Interne |
| **Grafana** | Dashboards + alerting | `grafana.amenouveve-yaveh.com` |
| **Node Exporter** | CPU/RAM/disque | Interne |

```bash
# DO only — jamais sur Contabo
docker compose -f docker-compose.monitoring.yml --project-name elykia-monitoring --env-file /opt/elykia/monitoring/.env up -d
```

Les règles d’alerting métier (crédit / stock / tontine) vivent désormais aussi dans **common-infra** pour Contabo. Source historique : `monitoring/grafana/alerting/alertrules.yml`.

### Backend : métriques custom
Les métriques sont exposées via `io.micrometer:micrometer-registry-prometheus` :
- Package : `com.optimize.elykia.core.monitoring.BusinessMetricsPublisher`
- Endpoint : `GET /actuator/prometheus` (réseau Docker `optimizesolux-common` sur Contabo)

## Outils — PgAdmin 4

Un stack d'outils (`docker-compose.tools.yml`) met à disposition **PgAdmin 4** pour administrer les bases PostgreSQL via une interface web.

### Accès
| Service | URL | Identifiants |
|---|---|---|
| **PgAdmin 4** | `https://db.amenouveve-yaveh.com` | Définis dans `/opt/elykia/tools/.env` (`PGADMIN_DEFAULT_EMAIL` / `PGADMIN_DEFAULT_PASSWORD`) |

### Démarrage
```bash
# Démarrer la stack tools
docker compose -f docker-compose.tools.yml --project-name elykia-tools --env-file /opt/elykia/tools/.env up -d

# Arrêter
docker compose -f docker-compose.tools.yml --project-name elykia-tools --env-file /opt/elykia/tools/.env down
```

### Connexion aux bases de données
Une fois connecté à PgAdmin via le navigateur, ajoutez les serveurs avec ces paramètres :

| Environnement | Hôte | Port | Base | Utilisateur |
|---|---|---|---|---|
| **Test** | `elykia-test-db-1` | `5432` | `elykia_test_db` | `elykia_test` |
| **Prod** | `elykia-prod-db-1` | `5432` | `elykia_prod_db` | `elykia_prod` |

> Les mots de passe sont ceux définis dans `/opt/elykia/test/.env` et `/opt/elykia/prod/.env`.

### Configuration DNS requise
Ajoutez des enregistrements **A** dans Cloudflare (proxy activé — nuage orange) :
- `db` → IP du serveur
- `minio-test`, `minio-test-api` → IP du serveur (console et API S3 test)
- `minio`, `minio-api` → IP du serveur (console et API S3 prod)

## Espace client web (customer-space)

La version web de l'espace client est servie par une image nginx (`ghcr.io/<owner>/elykia-customer-space:<sha>`) derrière le Traefik partagé (réseau `traefik-public`, OCI).

| Environnement | URL | Compose | Projet Docker |
|---|---|---|---|
| **Test** | `https://clients-test.amenouveve-yaveh.com` | `docker-compose.customer-space-test.yml` | `customer-space-test` |
| **Prod** | `https://clients.amenouveve-yaveh.com` | `docker-compose.customer-space-prod.yml` | `customer-space-prod` |

- **Pipeline** : le CI customer-space publie l'image web ; `cd-customer-space-web.yml` la déploie via `deploy-customer-space.sh <env> <image>`. L'APK part dans `cd-customer-space-apk.yml`, en parallèle. La promotion web prod réutilise l'image TEST.
- **Play Console** (confidentialité et suppression de compte) : voir `customer-space/docs/PLAY_CONSOLE_ACCOUNT_DELETION.md`. URLs prod : `https://clients.amenouveve-yaveh.com/confidentialite` et `https://clients.amenouveve-yaveh.com/suppression-compte`.
- **URL d'API** : injectée au démarrage du conteneur dans `assets/env.js`. Priorité : secret CI `TEST_API_URL` / `PROD_API_URL` → `CUSTOMER_SPACE_API_URL` du `.env` → `API_URL` du `.env`. La valeur doit inclure `/api` (ex. `https://elykia-test.amenouveve-yaveh.com/api`).
- **CORS** : `deploy.sh` ajoute automatiquement `https://${CUSTOMER_SPACE_HOSTNAME}` (défaut `clients[-test]…`) à `SECURITY_ALLOWED_ORIGINS` dans `/opt/elykia/<env>/.env`.
- **Déploiement manuel** :

```bash
cd /opt/elykia
CUSTOMER_SPACE_API_URL=https://elykia-test.amenouveve-yaveh.com/api \
  ./deploy/deploy-customer-space.sh test ghcr.io/<owner>/elykia-customer-space:<sha>
```

### Configuration DNS requise
Ajoutez des enregistrements **A** dans Cloudflare (proxy activé — nuage orange, SSL/TLS **Full**) :
- `clients-test` → IP du serveur Contabo
- `clients` → IP du serveur Contabo

Le certificat est émis par le Traefik partagé (`certresolver=letsencrypt`, DNS-01 Cloudflare).

---

## CI / GitHub Actions — secrets nécessaires

Les pipelines sont séparés par stack : `ci-detect.yml` lance uniquement les CI des chemins touchés ; chaque CI réussi sur `main` (TEST) ou `prod/**` (PROD) déclenche son CD. L’espace client a deux CD parallèles (web et APK). Le promote se fait par livrable. `migration-develop` : CI seulement.

Pour l'intégration continue, configurez ces secrets dans GitHub :

**Secrets globaux :**
- `SSH_PRIVATE_KEY` : clé privée SSH pour se connecter au serveur.
- `SSH_KNOWN_HOSTS` : contenu de `ssh-keyscan your.server.com`.
- `GHCR_USERNAME` et `GHCR_TOKEN` : pour l'accès au registre d'images.
- `RCLONE_CONF` : contenu du fichier `rclone.conf` (OAuth Google Drive). Copié **une seule fois** sur le serveur via `setup-rclone.sh` lors de l'initialisation — non utilisé par la CI/CD.

**Secrets d'environnement (Environments : `test` et `prod`) :**
- `SERVER_USER` : utilisateur SSH (ex: root ou deploy).
- `SERVER_HOST` : IP ou domaine du serveur.
- `DEPLOY_PATH` : chemin racine de déploiement (ex: `/opt/elykia`).

**Variables d'environnement MinIO (fichiers `.env` test/prod) :**
| Variable | Description | Défaut |
|----------|-------------|--------|
| `MINIO_ROOT_USER` | Utilisateur admin MinIO | — |
| `MINIO_ROOT_PASSWORD` | Mot de passe admin MinIO | — |
| `MINIO_ENDPOINT` | URL interne du service MinIO | `http://minio:9000` |
| `MINIO_BUCKET` | Bucket photos clients | `elykia-clients` |
| `MINIO_REPORTS_BUCKET` | Bucket rapports mensuels PDF | `elykia-reports` |
| `MINIO_PUBLIC_URL` | URL publique des objets (via Traefik) | `https://minio-{env}-api.domaine.com` |
| `PHOTO_FALLBACK_PATH_HOST` | Chemin hôte du fallback outbox photos | `/opt/elykia/{env}/photos/pending` |