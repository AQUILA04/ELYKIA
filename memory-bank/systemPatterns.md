# Patterns système

Monorepo. Le backend PostgreSQL est la source de vérité. Le web admin et l’espace client parlent REST/JSON. Le mobile terrain est **local-first** (SQLite) et ne pousse le serveur qu’à la synchronisation.

Schémas d’intégration (partiellement périmés sur les versions Angular) : `docs/integration-architecture.md`, `docs/architecture-backend.md`, `docs/architecture-mobile.md`. S’y fier pour les flux, pas pour les numéros de version (voir `techContext.md`).

## Langue : code en anglais, écran en français

Tout identifiant technique est en anglais : dossier de feature, classe, méthode, variable, attribut, propriété, table, colonne, endpoint, segment d’URL, id de module, clé de badge, classe CSS, sélecteur, nom de fichier. Le français est réservé à ce que l’utilisateur lit : libellé de menu, titre, bouton, message, guide, placeholder.

Le domaine vente s’appelle `sale` (dossier `features/sale`, module `sale`, API `/api/v1/sale`, écrans `/sales`, `/sales/list`, `/sales/pos`). On ne crée pas `ventes`, `caisse`, `liste` dans le code.

Les routes déjà en service (`/credit`, `/debts`) et les ids historiques `equipe` et `pilotage` restent tels quels jusqu’à une migration dédiée. On ne les recopie pas pour du nouveau code.

## Pièces

| Dossier | Rôle |
|---------|------|
| `backend/` | Monolithe modulaire Spring Boot 4 / Spring Modulith `optimize-elykia-core` (1 seul JAR ; 20 modules : `entities`, `securities`, `client`, `shared`, `notification`, `organization`, `inventory`, `finance`, `sale`, `tontine`, `carnet`, `customer`, `bi`, `reporting`, `bootstrap`, `recruitment`, `ai`, `apprelease`, `company`, `commercialstock`) |
| `frontend/` | Admin web Angular |
| `mobile/` | App terrain Ionic / Capacitor (commercial + chef de recouvrement) |
| `customer-space/` | Espace client Ionic / Capacitor (`com.optimize.elykia.customer`) |
| `website/` | Site vitrine `www.amenouveve-yaveh.com` |
| `landing-page/` | Page statique `elykia.optimizesolux.com` |
| `deploy/` | Compose, scripts VPS, monitoring |
| `user-guide/` | Guide MkDocs |
| `docs/` | Docs techniques et changelog |

## Backend

