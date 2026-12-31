# Plan d'implémentation — Audit d'activité de l'application mobile (Commerciaux & Chefs de recouvrement)

## Objectif

Mettre en place pour l'application mobile terrain (`mobile/`) un système complet de journalisation des actions des **commerciaux (`PROMOTER`)** et des **chefs de recouvrement (`RECOVERY_MANAGER`)**, consultable dans le frontend web d'administration (`frontend/`) sous la permission `ROLE_AUDIT`, en s'appuyant sur l'architecture éprouvée de l'audit Espace Client (`customer_activity_log` / `UserJournalService` / `/audit`) tout en l'adaptant aux réalités du terrain (**offline prolongé en SQLite**, **double profil Commercial / RM**, **Sync Engine v2**, **cloisonnement multi-agence**).

---

## Architecture cible

```mermaid
flowchart LR
    subgraph Mobile["Application Mobile (Ionic 9 / SQLite v73)"]
        UI["Écrans Commercial & Chef RM\n(Router, Writes, Sync v2, RM Ops)"]
        INT["MobileTelemetryInterceptor\n(Headers corrélation + HTTP_ERROR)"]
        JRN["MobileActivityJournalService\n(sanitize + file SQLite + flush batch)"]
        SQLITE[("SQLite local\nmobile_activity_queue\n(max 2000, scopé username)")]
        UI --> JRN
        INT --> JRN
        JRN --> SQLITE
    end

    subgraph Backend["Backend Spring Modulith (module mobilesync)"]
        ING["POST /api/v2/mobile/activity-logs\n(batch max 50, idempotent event_id)"]
        SRV["Hooks serveur (SOURCE=SERVER)\nSync v2 push / rejets / conflits"]
        SVC["MobileActivityLogService\n(anti-usurpation JWT, purge 180j @SchedulerLock)"]
        PG[("PostgreSQL\nmobile_activity_log\n(Flyway V176 + JSONB)")]
        ADM["GET /api/v1/mobile-activity-logs\n(/, /summary, /sessions/{id})\n@PreAuthorize(ROLE_AUDIT)"]
        ING --> SVC
        SRV --> SVC
        SVC --> PG
        ADM --> SVC
    end

    subgraph Frontend["Frontend Admin Web (Angular 21 / --ely-*)"]
        NAV["Administration > Accès & Audit\n• Audit espace client (/audit)\n• Audit mobile terrain (/audit/mobile)"]
        PAGE["MobileActivityAuditComponent\nKPIs, filtres Commercial/RM/Offline,\ntimeline de session, export CSV"]
        NAV --> PAGE
    end

    SQLITE -- "Flush batch (fin de sync, reprise réseau, background, timer 30s)" --> ING
    PAGE --> ADM
```

---

## Points soumis à validation utilisateur

