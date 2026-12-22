# Contexte technique

Versions lues le 2026-12-10 (branche `migration-develop`). En cas d’écart, les fichiers sources gagnent.

| Composant | Version | Fichier | Stack constatée |
|-----------|---------|---------|-----------------|
| Backend | 2.36.0 | `backend/pom.xml` (`optimize-elykia-core`) | **Java 25 (LTS)** (+ Project Leyden AOT Cache Docker), **Spring Boot 4.2.0**, **Spring Modulith 2.2.0** (20 modules DDD vérifiés en CI, `core/` supprimé), Spring Security 7.2 + **OAuth2 Resource Server & Authorization Server** (façade `SecurityAuthFacade` `JWT`/`HYBRID`/`OAUTH2`), Spring AI **2.1.0** (`google-genai`), JPA / Hibernate 7.4 (`BootstrapMode.LAZY` en `prod`), Jackson 3, Flyway 12.11 (`spring-boot-starter-flyway`), JJWT 0.13.0, MinIO 9.0.4 + `okhttp-jvm` 5.5.1, MapStruct 1.6.3, Lombok 1.18.48, springdoc 3.2.1 (désactivé en `prod`), iText 9.8.1 / html2pdf 6.3.4 / PDFBox 3.0.8 / POI 5.5.1, Testcontainers 2.0.5, JaCoCo 0.8.16 (seuil lignes global 0,46) |
| Frontend | 3.21.0 | `frontend/package.json` | **Angular 21 LTS (`21.2.26`)**, **bootstrap standalone (`app.config.ts` / `app.routes.ts` / `MainLayoutComponent`, ADR-001)**, OIDC/PKCE `S256` natif Web Crypto, **Material/CDK `21.2.14`** (`@angular/cdk/dialog` pour modales d'alerte), builder **`@angular/build:application` (esbuild/Vite)**, TypeScript `5.9.3`, control flow natif (`@if`/`@for`/`@switch`), `ngx-sonner` 3.1, `ng-select` 21, `ngx-permissions` 19, `ngx-spinner` 21, `ngx-toastr` 20, `ng2-charts` 10, `ng-apexcharts` 2.5, **Vitest 4.1** (`@angular/build:unit-test`), Playwright 1.60. `npm ci` strict (sans `--legacy-peer-deps`) |
| Mobile | 3.6.0 | `mobile/package.json` (+ `environment.ts` et `environment.prod.ts`) | **Angular 21 LTS (`21.2.26`)**, **Ionic 9 (`9.0.13`, Option 2B standalone `provideIonicAngular()` + `Ion*` + `addIcons()`, 0 `IonicModule`)**, **Capacitor 8.6.2** (`@capacitor/browser` + `@capacitor/app` pour PKCE Custom Tabs, `SystemBars` CSS Edge-to-Edge, `@capacitor-community/sqlite` 8.1.1, `sql.js@1.11.0` épinglé pour `jeep-sqlite@2.8.0`), builder **`@angular/build:application` (esbuild/Vite)**, **NgRx 21.1.1**, **Vitest 4.1** (`@angular/build:unit-test`), Playwright 1.60. `npm ci` strict (sans `--legacy-peer-deps`) |
| Espace client | 0.25.2 | `customer-space/package.json` | Angular **20.3**, Ionic **8**, Capacitor **8.4** (discovery `/api/auth/config?channel=customer` + refresh silencieux 401) |

`docs/project-overview.md` et `docs/architecture-frontend.md` indiquent encore Angular 14 : c’est périmé.

`backend/` : **monolithe modulaire unique** (`optimize-elykia-core:2.36.0`, un seul `pom.xml`, JAR extrait `jarmode=tools` + cache AOT Java 25 dans `backend/Dockerfile`) ayant absorbé `backend-lib/` et achevé le découpage DDD complet de `core/` (20 modules vérifiés en CI via `ModularityTests` : `entities`, `securities`, `client`, `shared`, `notification`, `organization`, `inventory`, `finance`, `sale`, `tontine`, `carnet`, `customer`, `bi`, `reporting`, `bootstrap`, `recruitment`, `ai`, `apprelease`, `company`, `commercialstock`).

Postgres **15** (image du compose prod). Base locale de dev documentée : `oec` / utilisateur `oec`. Base prod du compose : `elykia_prod_db` (variables `POSTGRES_*`).

## Lancer en local

Prérequis : Java 25 (branches migration ; Java 17 sur `main` avant fusion), Maven 3.9+, **Node 22 LTS** (Node 20.19+ minimum pour Angular 21), PostgreSQL 15. Android SDK seulement pour un binaire mobile. Secrets : variables d’environnement, jamais dans Git (`JWT_SECRET`, mot de passe JDBC, clés MinIO, clés LLM, `NOTIFICATION_HUB_*`). Amorçage des comptes démo seulement si `SECURITY_CONFIG_AUTO_INITIALIZE_ENABLED=true` et `LOCAL_SEED_PASSWORD` ; le profil `prod` le coupe.

```bash
# API (build autonome, plus aucun install backend-lib requis) — port 8081, health http://localhost:8081/actuator/health
cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=prod

cd frontend && npm ci && npm start                              # http://localhost:4200
cd mobile && npm ci && npm start                                # http://localhost:4200 (ou ionic serve)
cd customer-space && npm install && npm start
```

MinIO local : `docker compose -f deploy/docker-compose.dev.yml up -d`.

Profils Spring présents : `application.yml` (actif par défaut `prod`), `application-prod.yml`, `application-uat.yml`, `application-formation.yml`. Port local documenté : **8081**.

## Tests

| Cible | Commande |
|-------|----------|
| Backend | `mvn test` dans `backend/` (Testcontainers + Postgres ; JaCoCo gate) |
| Frontend unitaire | `npm run test:ci` (Vitest) |
| Frontend E2E | `npm run test:e2e:smoke`, `test:e2e:golden`, `test:e2e` — guide `docs/README_E2E_TEST.md` |
| Mobile unitaire | `npm run test:ci` (Vitest) |
| Mobile E2E | `npm run test:e2e`, `test:e2e:smoke` |
| Espace client | `npm run test:unit`, `npm run test:e2e` |

CI Playwright : jobs Chromium sur `ubuntu-24.04` (Playwright 1.60 ne supporte pas Ubuntu 26.04).

## CI/CD

Workflows `.github/workflows/` :

| Fichier | Rôle |
|---------|------|
| `ci-detect.yml` | Pré-analyse des chemins ; dispatch des CI concernées. Push/PR sur `main`, `develop`, `migration-develop`, `release/**` ; push aussi sur `prod/**` |
| `ci-backend.yml`, `ci-frontend.yml`, `ci-website.yml`, `ci-mobile.yml`, `ci-customer-space.yml` | Un CI par stack. `migration-develop` : CI seulement |
| `cd-backend.yml`, `cd-frontend.yml`, `cd-website.yml`, `cd-mobile.yml` | Après le CI de **cette** stack : `main` → test, `prod/**` → prod. Promote manuel par stack |
| `cd-customer-space-web.yml`, `cd-customer-space-apk.yml` | Deux CD parallèles après le CI customer-space (web et APK) |
| `e2e.yml` | Playwright après un déploiement TEST frontend ou backend |
| `publish-customer-space-play.yml` | Publication Play de l’espace client |
| `deploy-website.yml`, `deploy-landing-page.yml` | Site et landing |
| `gitleaks.yml` | Scan des secrets |

Builds Android (CI mobile et espace client, APK release) : `.github/actions/setup-gradle-resilient` (cache Gradle, miroir Google de Maven Central) puis `.github/scripts/gradle-with-retry.sh`. Un nouveau build Gradle en CI doit passer par les deux (Maven Central répond souvent 429).

Builds Maven CI (`ci-backend.yml`, `e2e.yml`, `deploy-migration-v4-test.yml`) : `cache: maven` puis `.github/scripts/mvn-ci.sh` (settings `.github/maven/settings.xml`, miroir Google puis Central, relance seulement si le téléchargement échoue).

Images GHCR taguées par SHA du CI. Un CD ne déploie que l’image de sa stack (`deploy.sh --only frontend|backend`). Un commit qui ne touche que `deploy/` relance un CD infra sans rebuild. Détail : `README.md`, `deploy/EXPLOITATION.md`.

## Environnements

Hébergement actuel : VPS **Contabo**, stacks Docker `/opt/elykia/{test,prod}`, réseau `optimizesolux-common`. Traefik, MinIO, Grafana, pgAdmin, Prometheus viennent de `shared-traefik` et `optimize-common-infra`, pas du compose ELYKIA. Compose de référence : `deploy/docker-compose.prod.yml` et `docker-compose.test.yml`. Les fichiers `docker-compose.DO*.yml` sont l’ancienne stack DigitalOcean (MinIO embarqué).

| Surface | Prod | Test |
|---------|------|------|
| Admin + API | `elykia.amenouveve-yaveh.com` (API sous `/api`) | `elykia-test.amenouveve-yaveh.com` |
| Espace client web | `clients.amenouveve-yaveh.com` | `clients-test.amenouveve-yaveh.com` |
| Site | `www.amenouveve-yaveh.com` | (workflow site) |
| Landing | `elykia.optimizesolux.com` | — |
| MinIO public (compose Contabo) | `s3.optimizesolux.com` | idem, buckets / canaux par env |
| Auth OTP | Keycloak `auth.optimizesolux.com`, realm `notification-hub`, client `elykia` | même URI par défaut que la prod |

Paygate test documenté dans le changelog (2026-10-17) : `https://paygate-test-api.optimizesolux.com`. Aucun secret dans ce fichier.

Horloge serveur et métier : **GMT (UTC+0)**, Lomé. Citer les timestamps en GMT. Ne pas les convertir en heure Maurice.

## Versions et changelog

SemVer **par composant**, pas de version unique de monorepo. Toute tâche qui modifie code, config ou docs : entrée dans `docs/CHANGELOG.md` (Keep a Changelog, français). PATCH par défaut ; MINEUR pour une fonctionnalité visible substantielle. Section `Docs & Infra` sans numéro, pour CI, deploy, skills, docs racine. Skill : `.cursor/skills/keep-changelog/SKILL.md`.

Outils qualité présents : Sonar (`sonar-project.properties`), JaCoCo, gitleaks. Seuils et exclusions : **ne pas les assouplir pour faire passer un changement**.
