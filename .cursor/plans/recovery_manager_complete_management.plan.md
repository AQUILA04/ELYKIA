# Gestion complète du Chef de recouvrement (`RECOVERY_MANAGER`)

Date : 2026-12-30 (GMT). Statut : **validé** (décisions 1A, 2A, 3A, 4 = tous les lots).
Branche cible : `feat/recovery-manager-complete-management` (depuis `migration-develop`).
Profils concernés : Chef de recouvrement (`RECOVERY_MANAGER`, ex. `recov001`), Gestionnaire (`GESTIONNAIRE`, ex. `ges003`), Secrétaire / Caissier (`SECRETARY`, `CASHIER`), Commercial (`PROMOTER`), Administrateur (`ADMIN`).

---

## 1. Objectif & Contexte

Le profil **Chef de recouvrement (`RECOVERY_MANAGER`)** dispose déjà dans ELYKIA d'un socle opérationnel sur le terrain : contrôles de carnet crédit et tontine, clôtures totales/partielles de crédits échus, vérification de carnets, part société, plan du jour hors ligne, synchro mobile v2 unifiée (`RmMobileSyncPushHandler`), board `/report/daily/recovery`, commissions `V2-P2` (`RM_LATE_RECOVERY`), et inscriptions tontine `V2-R1` (serveur + web).

L'analyse au regard de la **globalité d'ELYKIA** (22 modules Spring Modulith, Finance v2, Multi-agence `L4-02`, Packs Tontine, Paie, Notifications, Elykia IA, Reçus authentifiés `ELY-XXXX-XXXX`, Mobile local-first) a mis en évidence **10 manques majeurs**. Ce plan couvre l'intégralité du cycle de gestion du recouvrement en **7 lots (Lot 0 à Lot 6)**.

---

## 2. Décisions métier validées

| # | Sujet | Décision retenue |
|---|---|---|
| **1A** | **Circuit de remise d'espèces RM** | Le RM soumet un **bordereau de remise RM** (regroupant ses encaissements `recovery_manager_operation` non remis, ventilés par commercial) directement à la caisse agence (Secrétaire / Caissier / Gestionnaire), validé avec billetage. Le commercial voit automatiquement la remise validée pour son compte. |
| **2A** | **Pré-recouvrement (crédits non échus)** | Maintien de l'interdiction d'encaissement RM avant `expectedEndDate` (frontière commerciale préservée), avec ouverture d'une vue **Pré-recouvrement / À risque** dédiée aux visites préventives, appels, promesses de paiement et contrôles de carnet. |
| **3A** | **Navigation Web Admin du RM** | Ajout d'un hub dédié `/recovery` et d'une section structurée **Recouvrement terrain** dans le module existant `sale` (**Ventes & Recouvrement**), tout en masquant les écrans non pertinents pour le profil `RECOVERY_MANAGER`. |
| **4** | **Périmètre d'exécution** | Exécution complète des **7 lots (Lot 0 à Lot 6)** séquentiellement. |

---

## 3. État des lieux & Matrice des 10 manques