> [!IMPORTANT]
> **Décisions structurantes à confirmer avant implémentation :**
>
> 1. **Emplacement dans le menu web Admin (`Administration > Accès & Audit`)** :
>    - **Option recommandée (A)** : Ajouter une deuxième entrée dédiée **« Audit mobile terrain »** (`/audit/mobile`, icône `smartphone`, `ROLE_AUDIT`) juste sous **« Audit espace client »** (`/audit`, renommé depuis « Audit »). Cela garde les deux écrans clairs, rapides et indépendants (filtres et KPIs très différents : client/téléphone vs agent/profil/offline/sync).
>    - *Alternative (B)* : Un écran unique `/audit` avec 2 onglets (« Espace client » / « Application mobile »).
>
> 2. **Événements pré-connexion (avant obtention du JWT)** :
>    - **Option recommandée (A)** : Autoriser `POST /api/v2/mobile/activity-logs` sans JWT uniquement pour une liste blanche restreinte d'événements pré-auth (`APP_OPEN`, `LOGIN_ATTEMPT`, `LOGIN_FAILED`, `DEVICE_NOT_AUTHORIZED`), avec anti-usurpation strict (`username` et `actorProfil` forcés à `null` côté serveur hors JWT ; le login tenté reste dans `metadata.attemptedUsername`), et exempter cette route dans `DeviceAuthorizationFilter` et `AgencyWriteRoutes`. Cela permet de diagnostiquer les échecs de connexion et les appareils refusés sur le terrain.
>    - *Alternative (B)* : Exiger un JWT valide sur tous les envois (les événements pré-auth restent en file locale et ne sont poussés qu'après une connexion réussie).
>
> 3. **Droit d'accès & cloisonnement multi-agence** :
>    - **Option recommandée (A)** : Permission `ROLE_AUDIT` (identique à l'audit espace client), avec **cloisonnement par agence** automatique : un utilisateur rattaché à une agence ne voit que les logs de son agence (`agency_id = user.agencyId`), tandis qu'un profil global (`ADMIN` / `SUPER_ADMIN` sans agence fixe) voit tout et peut filtrer par agence.
>    - Souhaitez-vous aussi donner l'accès en lecture de son agence au profil `GESTIONNAIRE` (s'il n'a pas déjà `ROLE_AUDIT`) ?
>
> 4. **Granularité de la navigation (`SCREEN_VIEW`)** :
>    - **Option recommandée (A)** : Journaliser les changements d'écran (`SCREEN_VIEW`) en filtrant les répétitions consécutives et en normalisant les IDs dans les URLs (`/clients/:id`, `/distributions/:id`), avec possibilité de couper la télémétrie par flag d'environnement (`telemetryEnabled`).

---

## Changements proposés

### 1. Backend (`backend/` — module `mobilesync`, version `2.62.2` → `2.63.0`)

Placement dans le module Spring Modulith **`mobilesync`** (`CLOSED`, déjà connecté à `entities`, `securities`, `shared`, `client`, `organization`, `inventory`, `sale`, `tontine`, `carnet`, `commercialstock :: api`) → **zéro nouvelle dépendance inter-modules, zéro cycle**.

#### [NEW] `backend/src/main/resources/db/migration/V176__mobile_activity_log.sql`
Création de la table `mobile_activity_log` et de ses index optimisés pour l'audit multi-critères :
```sql
CREATE TABLE IF NOT EXISTS mobile_activity_log (
    id              BIGSERIAL PRIMARY KEY,
    event_id        UUID         NOT NULL,
    occurred_at     TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    received_at     TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    source          VARCHAR(20)  NOT NULL,          -- MOBILE_APP | SERVER
    category        VARCHAR(40)  NOT NULL,          -- AUTH | NAVIGATION | SYNC | BUSINESS | RM_ACTION | ERROR
    event_type      VARCHAR(80)  NOT NULL,
    username        VARCHAR(100),                   -- résolu depuis le JWT (anti-usurpation)
    actor_profil    VARCHAR(40),                    -- PROMOTER | RECOVERY_MANAGER | ...
    agency_id       BIGINT,                         -- résolu depuis UserDetailsImpl.getAgencyId()
    entity_type     VARCHAR(40),                    -- CLIENT | DISTRIBUTION | RECOVERY | RM_FIELD_VISIT | ...
    entity_uid      VARCHAR(80),                    -- sync_uid ou identifiant métier
    offline         BOOLEAN      NOT NULL DEFAULT FALSE,
    device_id       VARCHAR(64),
    session_id      VARCHAR(64),
    platform        VARCHAR(20),
    app_version     VARCHAR(40),
    screen          VARCHAR(200),
    http_status     INTEGER,
    message         VARCHAR(1000),
    metadata        JSONB,
    ip              VARCHAR(64),
    user_agent      VARCHAR(512)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_mobile_activity_log_event_id ON mobile_activity_log (event_id);
CREATE INDEX IF NOT EXISTS idx_mal_occurred ON mobile_activity_log (occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_mal_username_occurred ON mobile_activity_log (username, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_mal_profil_occurred ON mobile_activity_log (actor_profil, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_mal_agency_occurred ON mobile_activity_log (agency_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_mal_category_occurred ON mobile_activity_log (category, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_mal_event_type_occurred ON mobile_activity_log (event_type, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_mal_device_occurred ON mobile_activity_log (device_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_mal_session ON mobile_activity_log (session_id);
CREATE INDEX IF NOT EXISTS idx_mal_entity ON mobile_activity_log (entity_type, entity_uid);
```

#### [NEW] Entité, Repository, Specifications et Service dans `com.optimize.elykia.mobilesync`
- `domain/MobileActivityLog.java` : entité JPA alignée sur `V176` (`@JdbcTypeCode(SqlTypes.JSON)` pour `metadata`, horloge applicative `Clock` injectable pour respecter `SystemClockUsageTest`).
- `infrastructure/MobileActivityLogRepository.java` : `JpaRepository` + `JpaSpecificationExecutor` (`findExistingEventIds`, `findSessionTimeline`, `deleteOlderThan`).
- `infrastructure/MobileActivityLogSpecs.java` : filtres dynamiques (`username`, `actorProfil`, `agencyId`, `category`, `source`, `eventTypes`, `offline`, `entityType`, `entityUid`, `deviceId`, `sessionId`, `platform`, `appVersion`, `httpStatus`/`From`/`To`, `from`, `to`, `q` sur `message`/`screen`/`entityUid`/`username`, `outcome` `SUCCESS`/`FAILURE`/`INFO`).
- `application/MobileActivityLogService.java` :
  - `ingestMobileBatch(MobileActivityLogBatchRequest, String authorizationHeader)` : `MAX_BATCH = 50`, déduplication idempotente sur `eventId`, résolution anti-usurpation de `username`, `actorProfil` et `agencyId` depuis `SecurityAuthFacade` / `UserDetailsImpl`, assainissement `sanitizeMetadata` (retrait `pin`, `otp`, `token`, `password`, `secret`, `photo`, `authorization`, troncature chaînes > 500 chars).
  - `recordServerEvent(...)` (`@Transactional(propagation = REQUIRES_NEW)`) : appelé depuis `MobileSyncPushService` (résumé de lot push, conflits, rejets RBAC) et `RmMobileSyncPushHandler` (mutations RM critiques) afin de croiser les actions app et la réception serveur.
  - `search(criteria, pageable)`, `summarize(criteria)` (totaux, erreurs, échecs sync, actions offline, agents distincts, appareils distincts, sessions distinctes, répartition par profil `PROMOTER`/`RECOVERY_MANAGER`, par catégorie, par version d'app, top types d'événements), `sessionTimeline(sessionId, from, to, limit)`, `purgeExpired()` (`elykia.mobile.activity-log.retention-days:180`).
- `infrastructure/MobileActivityLogPurgeScheduler.java` : `@Scheduled(cron = "0 50 3 * * *")` + `@SchedulerLock(name = "purgeMobileActivityLogs", lockAtLeastFor = "PT2M", lockAtMostFor = "PT1H")`.

#### [NEW] Contrôleurs REST & DTOs dans `com.optimize.elykia.mobilesync.web`
- `MobileActivityLogController.java` :
  - `POST /api/v2/mobile/activity-logs` : réception des lots de l'app mobile (retourne `{ accepted, received }`).
- `MobileActivityLogAdminController.java` (`@RequestMapping("/api/v1/mobile-activity-logs")`, `@PreAuthorize("hasAuthority('" + UserPermissionConstant.AUDIT + "')")`) :
  - `GET /api/v1/mobile-activity-logs` (recherche paginée, tri `occurredAt DESC`, enforcement du cloisonnement agence).
  - `GET /api/v1/mobile-activity-logs/summary` (KPIs & agrégats).
  - `GET /api/v1/mobile-activity-logs/sessions/{sessionId}` (timeline chronologique complète d'une session terrain).
- `dto/MobileActivityLog*.java` : `BatchRequest`, `EventDto`, `Dto`, `SearchCriteria`, `SummaryDto`.

#### [MODIFY] Sécurité, Hooks serveur & Catalogue IA
- `backend/src/main/java/com/optimize/common/securities/security/agency/AgencyWriteRoutes.java` : ajouter `"/api/v2/mobile/activity-logs"` à `WITHOUT_AGENCY`.
- `backend/src/main/java/com/optimize/common/securities/security/jwt/DeviceAuthorizationFilter.java` : ajouter `path.startsWith("/api/v2/mobile/activity-logs")` dans `shouldNotFilter`.
- `backend/src/main/java/com/optimize/common/securities/security/WebSecurityConfig.java` : selon décision sur Q2, autoriser `POST /api/v2/mobile/activity-logs` (avec filtrage strict des événements anonymes dans `MobileActivityLogService`).
- `backend/src/main/java/com/optimize/elykia/mobilesync/application/MobileSyncPushService.java` : enregistrer un événement `SERVER` (`SYNC_PUSH_PROCESSED` / `SYNC_PUSH_REJECTED` / `SYNC_CONFLICT_SERVER`) sur chaque lot push traité.
- `backend/src/main/resources/ai/schema-catalog.json` : déclarer la table `mobile_activity_log` pour Elykia IA.
- `backend/pom.xml` : version `2.62.2` → `2.63.0`.

---

### 2. Application Mobile (`mobile/`, version `3.19.1` → `3.20.0`, SQLite `v72` → `v73`)

Respect strict des règles **Local-First** (écriture SQLite locale, envoi asynchrone sans bloquer le terrain) et **User-Specific Data Access** (file filtrée par `username` courant).

#### [NEW] Module `mobile/src/app/core/telemetry/`
- `mobile-activity-event.types.ts` : taxonomie typée :
  - **`AUTH`** : `APP_OPEN`, `LOGIN_ATTEMPT`, `LOGIN_SUCCESS`, `LOGIN_FAILED`, `TOKEN_REFRESH_FAILED`, `SESSION_EXPIRED`, `SESSION_EXPIRED_KEPT_DATA`, `DEVICE_NOT_AUTHORIZED`, `LOGOUT`, `DAILY_CONSENT_ACCEPTED`.
  - **`NAVIGATION`** : `SCREEN_VIEW`.
  - **`SYNC`** : `SYNC_BOOTSTRAP_STARTED`, `SYNC_BOOTSTRAP_SUCCESS`, `SYNC_BOOTSTRAP_FAILED`, `SYNC_PULL_SUCCESS`, `SYNC_PULL_FAILED`, `SYNC_PUSH_STARTED`, `SYNC_PUSH_SUCCESS`, `SYNC_PUSH_PARTIAL_ERROR`, `SYNC_PUSH_FAILED`, `SYNC_RETRY_TRIGGERED`, `RM_SYNC_SUCCESS`, `RM_SYNC_FAILED`, `DATA_BACKUP_CREATED`, `DATA_RESTORE_TRIGGERED`.
  - **`BUSINESS` (Commercial)** : `CLIENT_CREATED`, `CLIENT_UPDATED`, `DISTRIBUTION_CREATED`, `DISTRIBUTION_UPDATED`, `DISTRIBUTION_CANCELLED`, `RECOVERY_RECORDED`, `ORDER_CREATED`, `ORDER_SOLD`, `TONTINE_ENROLMENT_CREATED`, `TONTINE_COLLECTION_RECORDED`, `TONTINE_DELIVERY_CREATED`, `STOCK_REQUEST_CREATED`, `STOCK_RETURN_CREATED`, `RECEIPT_PRINTED`, `RECEIPT_PDF_SHARED`, `PAYROLL_DISPUTE_SUBMITTED`.
  - **`RM_ACTION` (Chef de recouvrement)** : `RM_FIELD_VISIT_RECORDED`, `RM_PAYMENT_PROMISE_RECORDED`, `RM_CREDIT_FIELD_CONTROL`, `RM_TONTINE_FIELD_CONTROL`, `RM_CREDIT_CARNET_VERIFIED`, `RM_TONTINE_CARNET_VERIFIED`, `RM_SOCIETY_SHARE_ADJUSTED`, `RM_CLOSE_CREDIT`, `RM_CASH_REMITTANCE_CREATED`, `RM_COLLECTOR_ASSIGNED`, `RM_CLIENT_CONTACT_UPDATED`, `RM_TONTINE_ENROLLED`.
  - **`ERROR`** : `HTTP_ERROR`, `SQLITE_ERROR`, `APP_ERROR`, `UNHANDLED_REJECTION`.
- `mobile-activity-sanitize.ts` : filtrage des clés sensibles (`password`, `token`, `refreshToken`, `pin`, `otp`, `secret`, `photo`, `cardPhoto`, `base64`) et troncature sécurisée.
- `mobile-telemetry-context.service.ts` : s'appuie sur `DeviceIdentityService` existant (`deviceId`, `platform`, `appVersion`), génère `sessionId` (UUID), maintient `username`, `actorProfil`, `currentScreen`, `isOnline`.
- `mobile-activity-queue.repository.ts` : persistance SQLite dans `mobile_activity_queue(event_id PRIMARY KEY, username, occurred_at, payload_json, created_at)` avec plafond 2 000 entrées (purge FIFO), lecture par lots de 50 filtrée par `(username = ? OR username IS NULL)`, suppression après acquittement serveur, et repli tampon mémoire si la DB n'est pas encore ouverte.
- `mobile-activity-journal.service.ts` :
  - `init()`, `track(eventType, category, props?)`, `bindUser(user)`, `unbindUser()`, `setScreen(screen)`, `flush()`.
  - Utilise `HttpClient(HttpBackend)` (évite boucles et DI circulaire) en attachant manuellement le `Bearer` token courant depuis `Preferences` / `AuthService` (sans déclencher `SessionExpiredInterceptor` en cas de 401 sur la télémétrie) et les en-têtes `X-Elykia-Device-Id`, `X-Elykia-Session-Id`, `X-Elykia-Platform`, `X-Elykia-App-Version`.
  - Flush déclenché : en fin de cycle de sync (`SyncEngineService` et `RmPendingSyncCoordinator`), sur `online` / `visibilitychange` / `appStateChange`, et sur timer 30 s si en ligne et file non vide.
- `mobile-telemetry.interceptor.ts` : ajoute les en-têtes de corrélation sur toutes les requêtes API et journalise `HTTP_ERROR` (en excluant `/api/v2/mobile/activity-logs`).
- `mobile-error-handler.ts` : `ErrorHandler` Angular global capturant `APP_ERROR` (et `unhandledrejection` dans `init()`).

#### [MODIFY] SQLite v73 & Instrumentation ciblée dans `mobile/`
- `mobile/src/app/core/services/database.service.ts` & `migration.service.ts` : ajout de la table `mobile_activity_queue` dans `createTables()` et migration `v72 → v73`.
- `mobile/src/app/app.module.ts` & `app.component.ts` : enregistrer `MobileTelemetryInterceptor` et `MobileErrorHandler`, initialiser `MobileActivityJournalService` dans `initializeApp()`, brancher `SCREEN_VIEW` sur `NavigationEnd` (avec normalisation d'URL), lier/délier l'utilisateur sur `selectAuthUser` / `logout`.
- **Instrumentation des points d'écriture existants (sans modifier la logique local-first)** :
  - `auth.service.ts` / `auth.effects.ts` : `LOGIN_ATTEMPT`, `LOGIN_SUCCESS`, `LOGIN_FAILED`, `SESSION_EXPIRED`, `SESSION_EXPIRED_KEPT_DATA`, `DEVICE_NOT_AUTHORIZED`, `LOGOUT`.
  - `core/sync-v2/sync-engine.service.ts` : `SYNC_BOOTSTRAP_*`, `SYNC_PULL_*`, `SYNC_PUSH_*` + appel `journal.flush()` en fin de sync.
  - `core/services/rm/rm-pending-sync.coordinator.ts` : `RM_SYNC_SUCCESS` / `RM_SYNC_FAILED` + `journal.flush()`.
  - Services d'écriture métier Commercial (`PendingDistributionService`, `RecoveryService`, `ClientService`, `OrderService`, `TontineWriteService`, `StockOutputService`, `ReceiptOutputService`, `PayrollDisputeService`) : `track(...)` avec `entityType`, `entityUid`, `offline: !navigator.onLine` et métadonnées légères (montant, nombre d'articles, mode).
  - Services d'écriture Chef de recouvrement (`rm/*-write.service.ts`, `rm-enrolment.ts`, `rm-cash-remittance`, `rm-field-visit`, `rm-payment-promise`) : `track(...)` catégorie `RM_ACTION`.
- `mobile/package.json`, `mobile/src/environments/environment.ts`, `mobile/src/environments/environment.prod.ts` : ajout de `telemetryEnabled: true` et bump `3.19.1` → `3.20.0`.

---

### 3. Frontend Admin Web (`frontend/`, version `3.41.1` → `3.42.0`)

100 % standalone Angular 21, lazy-loaded, control flow natif (`@if`/`@for`), tokens `--ely-*` (`0 hex / 0 font-family`), `AlertService` uniquement, conforme aux skills `frontend-ui-style`, `frontend-lazy-loading-migration` et `frontend-module-ui-migration`.

#### [NEW] `frontend/src/app/features/mobile-activity-audit/`
- `mobile-activity-audit.routes.ts` & `index.ts` : route lazy sur `/audit/mobile` protégée par `ROLE_AUDIT`.
- `constants/mobile-audit-taxonomy.ts` : libellés français des catégories (`AUTH`, `NAVIGATION`, `SYNC`, `BUSINESS`, `RM_ACTION`, `ERROR`), sources (`MOBILE_APP`, `SERVER`), profils (`PROMOTER` → *Commercial*, `RECOVERY_MANAGER` → *Chef de recouvrement*), types d'événements et helper `isFailureEvent`.
- `services/mobile-activity-audit.service.ts` (+ `.spec.ts`) : appels `GET /api/v1/mobile-activity-logs`, `/summary`, `/sessions/{sessionId}`.
- `pages/mobile-activity-log-list/mobile-activity-log-list.component.{ts,html,scss}` (+ `.spec.ts`) :
  - **En-tête** : fil d'Ariane, titre *Journal application mobile*, bouton *Actualiser*.
  - **Bandeau KPI** : *Événements*, *Agents actifs*, *Actions hors ligne*, *Échecs sync / erreurs*, *Sessions*.
  - **Presets rapides** : `Aujourd'hui`, `24 h`, `7 j`, `30 j` | `Commerciaux`, `Chefs de recouvrement`, `Hors ligne`, `Sync & Erreurs`, `Auth en échec`.
  - **Filtres avancés** : Agent (`username`), Profil (`PROMOTER` / `RECOVERY_MANAGER`), Agence (pour profil global), Catégorie, Type d'événement, Source (`MOBILE_APP` / `SERVER`), Mode (`Hors ligne` / `En ligne`), Résultat (`SUCCESS` / `FAILURE` / `INFO`), Entité (`entityType` / `entityUid`), Appareil (`deviceId`), Version app, Recherche texte.
  - **Tableau paginé** : Date/heure (GMT), Agent + badge profil, Mode (badge Hors ligne / En ligne), Catégorie, Événement, Entité, Écran / Message, Appareil / Version, Actions (*Détail*, *Timeline session*).
  - **Tiroir latéral** : détail complet + JSON métadonnées + **Timeline chronologique de la session terrain** (reconstitution complète de la tournée) + filtres rapides par agent/appareil + export CSV (max 5 000 lignes).

#### [MODIFY] Routing & Navigation `frontend/`
- `frontend/src/app/app.routes.ts` : ajouter la route lazy `audit/mobile` avec `NgxPermissionsGuard` (`ROLE_AUDIT`).
- `frontend/src/app/core/navigation/app-modules.registry.ts` : dans le module `admin`, section `Accès & Audit`, renommer `admin.audit` en **« Audit espace client »** (`/audit`) et ajouter `admin.audit-mobile` **« Audit mobile terrain »** (`/audit/mobile`, icône `smartphone`, `permissions: ['ROLE_AUDIT']`).
- `frontend/package.json` : version `3.41.1` → `3.42.0`.

---

### 4. Documentation, Guide Utilisateur, RAG & Changelog
- `user-guide/docs/admin/` : documenter l'écran **Audit mobile terrain** (filtres, suivi Commercial/RM, timeline de session, mode hors ligne, rétention 180 j).
- Régénération de l'index RAG : `python3 user-guide/generate_rag_index.py` → commit de `backend/src/main/resources/ai/user-guide-index.json`.
- `docs/CHANGELOG.md` : entrées pour Backend `2.63.0`, Frontend `3.42.0`, Mobile `3.20.0`.
- `memory-bank/activeContext.md` : mise à jour du contexte actif.
- Copie du plan validé dans `.cursor/plans/mobile_activity_audit.plan.md` (règle `include-cursor-plans-in-commits`).

---

## Plan de vérification

### Tests automatisés
1. **Backend** :
   - Tests unitaires : `MobileActivityLogServiceTest` (ingestion batch, idempotence `eventId`, anti-usurpation JWT, sanitization metadata, filtrage pré-auth anonyme, cloisonnement agence, summary, purge), `MobileActivityLogAdminControllerTest` (`ROLE_AUDIT` 200 vs 403).
   - Tests d'architecture & règles : `ModularityTests`, `SystemClockUsageTest`, `python3 .github/scripts/check-flyway-versions.py`.
   - Commandes :
     ```bash
     cd backend && mvn test -Dtest=MobileActivityLogServiceTest,MobileActivityLogAdminControllerTest,ModularityTests,SystemClockUsageTest
     ```
2. **Mobile** :
   - Tests unitaires Vitest : `mobile-activity-sanitize.spec.ts`, `mobile-activity-queue.repository.spec.ts` (isolation par `username`, cap 2 000, FIFO), `mobile-activity-journal.service.spec.ts` (enqueue offline, flush batch, retry sur erreur réseau, `telemetryEnabled: false`), `mobile-telemetry.interceptor.spec.ts` (headers + non-récursion sur `/api/v2/mobile/activity-logs`).
   - Commandes :
     ```bash
     cd mobile && npm run test:ci && npm run build
     ```
3. **Frontend** :
   - Tests unitaires Vitest : `mobile-activity-audit.service.spec.ts`, `mobile-activity-log-list.component.spec.ts`.
   - Contrôles architecture & tokens :
     ```bash
     python3 .github/scripts/check-frontend-architecture.py
     python3 .github/scripts/check-frontend-design-tokens.py
     cd frontend && npm run test:ci && npm run build
     ```
4. **Tests E2E Full-System (`e2e-system-update`)** :
   - Ajout de `mobile/e2e/system/08-mobile-activity-audit.spec.ts` (saisie offline Commercial + RM → synchro → vérification que les événements arrivent dans `/api/v1/mobile-activity-logs`).
   - Ajout d'un test dans `frontend/e2e/system/layer-4-analytics/` vérifiant la consultation `/audit/mobile`, les filtres profil/offline, la timeline de session et l'export CSV.

### Vérification manuelle
1. Connecter un **Commercial** sur l'app mobile, passer hors ligne, créer une collecte / vente, revenir en ligne et synchroniser → vérifier dans `/audit/mobile` la présence des événements `BUSINESS` (marqués *Hors ligne*) suivis de `SYNC_PUSH_SUCCESS` (app + serveur) et de la timeline de session complète.
2. Connecter un **Chef de recouvrement**, enregistrer une visite terrain / promesse de paiement hors ligne, synchroniser → vérifier le filtrage par profil *Chef de recouvrement* dans `/audit/mobile`.
3. Tester un compte non autorisé (sans `ROLE_AUDIT`) sur `/audit/mobile` et `/api/v1/mobile-activity-logs` → accès refusé (`403`).
4. Tester un compte auditeur rattaché à une agence → seuls les logs de son agence apparaissent.
