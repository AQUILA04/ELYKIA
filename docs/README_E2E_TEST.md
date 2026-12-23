# Tests E2E — ELYKIA (Web Admin)

Documentation des tests end-to-end Playwright pour l'interface web d'administration ELYKIA.

## Objectif

Valider automatiquement les parcours métier critiques de l'application web (Angular) contre l'API backend (Spring Boot), sans intervention manuelle.

Les tests couvrent :

- **Smoke** : connexion, navigation, garde d'authentification.
- **Golden path** : enchaînement séquentiel de 31 étapes sur le flux métier complet (stock → crédit → tontine → rattrapage).

## Stack technique

| Composant | Technologie |
|-----------|-------------|
| Runner | [Playwright](https://playwright.dev/) `@playwright/test` |
| Cible | Frontend Angular (`http://localhost:4200`) |
| API | Backend Spring Boot (`http://localhost:8081`) |
| Workers | 1 (séquentiel — état partagé entre étapes) |
| Sélecteurs | `data-testid` sur les écrans clés |

## Structure des fichiers

```
frontend/
├── playwright.config.ts          # Configuration Playwright
├── e2e/
│   ├── specs/
│   │   ├── smoke/
│   │   │   ├── login.spec.ts           # Auth ges003 / mag001
│   │   │   └── navigation.spec.ts      # Sidebar, routes protégées
│   │   └── golden-path.spec.ts         # 31 étapes séquentielles
│   │   └── golden-path-sale-cancellation.spec.ts  # 2 ventes COM020 → annulation
│   └── fixtures/
│       ├── auth.ts                     # loginAs*, logout
│       ├── api-client.ts               # Client HTTP (seed, vérifications API)
│       ├── test-data.ts                # Comptes, constantes, labels uniques
│       ├── ui-helpers.ts                 # ng-select, SweetAlert, autocomplete
│       ├── credit-helpers.ts
│       ├── stock-request-helpers.ts
│       ├── stock-return-helpers.ts
│       ├── stock-tontine-helpers.ts
│       ├── tontine-helpers.ts
│       └── rattrapage-helpers.ts
```

## Comptes de test

Les usernames viennent de `application.yml`. Le mot de passe n’est pas dans Git : au démarrage du backend de test, `SECURITY_CONFIG_AUTO_INITIALIZE_ENABLED=true` et `LOCAL_SEED_PASSWORD` créent les comptes manquants avec ce seul mot de passe. Playwright le reçoit via les variables ci-dessous (la même valeur que `LOCAL_SEED_PASSWORD`).

| Rôle | Username | Variable | Usage golden path |
|------|----------|----------|-------------------|
| Gestionnaire | `ges003` | `E2E_GES003_PASSWORD` | Validation stock, tontine, rapports |
| Administrateur | `manager` | `E2E_ADMIN_PASSWORD` | Annulation de ventes |
| Magasinier | `mag001` | `E2E_MAG001_PASSWORD` | Livraison sorties stock |
| Commercial terrain | `COM020` | `E2E_COMMERCIAL_PASSWORD` | Ventes, collectes, livraison tontine, rattrapage |
| Secrétaire | `secret001` | `E2E_SEC_PASSWORD` | Parcours secrétariat |
| Chef de recouvrement | `recov001` | `E2E_RM_PASSWORD` | Recouvrement |
| Commercial agence | `COM001` | `E2E_AGENCY_COMMERCIAL_USERNAME` | Ventes comptant (`CSH-`) |

```bash
export LOCAL_SEED_PASSWORD='mot-de-passe-local'
export E2E_GES003_PASSWORD="$LOCAL_SEED_PASSWORD"
export E2E_ADMIN_PASSWORD="$LOCAL_SEED_PASSWORD"
export E2E_MAG001_PASSWORD="$LOCAL_SEED_PASSWORD"
export E2E_COMMERCIAL_PASSWORD="$LOCAL_SEED_PASSWORD"
export E2E_SEC_PASSWORD="$LOCAL_SEED_PASSWORD"
export E2E_RM_PASSWORD="$LOCAL_SEED_PASSWORD"
export PGPASSWORD='mot-de-passe-postgres'
```

## Golden path — 31 étapes

Parcours séquentiel (`test.describe.serial`) : chaque étape dépend des précédentes.

| Phase | Étapes | Description |
|-------|--------|-------------|
| 0–2 | 0–2 | Connexion, localité, client E2E (+ activation compte) |
| Stock commercial | 3–6 | Demande sortie → validation ges003 → livraison mag001 → stock mensuel |
| Crédit | 7–11 | Vente crédit, mise, recouvrement, rapport journalier, versement caisse |
| Retour / comptant | 12–16 | Retour stock, vente comptant (COM001), KPI rapport agence |
| Tontine | 17–27 | Membre, collecte COM020, stock tontine, clôture session, livraison, KPIs |
| Rattrapage | 28–30 | Seed stock résiduel API, distribution RAT-, vérification stock |

### Golden path — annulation de ventes (`golden-path-sale-cancellation.spec.ts`)

Parcours **Given / When / Then** isolé (`npm run test:e2e:golden`) :

| Phase | Description |
|-------|-------------|
| Given | Localité + 2 clients COM020, stock mensuel ≥ 2, **deux ventes crédit sans recouvrement** |
| When | Admin `manager` simule l'annulation (UI) puis exécute l'API bornée aux **deux IDs** |
| Then | Statut `CANCELLED`, stock et rapport journalier restaurés, run `COMPLETED`, 3 PDF, ligne d'historique UI |

L'exécution API utilise `eligibleCreditIds` pour ne pas annuler d'autres ventes COM020 éligibles du mois.

### Règles métier importantes

- **Ventes comptant** : attribuées au commercial agence `COM001` (`AGENCY_COLLECTOR`), pas au commercial terrain du client.
- **Collecte tontine** : enregistrée par le commercial connecté (`COM020`).
- **Livraison tontine** : préparée par le gestionnaire ; **marquée livrée** par le commercial ou le gestionnaire (pas le magasinier).
- **Rattrapage crédit** : client dédié sans crédit `INPROGRESS` (le client principal a déjà un crédit ouvert) ; mise journalière ≥ montant article (souvent 200 FCFA).
- **Session tontine** : réouverte en `beforeAll` via `POST /api/v1/tontines/sessions/current/reopen` si une exécution précédente l'a clôturée.
- **Compte client** : après création avec solde initial, le gestionnaire active le compte depuis **Comptes** (`CREATED` → `ACTIF`) avant toute vente à crédit.
- **Journée comptable** : ouverte via API (`GET /api/v1/accounting-days/open`) en `beforeAll` et avant la mise journalière — prérequis backend aux recouvrements.

### Endpoints API E2E dédiés

| Endpoint | Rôle |
|----------|------|
| `POST /api/v1/tontines/sessions/current/reopen` | Réouvrir la session tontine entre deux runs |
| `POST /api/v1/tontines/sessions/current/close` | Clôturer la session (prérequis livraison) |
| `POST /api/v1/commercial-stock/e2e/seed-residual` | Préparer stock résiduel mois N-1 (rattrapage) |

## Commandes locales

### Prérequis

1. **PostgreSQL** accessible (profil `prod` : base `oec`, user `oec`, port `5432`).
2. **Backend** démarré sur le port **8081** :

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

3. **Articles de référence** : sur un environnement vierge (base fraîche, Flyway désactivé en prod), l'API `/api/v1/articles/enabled` ne retourne rien tant que le catalogue n'est pas peuplé. Exécuter **après le premier démarrage du backend** (schéma Hibernate créé) :

```bash
# Linux / macOS / Git Bash
.github/scripts/seed-e2e-articles.sh

# Ou directement avec psql
PGPASSWORD="$PGPASSWORD" psql -h localhost -U oec -d oec \
  -f backend/src/main/resources/db/legacy/V14__insert_articles.sql
```

Le script est idempotent (`ON CONFLICT DO NOTHING`). En CI, il est lancé automatiquement après le démarrage du backend.

4. **Frontend** : Playwright peut le démarrer automatiquement (`ng serve` port 4200). Pour réutiliser un serveur déjà lancé :

```bash
cd frontend
npm install --legacy-peer-deps
npx playwright install chromium
```

### Exécution

```bash
cd frontend

# Tous les tests E2E
npm run test:e2e

# Smoke uniquement (~30 s)
npm run test:e2e:smoke

# Golden path complet (~3 min, 31 étapes)
npm run test:e2e:golden

# Interface graphique Playwright
npm run test:e2e:ui
```

### Variables d'environnement utiles

| Variable | Défaut | Description |
|----------|--------|-------------|
| `E2E_API_URL` | `http://localhost:8081` | URL du backend |
| `E2E_BASE_URL` | `http://localhost:4200` | URL du frontend |
| `E2E_SKIP_WEB_SERVER` | (non défini) | `1` = ne pas démarrer `ng serve` (frontend déjà up) |

Exemple avec frontend déjà démarré :

```bash
cd frontend
$env:E2E_SKIP_WEB_SERVER="1"   # PowerShell
npm run test:e2e:golden
```

## `data-testid` ajoutés

Convention : préfixe `e2e-` sur les éléments interactifs des parcours testés.

Exemples :

- Auth : `e2e-login-form`, `e2e-app-shell`
- Sidebar : `e2e-sidebar-stock-commercial`, `e2e-sidebar-tontines`
- Stock : `e2e-stock-request-row`, `e2e-my-stock-agent-select`
- Crédit : `e2e-credit-submit`, `e2e-credit-row`
- Tontine : `e2e-tontine-add-member-btn`, `e2e-tontine-mark-delivered-btn`
- Rattrapage : `e2e-rattrapage-page`, `e2e-rattrapage-submit`

Voir les templates HTML du frontend pour la liste complète (`grep -r "data-testid=\"e2e-" frontend/src`).

## CI/CD — GitHub Actions

Workflow : [`.github/workflows/e2e.yml`](../.github/workflows/e2e.yml) — **ELYKIA QA — E2E Web**

| Propriété | Valeur |
|-----------|--------|
| Déclencheur | `workflow_run` après succès du **CD Frontend** ou du **CD Backend** (déploiement TEST sur `main`) |
| Parallèle avec | `cd-mobile.yml` (APK mobile) |
| Exécution manuelle | `workflow_dispatch` |
| Condition | CD TEST frontend ou backend réussi |
| Infrastructure | PostgreSQL service + backend JAR + seed articles V14 + Playwright Chromium |
| Seed données | `.github/scripts/seed-e2e-articles.sh` (INSERT depuis `db/legacy/V14__insert_articles.sql`) |
| Artefacts | Rapport HTML Playwright + logs backend (14 jours) |

Pipeline global :

```
CI stack → CD TEST de cette stack → e2e.yml (smoke + golden path, après frontend ou backend)
                                 └→ cd-mobile.yml (APK, indépendant)
```

## Rapports et débogage

- Rapport HTML local : `frontend/playwright-report/` (après échec ou avec `--reporter=html`)
- Captures d'écran : `frontend/test-results/` (échecs uniquement)
- Trace : activée au retry en CI (`trace: 'on-first-retry'`)

En cas d'échec :

1. Ouvrir le rapport : `npx playwright show-report`
2. Vérifier que le backend répond : `curl http://localhost:8081/actuator/health`
3. Vérifier les articles : `Aucun article activé disponible` → exécuter `.github/scripts/seed-e2e-articles.sh`
4. Vérifier les comptes de test (mots de passe modifiés en base ?)
5. Pour la tontine : session clôturée → relancer ou appeler `/sessions/current/reopen`

## Bonnes pratiques pour étendre les tests

1. Ajouter un `data-testid` stable plutôt qu'un sélecteur CSS fragile.
2. Préférer les helpers (`ui-helpers`, `api-client`) aux sélecteurs dupliqués.
3. Pour les données créées : préfixe `E2E_` via `uniqueE2eLabel()` / `uniqueE2ePhone()`.
4. Les scénarios séquentiels : un seul `describe.serial` par parcours, variables `let` partagées.
5. Vérifications métier : combiner UI + API (`expect.poll` sur l'API) pour la robustesse.

## Suite E2E Full-System (DAG 5 couches + Audit ACID)

La suite complète couvre l'ensemble des 3 applications (`frontend`, `mobile`, `customer-space`) contre le backend réel (`--spring.profiles.active=prod,e2e-system`), PostgreSQL 15 (Flyway) et MinIO, sans ralentir les CI/CD quotidiens.

### Pipeline GitHub Actions dédié

- **Workflow** : [`.github/workflows/qa-full-system.yml`](../.github/workflows/qa-full-system.yml)
- **Déclencheurs** : manuel (`workflow_dispatch` avec sélection de couche `all|layer0|layer1|layer2|layer3|layer4|mobile|customer-space|golden-chain`), `release`, push sur `release/**`, et hebdomadaire (dimanche 02h00 UTC).
- **Authentification** : `SECURITY_AUTH_MODE=HYBRID` + `SECURITY_OAUTH2_PROVIDER=EMBEDDED`.

### Couches ordonnées (DAG strict)

| Couche | Commande locale | Périmètre |
|---|---|---|
| **Layer 0** | `cd frontend && npm run test:e2e:system:layer0` | Auth/RBAC/OAuth2, Branding, Org/Staff, Client 2027, Paramètres/Recrutement |
| **Layer 1** | `cd frontend && npm run test:e2e:system:layer1` | Stock v2 (Fournisseurs, BC, Réceptions SoD, Stock commercial FIFO, Transferts, Inventaires gelés, Périodes) |
| **Layer 2** | `cd frontend && npm run test:e2e:system:layer2` | Ventes Crédit & Recouvrement, Caisse Comptoir POS, Tontine & Packs RG-37, Finance & Exercice |
| **Layer 3 (Admin)** | `cd frontend && npm run test:e2e:system:layer3` | Carnet Écarts & Recovery Manager, Paie v2 (Barèmes, Avances ≤ 50 %, Cycles, RG-28) |
| **Layer 3 (Mobile)** | `cd mobile && npm run test:e2e:system` | Shell Ionic, contrat offline/sync commercial (`COM020`), contrôles terrain RM (`recov001`) |
| **Layer 3 (Client)** | `cd customer-space && npm run test:e2e:system` | Onboarding OTP réel (`/api/e2e-control/otp/last`), PIN, Dashboard, PayGate stub, Tontine & isolation |
| **Layer 4 + Golden Chain** | `cd frontend && npm run test:e2e:system:layer4` | Reporting/PDF, BI, Elykia IA, et Chaîne d'Or complète cross-modules avec invariants ACID à chaque maillon |

### Vérification locale (2026-12-23)

Sur une base PostgreSQL vide, après démarrage du backend (`prod,e2e-system`) et `.github/scripts/seed-e2e-articles.sh` : frontend **70/70**, mobile **5/5**, espace client **6/6**. La couche 2 crédit ouvre la journée comptable avant le TFJ.

### Moteur d'assertions ACID

Le profil Spring `e2e-system` expose `/api/e2e-control/audit/{stock,sale,tontine,finance,payroll,client}` (inactif en production). Chaque test critique utilise `InvariantAsserter` pour vérifier :
- **Sur succès** : deltas exacts avant/après (ex. stock agence `-Q`, stock commercial `+Q`, lots FIFO, journaux comptables/stock).
- **Sur échec / rollback / refus RBAC** : `assertUnchanged(before)` garantissant 0 variation de stock/solde et 0 écriture fantôme.

## Références

- [Playwright — Best practices](https://playwright.dev/docs/best-practices)
- Changelog projet : [`docs/CHANGELOG.md`](CHANGELOG.md) (section Frontend — tests E2E)
- Déploiement : [`README-DEPLOY.md`](../README-DEPLOY.md)