| # | Domaine | Constat dans le code | Lot couvrant |
|---|---|---|---|
| **M1** | **Écarts de carnet (Bug 403 + Suivi)** | `app-modules.registry.ts` affiche `/carnet-ecarts` au RM, mais `CarnetEcartController` bloque en **HTTP 403**. Aucune vue mobile de suivi ni escalade des rejets commerciaux. | Lot 0, Lot 4, Lot 5 |
| **M2** | **Circuit Caisse & Remise d'espèces RM** | Aucun bordereau de remise RM → Caisse agence, ni rapprochement "cash en main", ni UI `FinanceOwnDesk` dédiée au RM. | Lot 2, Lot 4, Lot 5 |
| **M3** | **Reçus client authentifiés (`ELY-XXXX-XXXX`)** | `closeCredits` (web) et `RmCloseSheetComponent` (mobile) n'émettent aucun reçu client (ni code d'authenticité, ni PDF, ni ticket Bluetooth `ReceiptOutputService`). | Lot 0, Lot 2, Lot 5 |
| **M4** | **Annulation / Extourne encadrée d'opération RM** | Aucun workflow de demande/approbation d'annulation sur `RecoveryManagerOperation` avec extourne `CreditTimeline` et recalcul paie/caisse. | Lot 0, Lot 2 |
| **M5** | **CRM Recouvrement (Visites, Promesses PTP, Contentieux)** | Impossible de consigner une visite sans encaissement (absent, refus, déménagé, litige), une promesse de paiement avec échéance, ni une escalade contentieuse vers le gestionnaire. | Lot 1, Lot 4, Lot 5 |
| **M6** | **Hub Web dédié & Gestion Web des Tournées** | Expérience web fragmentée sur 4 modules ; `RecoveryFieldDayPlan` limité au mobile (pas de préparation au bureau, pas d'historique ni taux de réalisation). | Lot 3, Lot 4 |
| **M7** | **Inscriptions Tontine RM (`V2-R1`) sur Mobile** | Livré uniquement backend + web ; absent de `mobile/src/app/rm-tabs/`. | Lot 5 |
| **M8** | **Balance âgée, Pré-recouvrement & Risque territorial** | Pas de balance âgée (`1-7 j`, `8-30 j`, `31-60 j`, `61-90 j`, `>90 j`), pas de détection pré-recouvrement, pas de matrice risque commercial/localité. | Lot 3 |
| **M9** | **Cloisonnement Multi-agence (`L4-02`)** | `RecoveryManagerOperation` et `RecoveryFieldDayPlan` sans `agency_id` ; `RecoveryBoardService` lit tous les retards sans filtre agence explicite. | Lot 0 |
| **M10** | **Notifications temps réel & Elykia IA** | Aucune notification RM sur écarts/promesses/remises/inscriptions ; `ROLE_AI_CHAT` absent du profil malgré le support `RECOVERY_MANAGER` dans `UserGuideRagService`. | Lot 0, Lot 6 |

---

## 4. Architecture Cible Globale

```mermaid
flowchart LR
    subgraph Terrain["Mobile RM (rm-tabs/ — Local-First SQLite + Sync v2)"]
        M_PLAN["Plan & Tournée du jour"]
        M_VISIT["Visites, Promesses (PTP) & Statuts"]
        M_CLOSE["Clôture + Reçu ELY-XXXX-XXXX (BT/PDF)"]
        M_CARNET["Contrôles & Suivi Écarts Carnet"]
        M_CASH["Ma Caisse Terrain & Bordereau Remise"]
        M_TONT["Inscriptions Tontine (V2-R1)"]
    end

    subgraph Web["Web Admin (Hub /recovery dans module sale — Angular 21 --ely-*)"]
        W_COCKPIT["Cockpit Recouvrement & Balance Âgée"]
        W_PORTFOLIO["Portefeuille Retards & Pré-recouvrement"]
        W_PTP["Agenda Promesses & Escalade Contentieux"]
        W_TOURS["Planification & Historique Tournées"]
        W_ECARTS["Suivi Écarts Carnet & Litiges"]
        W_REMIT["Remises Caisse RM & Rapprochement"]
    end

    subgraph Backend["Backend Spring Modulith (Multi-agence)"]
        CARNET["Module carnet\n(Operations, Plans, Visits/PTP,\nEscalations, CarnetEcart)"]
        FINANCE["Module finance\n(RmRemittance, CashDesk,\nReconciliation)"]
        SALE["Module sale\n(CreditLate, Aging, Pre-risk,\nReceipt Authenticity)"]
        TONTINE["Module tontine\n(V2-R1 Enrolments, Controls)"]
        NOTIF["Module notification + ai\n(Alertes PTP/Écarts + Elykia IA)"]
    end

    Terrain <-->|"Sync Engine v2\n(/api/v2/mobile/sync)"| Backend
    Web <-->|"REST /api/v1 & /api/v2\n(+ X-Agency-Id)"| Backend
    CARNET --> FINANCE
    CARNET --> SALE
    CARNET --> NOTIF
```

---

## 5. Détail des 7 Lots d'Implémentation

### Lot 0 — Fondations, Correctifs Critiques & Cloisonnement Multi-Agence
- **Flyway `V172__rm_agency_scope_and_receipt_code.sql`** :
  - Ajout `agency_id BIGINT` (+ backfill + index) sur `recovery_manager_operation` et `recovery_field_day_plan`.
  - Ajout sur `recovery_manager_operation` : `receipt_number VARCHAR(40)`, `authenticity_code VARCHAR(20)`, `status VARCHAR(20) DEFAULT 'ACTIVE'`, `cancelled_at TIMESTAMP`, `cancelled_by VARCHAR(100)`, `cancellation_reason TEXT`, `remittance_id BIGINT`.
- **`CarnetEcartController` & `CarnetEcartDecisionService`** :
  - Autoriser `ROLE_RECOVERY_MANAGER` sur `GET /api/v1/carnet-ecarts` (lecture scopée sur les contrôles émis par le RM courant, filtre `PENDING`/`ACCEPTED`/`REJECTED`).
  - Ajouter `POST /api/v1/carnet-ecarts/{key}/escalate` pour escalader un écart rejeté au gestionnaire.
- **Cloisonnement multi-agence** : filtrage systématique `AgencyContext.getCurrentAgencyId()` dans `RecoveryBoardService`, `RecoveryManagerService`, `RecoveryFieldPlanService`.
- **Permissions** : ajout `ROLE_AI_CHAT` et `ROLE_TONTINE_RM_ENROL` au profil `RECOVERY_MANAGER` (`application.yml` + `RecoveryManagerDefaultPermissionsInit`).

### Lot 1 — CRM Recouvrement : Visites Terrain, Promesses (PTP) & Escalade Contentieux
- **Flyway `V173__recovery_visits_promises_and_cases.sql`** :
  - `recovery_field_visit` (`id`, `sync_uid`, `agency_id`, `credit_id`, `client_id`, `recovery_manager_username`, `commercial_username`, `visit_date`, `channel`, `outcome`, `note`, `latitude`, `longitude`, `photo_object_key`, `created_at`).
  - `recovery_payment_promise` (`id`, `sync_uid`, `agency_id`, `credit_id`, `client_id`, `visit_id`, `recovery_manager_username`, `promised_amount`, `due_date`, `status`, `resolved_at`, `amount_realized`, `note`).
  - `recovery_case_status` (`credit_id` PK/FK, `agency_id`, `stage`, `assigned_rm_username`, `escalated_at`, `escalated_by`, `escalation_reason`, `manager_decision`, `manager_decided_by`, `updated_at`).
- **Backend** : `RecoveryVisitAndPromiseService`, `RecoveryCaseController` (`/api/v2/recovery/visits`, `/promises`, `/cases/{creditId}/stage`), rapprochement auto des promesses sur encaissement, job `@Scheduled` + `@SchedulerLock` (`RecoveryPromiseMonitorJob`) marquant `BROKEN` les promesses échues.
- **Sync v2** : ajout des mutations `RM_FIELD_VISIT` et `RM_PAYMENT_PROMISE` dans `RmMobileSyncPushHandler`.
- **Web & Mobile** : historique visites/promesses sur fiche crédit, agenda promesses & dossiers contentieux web, saisie visite/promesse hors ligne sur mobile avec alerte promesses du jour.

### Lot 2 — Trésorerie RM : Bordereaux de Remise (1A), Reçus Authentifiés (`ELY-XXXX-XXXX`) & Annulation Encadrée
- **Flyway `V174__rm_cash_remittance_and_cancellation.sql`** :
  - `recovery_manager_remittance` (`id`, `agency_id`, `reference`, `authenticity_code`, `recovery_manager_username`, `business_date`, `expected_amount`, `declared_amount`, `received_amount`, `gap_amount`, `ticketing_json`, `status`, `received_by`, `received_at`, `note`).
  - `recovery_operation_cancel_request` (`id`, `agency_id`, `operation_id`, `requested_by`, `requested_at`, `reason`, `status`, `decided_by`, `decided_at`, `decision_note`).
- **Reçu client authentifié** : génération `receipt_number` + `authenticity_code` (`ELY-XXXX-XXXX`) à chaque `RecoveryManagerOperation`, export PDF `GET /api/v1/recovery-manager/operations/{id}/receipt/pdf` (thème `elykia-pdf-style`).
- **Remise caisse RM (1A)** : `GET /api/v2/recovery/remittances/pending-balance`, `POST /api/v2/recovery/remittances`, `POST /api/v2/recovery/remittances/{id}/validate` (intégration trésorerie `finance` + reçu authentifié + visibilité côté commercial).
- **Annulation encadrée** : `POST /api/v1/recovery-manager/operations/{id}/cancel-request` + `approve`/`reject` gestionnaire/admin (extourne `CreditTimeline`, maj caisse & paie `V2-P1/V2-P2`, bloquée si déjà incluse dans une remise validée).
- **Web & Mobile** : écran `/recovery/remittances`, onglet Remises RM dans `Finance`, reçu PDF & annulation sur opérations, impression/partage reçu Bluetooth/PDF dans `RmCloseSheetComponent` (`ReceiptOutputService`).

### Lot 3 — Analytique Avancée : Balance Âgée, Pré-recouvrement (2A) & Risque Territorial
- **`RecoveryAnalyticsController` (`/api/v2/recovery/analytics/**`)** :
  - `GET /aging` : balance âgée (`1-7 j`, `8-30 j`, `31-60 j`, `61-90 j`, `> 90 j`).
  - `GET /pre-delinquency` : crédits non échus à risque (échéance ≤ 10 j avec taux payé < 70 %, ou sans paiement depuis ≥ 7 j) — actions préventives uniquement, sans encaissement RM (2A).
  - `GET /risk-matrix` : risque par commercial & localité (encours retard, taux retard, écarts ouverts, promesses cassées, couverture carnet).
  - `GET /tours/history` : historique des `RecoveryFieldDayPlan` avec taux de réalisation.
- **Web** : graphiques Chart.js (`--ely-*` via `bi-theme-palette.util.ts`), onglet Pré-recouvrement, matrice risque cliquable vers création de tournée.

### Lot 4 — Hub Web Dédié `/recovery` (3A) & Planification Web des Tournées
- **Feature standalone lazy-loaded `frontend/src/app/features/recovery/`** (`recovery.routes.ts`, `index.ts`, 0 hex / 0 `font-family`, kit `frontend-ui-style`) :
  - `/recovery` : Cockpit Recouvrement (KPIs, balance âgée, promesses du jour, écarts en attente, cash en main).
  - `/recovery/tours` : Planification web & historique des tournées (`RecoveryFieldDayPlan` synchronisé avec le mobile).
  - `/recovery/promises` : Agenda Promesses & Relances.
  - `/recovery/cases` : Dossiers & Escalades Contentieux.
  - `/recovery/remittances` : Ma Caisse & Remises RM.
  - `/recovery/carnet-gaps` : Suivi de mes écarts de carnet & litiges.
- **`app-modules.registry.ts` (3A)** : section structurée **Recouvrement terrain** dans le module `sale` (`Ventes & Recouvrement`) et épuration des entrées non pertinentes pour `RECOVERY_MANAGER`.

### Lot 5 — Complétude Mobile (`rm-tabs/`) : V2-R1 Tontine, Suivi Écarts & Ma Caisse
- **Migration SQLite `v71`** : tables locales `rm_field_visits`, `rm_payment_promises`, `rm_enrolments`, `rm_carnet_gaps_mirror` (filtrées par utilisateur connecté).
- **Inscriptions Tontine RM (`V2-R1` mobile)** : inscription client tontine (libre ou pack publié) via `sync_outbox` (`RM_TONTINE_ENROLMENT`) + suivi des prises en charge & réaffectations.
- **Suivi écarts carnet mobile** : consultation des écarts émis (En attente / Acceptés / Rejetés + motif) + escalade.
- **Ma caisse & Reçu client** : `ReceiptOutputService` après clôture + écran **Ma caisse du jour** dans **Plus**.

### Lot 6 — Notifications, Elykia IA, Catalogue IA, Guide Utilisateur & Tests Full-System
- **Notifications (`notification`)** : alertes bidirectionnelles RM ↔ Gestionnaire (écarts, promesses échues, remises, inscriptions tontine RM, escalades contentieux, demandes d'annulation).
- **Elykia IA (`ai`)** : mise à jour `backend/src/main/resources/ai/schema-catalog.json` et `sql-examples.json`, activation `ROLE_AI_CHAT` pour `RECOVERY_MANAGER`.
- **Guide Utilisateur & RAG** : mise à jour `user-guide/docs/recovery-manager/{index,web,mobile}.md` et `manager/`, régénération `backend/src/main/resources/ai/user-guide-index.json`.
- **Changelog & Versions** : `docs/CHANGELOG.md` + bump versions Backend, Frontend, Mobile (3 fichiers alignés).

---

## 6. Vérification & Tests

- **Backend** : `mvn test -Dtest=ModularityTests`, tests unitaires & Testcontainers Postgres par lot (`CarnetEcartControllerTest`, `RecoveryVisitAndPromiseServiceTest`, `RecoveryManagerRemittanceServiceTest`, `RecoveryAnalyticsServiceTest`, `RmMobileSyncPushHandlerTest`, `FlywayProductionUpgradeIntegrationTest`).
- **Frontend** : `npm run test:ci` (Vitest), `check-frontend-architecture.py`, `check-frontend-design-tokens.py`.
- **Mobile** : `npm run test:ci` (Vitest) sur SQLite `v71`, services RM et `RmSyncV2BridgeService`.
- **E2E Full-System** (`e2e-system-update`) :
  - `frontend/e2e/system/` Layer 3 : Tournée web → Visite & Promesse → Clôture + Reçu `ELY-XXXX-XXXX` → Remise caisse RM → Validation caisse → Écart carnet consulté & escaladé.
  - `mobile/e2e/system/` : extension `05-rm-sync-v2-unified-outbox.spec.ts` (visite/promesse hors ligne, V2-R1 tontine, reçu client).
