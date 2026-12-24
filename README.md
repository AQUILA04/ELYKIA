# ELYKIA

Plateforme de gestion commerciale et financière pour la distribution de produits à crédit, la gestion de stock, les tontines et le suivi des opérations terrain (commerciaux, magasiniers, gestionnaires).

## Vue d'ensemble fonctionnelle

ELYKIA couvre le cycle de vie complet des opérations d'une organisation de vente à crédit :

- **Référentiels** : clients, localités, comptes, articles, utilisateurs et profils.
- **Stock commercial** : demandes de sortie, validation gestionnaire, livraison magasin, stock mensuel par commercial, retours.
- **Ventes** : crédits étalés, ventes comptant, recouvrements (mises journalières), rattrapage sur stock des mois antérieurs.
- **Stock tontine** : demandes, validation, livraison, stock annuel par commercial.
- **Tontines** : inscription membres, collectes, clôture de session, livraisons de fin d'année, rapports.
- **Caisse & comptabilité** : versements, billetage, rapport journalier par commercial, journée comptable.
- **Commandes, inventaires, BI** : modules complémentaires selon les profils.
- **Mobile (Ionic/Capacitor)** : application terrain pour les commerciaux (clients, ventes, synchronisation).

### Profils utilisateurs principaux

| Profil | Rôle typique |
|--------|----------------|
| Gestionnaire | Validation, supervision, rapports, paramétrage |
| Commercial (promoteur) | Clients, ventes, collectes, stock terrain |
| Magasinier | Livraisons et réceptions stock |
| Secrétaire / Admin | Configuration, utilisateurs |

## Structure technique du dépôt

```
ELYKIA/
├── backend/              # API REST Spring Boot 4 / Spring Modulith (Java 25, PostgreSQL)
├── frontend/             # Interface web Angular 18 (administration)
├── mobile/               # Application Ionic / Angular / Capacitor (Android)
├── customer-space/       # Espace client Angular 20 / Ionic 8 / Capacitor
├── deploy/               # Docker Compose, scripts de déploiement, monitoring
├── docs/                 # Documentation technique et changelog
├── user-guide/           # Guides utilisateur (HTML)
└── .github/workflows/    # CI, CD, E2E, build APK
```

### Stack

| Couche | Technologies |
|--------|--------------|
| Backend | Java 25, Spring Boot 4.2, Spring Modulith 2.2, Spring Security (JWT), JPA, PostgreSQL |
| Frontend web | Angular 18, Angular Material, ng-select, Playwright (E2E) |
| Mobile | Ionic, Angular, Capacitor, SQLite local |
| Infra | Docker, GitHub Actions, GHCR, Traefik (prod) |
| Stockage fichiers | MinIO (photos clients, rapports) |

## Prérequis développement

- **Java 25** + Maven 3.9+
- **Node.js 20** + npm
- **PostgreSQL 15** (base locale `oec`)
- **Android SDK** (uniquement pour le build mobile)
- Optionnel : **Docker** (MinIO local via `deploy/docker-compose.dev.yml`)

## Démarrage en mode développement

### 1. Base de données

Créer une base PostgreSQL locale alignée sur le profil `prod` du backend :

- Base : `oec`
- Utilisateur : `oec`
- Mot de passe : choisi localement, jamais commité

```bash
# Exemple (psql). Remplacer le mot de passe par une valeur locale.
CREATE DATABASE oec;
CREATE USER oec WITH PASSWORD 'choisir-un-mot-de-passe';
GRANT ALL PRIVILEGES ON DATABASE oec TO oec;
```

Avant de lancer le backend, exporter au minimum :

```bash
export SPRING_DATASOURCE_PASSWORD='le-mot-de-passe-choisi'
export JWT_SECRET="$(openssl rand -base64 48)"
export MINIO_ACCESS_KEY=minioadmin
export MINIO_SECRET_KEY=minioadmin
```

`JWT_SECRET` signe les sessions. Une nouvelle valeur déconnecte les utilisateurs déjà connectés.

### 2. Backend (port 8081)

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