Architecture **Spring Modulith `2.2.0`** (point d'entrée `com.optimize.elykia.OptimizeElykiaCoreApplication` avec `@Modulithic(additionalPackages = "com.optimize.common")`, **20 modules** vérifiés en CI par `ModularityTests`, dossier historique `core/` intégralement retiré) :

- `entities` (`com.optimize.common.entities`, `OPEN`, feuille pure sans dépendance sortante) : `BaseEntity`, `GenericService`, exceptions, i18n (`CommonEntitiesI18nConfig`).
- `securities` (`com.optimize.common.securities`, `OPEN`, dépend uniquement de `entities`) : façade de sécurité `SecurityAuthFacade` permettant le switch `JWT` / `HYBRID` / `OAUTH2` (fournisseur `EXTERNAL` Keycloak/OIDC ou `EMBEDDED` Spring Authorization Server OAuth 2.1 PKCE `S256` / RS256 / JWKS), hydratation `UserDetailsImpl` depuis la BDD locale (`ROLE_*`, profil, agence, restriction d'appareil), licences, paramètres applicatifs. Pas de session serveur pour l'API REST.
- `shared` (`com.optimize.elykia.shared`, `OPEN`, dépend de `entities`, `securities`) : utilitaires et constantes métier transverses (`security/` dont `CollectorAudienceSecurity`, `util/`, `domain/OperationType` & `MonthlyReportOutboxStatus`, `carnet/`, `monitoring/BusinessMetricsPublisher`, `pdf/`, `cache/CacheNames`, `web/`).
- `client` (`com.optimize.elykia.client`, `OPEN`, dépend de `entities`, `securities`, `shared`) : domaine `Client`, `Account`, autorisations crédit business, réaffectation / historique de collecteurs (`InProgressCreditsTransferEvent`), stockage MinIO / photos clients & articles (`storage/`).
- `notification` (`com.optimize.elykia.notification`, `CLOSED`, `@NamedInterface("api")`) : notifications internes (`AppNotification*`) et client OTP `NotificationHub*`. Les autres modules consomment exclusivement `notification :: api`.
- `organization` (`com.optimize.elykia.organization`, `OPEN`) : `Agency`, `Locality`, `Promoter`, `CommercialAccountAssignment`, `CommercialStaff*`, `CommercialDataSummary*`, `UserManagement`.
- `inventory` (`com.optimize.elykia.inventory`, `OPEN`) : catalogue, réceptions magasin, mouvements (`StockMovement`), valorisation FIFO, inventaires & réconciliations, `ArticlePriceChangedEvent`, et 3 ports SPI (`SupplyExpensePort` → `finance`, `InventoryDebtPort` → `sale`, `InventoryControlPdfPort` → `reporting`).
- `finance` (`com.optimize.elykia.finance`, `OPEN`) : dépenses (`SupplyExpensePort`), caisse & journée comptable, versements/remises/surplus, rapports journaliers/mensuels commerciaux & agence, et 5 ports SPI (`CreditAccountingPort` & `FieldControlDebtPort` → `sale`, `TontineCatchupQueryPort` → `tontine`, `CashDeskDailyOperationPdfPort` & `CommercialYearlyPortfolioPort` → `reporting`).
- `sale` (`com.optimize.elykia.sale`, `OPEN`, consomme `notification :: api`) : ventes/crédits (`SaleType` + `sealed interface SaleLifecyclePolicy` : `CreditSalePolicy`, `CashSalePolicy`, `TontineSalePolicy` ; services cohésifs `CashSaleService`, `CreditSaleService`, `TontineSaleService`, `SaleCollectorService`, `SaleQueryService` derrière la façade `CreditService` ; dépôts `CreditRepository`, `CreditRecoveryQueryRepository`, `SaleSearchQueryRepository`), commandes, annulations, stock commercial mensuel, dettes commerciales, 7 événements métier, 7 ports SPI (`AdhesionCreditPort` & `OrderCustomerNotificationPort` → `customer`, `SaleBiAggregationPort` → `bi`, `SalePdfExportPort` & `FormerPortfolioCreditPort` → `reporting`, `CreditCarnetRecontrolPort` → `carnet`, `WarehouseCashSalePricingPort` → `tontine`).
- `tontine` (`com.optimize.elykia.tontine`, `OPEN`, `tontine → sale` unidirectionnel) : sessions, membres, cotisations, livraisons, conflits multi-tablettes, réinitialisations, `ClientAccountMovement`, stock tontine, `CashSalePricingService`, `TontineCatchupQueryPortAdapter`, `TontineCreditCreationService`, et 3 ports SPI (`TontineCarnetRecontrolPort` → `carnet`, `FormerPortfolioTontinePort` & `TontineHtmlPdfPort` → `reporting`).
- `carnet` (`com.optimize.elykia.carnet`, `OPEN` aval) : écarts carnet (`CarnetEcartRecontrolPolicy` implémentant `CreditCarnetRecontrolPort` + `TontineCarnetRecontrolPort`), plans de tournée (`RecoveryFieldPlanService`, `CarnetTontineQueryRepository`), packs et rapports chef de recouvrement (`RecoveryManager*`).
- `customer` (`com.optimize.elykia.customer`, `CLOSED`, `@NamedInterface("api")` pour `AdhesionCashEvent`) : Espace Client (portail, auth/OTP, onboarding, Mobile Money, notifications client → `OrderCustomerNotificationPort`), adhésion (`AdhesionService` → `AdhesionCreditPort`), PayGate (`infrastructure/paygate/`), OCR preuves de paiement (`infrastructure/ocr/`).
- `bi` (`com.optimize.elykia.bi`, `CLOSED`) : analytique BI (ventes, recouvrement, stock, performance commerciale, snapshots) et `BiAggregationService` (→ `SaleBiAggregationPort`).
- `reporting` (`com.optimize.elykia.reporting`, `CLOSED`, consomme `customer :: api`) : `PdfService` (→ `TontineHtmlPdfPort`), adaptateurs PDF (`SalePdfExportPort`, `InventoryControlPdfPort`, `CashDeskDailyOperationPdfPort`), rapports mensuels & outbox, `CommercialYearlyPortfolioService` (→ `CommercialYearlyPortfolioPort`), `ClientExportController`, `DailyReportEventListener`, Ancien Portefeuille (`FormerPortfolioService` + adaptateurs crédit/tontine).
- `bootstrap` (`com.optimize.elykia.bootstrap`, `CLOSED`) : configs Spring transverses, `DataInit`, `*PermissionsInit`, `CronManager`, synchronisation mobile (`MobileController`, `MobileTransaction*`), `AdminPhotoMigrationController`.
- `recruitment` (`com.optimize.elykia.recruitment`, `CLOSED`) : domaine recrutement.
- `ai` (`com.optimize.elykia.ai`, `CLOSED`) : Elykia IA (`schema-catalog.json`, RAG `user-guide-index.json`, LLM via `elykia.ai.provider`).
- `apprelease` (`com.optimize.elykia.apprelease`, `CLOSED`) : distribution des APK mobile & espace client.
- `company` (`com.optimize.elykia.company`, `CLOSED`) : profil entreprise et charte graphique globale (singleton `company_profile` indépendant d'`Agency`, logo `BYTEA` ≤ 2 Mo validé + anti-XSS SVG, cache Caffeine `COMPANY_PROFILE`/`COMPANY_LOGO`, endpoints publics `/api/public/company/**` avec `ETag`/`304`, admin `/api/v1/admin/company/**` sous `ROLE_ADMIN`, et pont `CompanyPdfBrandProfileProvider` → `shared.pdf.PdfBrandProfileProvider` injectant dynamiquement nom/coordonnées/couleurs/logo dans `PdfDocumentIdentity`, `PdfHtmlRenderer` et les templates Thymeleaf PDF).
- `commercialstock` (`com.optimize.elykia.commercialstock`, `CLOSED`, `@NamedInterface("api")`) : consignation et stock continu détenu par les commerciaux (`CommercialStockPosition` par `(commercial_username, article_id, activity_type ∈ {CREDIT, TONTINE})`, couches FIFO `CommercialStockLayer` à coût d'achat immuable et `origin_warehouse_lot_id`, ledger `CommercialStockLedgerEntry`, snapshots `CommercialStockPeriodSnapshot`, et demandes/retours unifiés `CommercialStockRequest` / `CommercialStockReturn`).

### Modèles de Stock & Portefeuille Canoniques vs Modèles Legacy Dépréciés (`@Deprecated(forRemoval = true)`)

> **Règle d'analyse obligatoire :** Toute nouvelle fonctionnalité, requête ou plan d'architecture DOIT s'appuyer exclusivement sur les **Modèles Canoniques** ci-dessous. Les modèles legacy ne subsistent que comme façades de transition et sont marqués `@Deprecated(forRemoval = true)`.

| Domaine | Modèle Legacy Déprécié (`forRemoval = true` — NE PLUS UTILISER) | Modèle Canonique Cible (Source de vérité) |
|---------|------------------------------------------------------------------|-------------------------------------------|
| **Stock Magasin par Agence** | `Articles.stockQuantity`, `Articles.reservedQuantity` | `WarehouseStockPosition` (`warehouse_stock_position` par `(agency_id, article_id)` : `on_hand_quantity`, `reserved_quantity`, `availableQuantity`) + `WarehouseStockReservation` |
| **Journal des Mouvements Magasin** | `StockMovement` (`stock_movement`) & `ArticleHistory` (`article_history`) | `WarehouseStockLedgerEntry` (`warehouse_stock_ledger_entry`) |
| **Stock Commercial (Crédit & Tontine)** | `CommercialMonthlyStock*` (`sale`) & `TontineStock*` / `TontineStockLayer` (`tontine`) | `CommercialStockPosition` & `CommercialStockLayer` (`commercialstock`, `activity_type ∈ {'CREDIT', 'TONTINE'}`) |
| **Journal des Mouvements Commerciaux** | `CommercialStockMovement` (`sale`) & `TontineStockMovement` (`tontine`) | `CommercialStockLedgerEntry` (`commercial_stock_ledger_entry` dans `commercialstock`) |
| **Demandes de Sortie Commerciales** | `StockRequest` / `StockRequestItem` (`sale`) & `StockTontineRequest` / `StockTontineRequestItem` (`tontine`) | `CommercialStockRequest` & `CommercialStockRequestItem` (`commercial_stock_request` dans `commercialstock`, `activity_type ∈ {'CREDIT', 'TONTINE'}`) |
| **Retours de Stock Commerciaux** | `StockReturn` / `StockReturnItem` (`sale`) & `StockTontineReturn` / `StockTontineReturnItem` (`tontine`) | `CommercialStockReturn` & `CommercialStockReturnItem` (`commercial_stock_return` dans `commercialstock`, `activity_type ∈ {'CREDIT', 'TONTINE'}`) |
| **Identifiant Commercial & Portefeuille** | Colonnes `collector` / `commercial` / `commercial_id` & `Client.collector` seul | Colonne `commercial_username` (`V066`) + `ClientCommercialAssignment` (`CREDIT`/`TONTINE`, `ACTIVE`/`INACTIVE`) & `TontineMemberCommercialAssignment` (`INITIATOR`/`RELAY`/`CO_COLLECTOR`) (`V067`) |

- Flyway : `backend/src/main/resources/db/migration/V0xx__*.sql`, `out-of-order: false`, `baseline-on-migrate`, baseline 0. `V001`–`V051` sont ceux de `main` (identiques, mêmes sommes de contrôle), `V052`–`V061` sont réservés à `main`, les scripts de la migration vont de `V062` à `V071__company_profile_design_tokens.sql` (dernier). `.github/scripts/check-flyway-versions.py` (workflow `flyway-guard.yml`) refuse un doublon, un écart avec `main` ou un numéro réservé ; `FlywayProductionUpgradeIntegrationTest` vérifie l'upgrade depuis le niveau production. Les tests backend tournent en `create-drop` : une migration n'y est pas exécutée, la valider à part sur un Postgres 15/16.
- Sécurité : les autorités Spring sont **les permissions seules** (`UserDetailsImpl.build`) ; `hasRole('GESTIONNAIRE')` ne passe jamais. Pour un profil, lire `UserDetailsImpl.getProfil()` (exemple : `RecoveryReportAccess`).
- JPQL : un paramètre facultatif passé à une fonction (`LOWER(:x)`) doit être typé, `CAST(:x AS String)`, sinon Postgres reçoit `bytea` quand il est nul.
- Multi-instances : un `@Scheduled` porte toujours un `@SchedulerLock` ; une initialisation `ApplicationReadyEvent` qui écrit passe par `ClusterInitLock` ; pas de fichier durable sur disque (`MinioStorageService`, et `shared.storage.FileSpool` en attente de dépôt) ; état partagé par `securities.redis.SharedRedis`, qui répond vide sans Redis. Restent locaux et acceptés : caches d'URL signées, index vectoriel du guide, cache des `ChatModel`.
- Fichiers : MinIO (photos clients, articles, rapports, APK, recrutement). Clés uniquement par variables d’environnement.
- OTP espace client : client HTTP local `notificationhub/` (contournement historique). Nouvelle intégration : starter `sb-notification-hub-starter`, pas d’extension de ce client. Voir la règle `notification-hub-starter-first`.
- Préfixes HTTP **mélangés** : `/api/...` et `/api/v1/...` selon les contrôleurs. Traefik expose le backend sous le préfixe public `/api` et en retire un segment.

### Paramètres applicatifs (table `parameter`)

- Déclaration : `app.security.parameter.init-data[n]` (`key`, `value`, `description`) dans `backend/src/main/resources/application.yml`, et dans `backend/src/test/resources/application.yml` pour les tests. Pas de migration Flyway.
- Amorçage : `ParameterInitializer` (module `securities`) insère au démarrage **seulement les clés absentes**. Changer `value` dans le yml ne modifie pas une base déjà en service : la valeur se règle dans **Configuration > Paramètres généraux** (`frontend/src/app/parameters`).
- Lecture : backend `ParameterService.isEnabled(clé)` (booléen, `false` si la clé manque), `getValue(clé)`, `lockAndIsEnabled` pour une activation sous verrou. Web et mobile : `GET /api/parameters/enabled/{clé}` (mobile : cache, relu à l'accueil et au plus toutes les 6 h ; ex. `UnitPriceVisibilityService`).
- Exemples : `RESTRICT_*_UNIT_PRICE_VISIBILITY` (`UnitPriceVisibility`), `DUAL_CREDIT_AUTHORIZATION`, `ENABLED_FIFO_STOCK_VALUATION`, `TONTINE_AUTO_VERIFY_ON_FIELD_CONTROL`, `TONTINE_ORDER_AUTO_VALIDATION` (`TontineDeliveryService.AUTO_VALIDATION_PARAMETER`). Valeur numérique : `RECOVERY_MONTHLY_RATE_TARGET`, `RECOVERY_COVERAGE_TARGET` (lus par `RecoveryBoardService.readTarget` via `getValue`, vide = pas d'objectif).
- Un nouveau paramètre : constante de clé côté code, entrée `init-data` (index suivant) dans les deux yml, test du comportement activé et désactivé, page **Paramètres généraux** du guide gestionnaire.

## Frontend admin

Angular 21 LTS (`@angular/build:application` esbuild/Vite, Vitest, bootstrap standalone `bootstrapApplication` + `app.config.ts` + `app.routes.ts` — `AppModule` supprimé, voir `docs/adr/ADR-001-frontend-angular-21-architecture.md` et `docs/adr/ADR-002-navigation-modules-design-tokens.md`). Architecture stricte en **4 couches** (`core/`, `layout/`, `shared/`, `features/`) avec path aliases (`@core/*`, `@layout/*`, `@shared/*`, `@features/*`, `@env/*`, alias legacy `src/*` supprimé) vérifiée en CI par `.github/scripts/check-frontend-architecture.py` et `.github/scripts/check-frontend-design-tokens.py` (mode cliquet) : routes publiques plein écran (`/login`, `/license`) séparées du shell authentifié `MainLayoutComponent` (`layout/shell/` — coque à 3 colonnes `ModuleRailComponent` 92 px + `Topbar` fil d'Ariane/recherche + `ModuleMenuComponent` 256 px pilotée par `core/navigation/app-modules.registry.ts` et `NavigationService`, derrière le paramètre `UI_NAVIGATION_V2` activé par défaut), et **40 domaines métier** dans `src/app/features/<domaine>/` (dont `features/module-home/` sur `/modules` et `/modules/:moduleId`, **100 % lazy-loaded**). Tout nouveau domaine naît dans `src/app/features/<domaine>/` en **standalone + `<domaine>.routes.ts` + `index.ts`** et control flow natif (`@if`/`@for`/`@switch`) — règle `frontend-lazy-loading-migration`.

État : services Angular + RxJS + signals locaux, pas de store global. `Zone.js` conservé explicitement (`provideZoneChangeDetection({ eventCoalescing: true })`), `provideHttpClient(withInterceptorsFromDi())`, intercepteurs dans `core/http/` (`AuthInterceptor`, `LicenseInterceptorService`), `provideAppInitializer` (`FeatureFlagService` + `CompanyBrandingService`), `GoogleAnalyticsService` (`gtag.js` natif). Design system à tokens `--ely-*` (`src/styles/_tokens.scss`, kit `shared/ui/`) : `CompanyBrandingService` (`@core/services/`) hydrate les variables CSS `--ely-*` (avec alias `--brand-*` / `--navy-*` / `--teal-*`), charge la police de la charte (`assets/fonts/`, Google Fonts en attendant l’auto-hébergement) depuis `localStorage` + revalidation HTTP `ETag` + sync cross-tab `storage`, éditable sous `/administration/entreprise` (`@features/company-settings/`, contrôle de contraste WCAG 4,5:1). Gardes : `AuthGuard`, `NgxPermissionsGuard`, `FeatureFlagGuard`, `AiChatGuard`. Notifications & confirmations : `AlertService` uniquement (`ngx-sonner` pour les toasts rapides + `@angular/cdk/dialog` `AlertDialogComponent` pour les modales de confirmation/action/prompt ; plus de `sweetalert2` ni de `confirm()`).

Pages v2 (`report-v2`, `stock-v2`) : les classes d'entrée `a1` à `a4` laissent un `transform` qui crée un contexte d'empilement par carte. Tout panneau flottant (`ng-select`, visite guidée) se rattache à `<body>` (`appendTo="body"`), sinon la carte suivante le recouvre.

## Mobile

Deux coques : `tabs/` (commercial) et `rm-tabs/` (chef de recouvrement, `RmProfilGuard`). Features : sync, stock, clients, commandes, tontine, recovery, écarts / contrôles carnet, ancien portefeuille, consentement de synchro et consentement journalier.

**Mobile Sync Engine v2 (SQLite `v53` WAL + backend `mobilesync` `/api/v2/mobile/sync/*`)** : identité universelle immuable `sync_uid` (UUIDv7 local, zéro `id_mappings`, zéro réécriture de PK en cascade), `GuardedUpsert` (`WHERE syncState = 'SYNCED' AND excluded.serverSeq >= table.serverSeq`, zéro `syncHash`, zéro `INSERT OR REPLACE`), `sync_outbox` topologique + `sync_cursors` + `sync_conflicts` + `media_outbox`, delta pull monotone (rétention serveur 35 j, re-bootstrap transparent sur `410 GONE` sans purger `sync_outbox`), merge par champ avec priorité serveur préservant strictement les `dirtyFields` locaux.

Erreurs et succès : `FeedbackService` (fenêtres communes, design system) et `toUserErrorMessage` ; ne pas afficher `error.message` d'une `HttpErrorResponse`. Reçus : `ReceiptOutputService` (PDF à l'ouverture, repli PDF à l'impression).

Règles : écritures métier sur SQLite ; l’API sert au chargement initial et à la synchro explicite ; toute lecture est filtrée par l’utilisateur (`commercialUsername` ou colonne équivalente). NgRx (store, effects, entity). Capacitor : caméra, géoloc, SQLite, imprimante ceinture, Crashlytics, Remote Config.

## Espace client

`customer-space/src/app/features/` : auth, dashboard, purchases, catalog, cart, payment, tontines, notifications, account-deletion, privacy. Variantes `desktop/` à côté des écrans téléphone. Charte graphique dynamique via `CustomerBrandingService` (`APP_INITIALIZER`, cache 3 niveaux `localStorage`/`ETag`/cross-tab, projection sur `--elyk-*` sans altérer la palette wireflow par défaut, logo & nom sur splash, auth mobile/desktop et sidebar desktop). Firebase sert au Remote Config. Les SMS OTP passent par le backend (Notification Hub), plus par Firebase Phone Auth.

## Données — repères

Le catalogue narratif (incomplet face au schéma réel) est `docs/data-models-backend.md`. Pour l’IA et les requêtes, la whitelist est `schema-catalog.json`. Entités citées par cette doc : `Tontine`, `TontineSession`, `TontineMember`, `TontineCollection`, commandes, crédits, articles, mouvements de stock, `Agency`, `Promoter`, `Locality`, dépenses, versements, journée comptable. Affectation des comptes commerciaux : personnes et périodes non chevauchantes (`V040`).

## Conventions agent

- Changelog versionné par composant : skill `keep-changelog`. Mobile : trois fichiers de version alignés.
- Ajout ou modification de fonctionnalité : mettre à jour les tests Full-System `e2e/system/` (skill `e2e-system-update`).
- UI ou règle métier : mettre à jour `user-guide/docs/`, régénérer l’index RAG et `frontend/src/user-guide/`.
- DDL queryable : mettre à jour `schema-catalog.json` (et `sql-examples.json` si un exemple casse).
- Correctif VPS (Contabo) : le même diff dans Git avant de considérer le travail livré. Le CD écrase `/opt/elykia`.
- Fuseau : GMT (UTC+0, Lomé). Citer les timestamps en GMT, sans conversion vers l’heure Maurice.
- Documents / PDF : design system clair navy (`#0a2472`) dans le skill `elykia-document-design` (référence `assets/recu-commande.html`). Pipeline backend iText + pagination `n/N` : skill `elykia-pdf-style` (s’appuie sur le design system ; pas de flex/grid côté iText).
- Reçu ou facture (ticket ou PDF) : code d’authenticité `ELY-XXXX-XXXX`, persisté, vérifiable. Règle `receipt-authenticity`. Référence : reçu de commande tontine.
- UI admin liste : skill `frontend-ui-style`. UI mobile stock : skill `elykia-stock-components-build`.
- Plans `.cursor/plans/` inclus dans les commits.

## Transactions SQLite (mobile)

Le plugin ouvre une transaction autour de chaque `execute` / `run` / `executeSet`. Pour en grouper plusieurs : `writeExclusively` (`serialize-writes.util.ts`), `beginTransaction()` de l’API, puis `transaction=false` sur chaque écriture. Jamais `execute('BEGIN')`. `PRAGMA foreign_keys` est sans effet dans une transaction. `isTransactionActive()` rend `{ result }`, pas un booléen.