Vérification : [http://localhost:8081/actuator/health](http://localhost:8081/actuator/health)

Optionnel — MinIO local (photos, rapports) :

```bash
docker compose -f deploy/docker-compose.dev.yml up -d
```

Variables MinIO à définir pour le backend (voir commentaires dans `deploy/docker-compose.dev.yml`).

### 3. Frontend web (port 4200)

```bash
cd frontend
npm install --legacy-peer-deps
npm start
```

Application : [http://localhost:4200](http://localhost:4200)

L'URL API est configurée dans `frontend/src/environments/environment.ts` (`http://localhost:8081`).

Les comptes d’amorçage (`ges003`, `mag001`, `COM020`, …) ne sont créés que si `SECURITY_CONFIG_AUTO_INITIALIZE_ENABLED=true` et `LOCAL_SEED_PASSWORD` sont définis. Le profil `prod` désactive cet amorçage.

### 4. Mobile

```bash
cd mobile
npm install --legacy-peer-deps
npm start          # navigateur (ionic serve)
# ou
npx ionic capacitor run android   # émulateur / appareil
```

Configurer l'URL API dans `mobile/src/environments/environment.ts`.

## Tests E2E (web admin)

Les tests Playwright valident les parcours métier de l'interface web. Documentation complète : **[`docs/README_E2E_TEST.md`](docs/README_E2E_TEST.md)**.

### Lancement manuel rapide

```bash
# Terminal 1 — backend (voir ci-dessus)
# Terminal 2 — optionnel si Playwright démarre le frontend automatiquement

cd frontend
npm install --legacy-peer-deps
npx playwright install chromium

npm run test:e2e:smoke      # tests rapides (~30 s)
npm run test:e2e:golden     # parcours complet 31 étapes (~3 min)
npm run test:e2e            # tous les projets
```

Si le frontend tourne déjà sur le port 4200 :

```bash
# Linux / macOS
E2E_SKIP_WEB_SERVER=1 npm run test:e2e:golden

# PowerShell
$env:E2E_SKIP_WEB_SERVER="1"; npm run test:e2e:golden
```

### CI

Le workflow **ELYKIA QA — E2E Web** (`.github/workflows/e2e.yml`) s'exécute après un déploiement TEST frontend ou backend réussi, en parallèle du CD APK mobile.

## Pipelines CI/CD

| Workflow | Déclencheur | Rôle |
|----------|-------------|------|
| `ci-detect.yml` | Push / PR (`main`, `develop`, `migration-develop`, `release/**`, push `prod/**`) | Pré-analyse des chemins ; lance uniquement les CI des stacks touchées |
| `ci-backend.yml` | Detect (push) ou PR si `backend/` change, hors seul `user-guide-index.json` | Tests backend + image GHCR |
| `ci-frontend.yml` | Detect (push) ou PR si `frontend/` ou `user-guide/` change | Tests frontend + image GHCR |
| `ci-mobile.yml` | Detect (push) ou PR si `mobile/` change | CI mobile (E2E + APK debug) |
| `ci-customer-space.yml` | Detect (push) ou PR si `customer-space/` change | CI espace client |
| `ci-website.yml` | Detect (push) ou PR si `website/` change | Image du site vitrine |
| `cd-backend.yml` / `cd-frontend.yml` / `cd-website.yml` | CI de la même stack réussi | Déploiement TEST (`main`) ou PROD (`prod/**`) ; promote manuel |
| `cd-customer-space-web.yml` | CI customer-space réussi | Déploiement web `clients[-test]` |
| `cd-customer-space-apk.yml` | CI customer-space réussi | APK signé MinIO, indépendant du web |
| `cd-mobile.yml` | CI mobile réussi | APK signé MinIO |
| `e2e.yml` | Après CD TEST frontend ou backend | Tests E2E Playwright (smoke + golden path) |

`migration-develop` : CI seulement, pas de CD.

Voir [`README-DEPLOY.md`](README-DEPLOY.md) pour le déploiement serveur.

## Documentation

| Document | Contenu |
|----------|---------|
| [`docs/README_E2E_TEST.md`](docs/README_E2E_TEST.md) | Tests E2E Playwright |
| [`docs/CHANGELOG.md`](docs/CHANGELOG.md) | Historique des versions |
| [`README-DEPLOY.md`](README-DEPLOY.md) | Déploiement Docker / Swarm |
| [`README-DOCKER-INSTALL.md`](README-DOCKER-INSTALL.md) | Installation Docker |
| [`backend/docs/`](backend/docs/) | API tontine, BI, migrations |
| [`user-guide/`](user-guide/) | Guides par profil |
| [`memory-bank/`](memory-bank/README.md) | Mémoire courte pour les agents Cursor (ne remplace pas ce README) |

## Licence

Projet propriétaire — usage interne Optimize / ELYKIA.
