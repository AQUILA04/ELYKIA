---
name: Plan d'implémentation étape par étape — Migration Frontend & Chantiers 2027
overview: Plan d'implémentation exécutable, vérifié sur le code réel de migration-develop (Backend 2.36.0 / Flyway V109, Frontend 3.21.0, Mobile 3.6.0 / SQLite v46, Customer-space 0.20.0), orchestrant étape par étape la Validation des clients 2027, les Packs tontine prédéfinis (+ alignement Mobile Lot 9), la Gestion du personnel & Paie (nouveau module Modulith payroll), le Pilotage & Rapports, l'Administration et le nettoyage final post-production.
status: Prêt pour validation métier des arbitrages CH-xx / Q-xx et lancement des maquettes de l'Étape 1.
branch: migration/plan-implementation-2027
source_plan: .cursor/plans/ordre_migration_frontend_2027.plan.md
specs:
  - docs/cahiers-des-charges/cahier-des-charges-validation-clients-2027-elykia.pdf
  - docs/cahiers-des-charges/cahier-des-charges-packs-tontine-elykia.pdf
  - docs/cahiers-des-charges/cahier-des-charges-gestion-personnel-elykia.pdf
---

# Plan d'implémentation étape par étape — Migration & Chantiers 2027

> **Base vérifiée dans le code (`migration-develop`, 2026-12-14 GMT) :**
> - **Backend** `2.36.0` (Java 25, Spring Boot 4.2.0, Spring Modulith 2.2.0 — **20 modules**, dernière migration Flyway : **`V109__oauth2_security_facade.sql`**, prochaine libre : **`V110`**).
> - **Frontend admin** `3.21.0` (Angular 21 LTS standalone, design system `--ely-*`, cliquet CI `.github/design-tokens-baseline.json` : `3 408 hex / 602 font-family` réels dans `features/*`).
> - **Mobile terrain** `3.6.0` (Ionic 9 standalone Option 2B, Angular 21, Capacitor 8.6, local-first SQLite **`v46`**, prochaine libre : **`v47`**).
> - **Espace client** `0.20.0` (Angular 20.3, Ionic 8, Capacitor 8.4).
>
> **Règles transverses non négociables :**
> 1. **Rigueur opérationnelle (skill `elykia-operations-rigor`) :** aucun lot touchant argent, stock, dette, statut, droit, reçu ou synchro n'est livré sans sa table « Cas qui faussent l'opération » et un test d'exécution par ligne.
> 2. **Architecture Frontend (`frontend-lazy-loading-migration`, `frontend-module-ui-migration`, `frontend-ui-style`) :** 100 % standalone Angular 21, `*.routes.ts`, `index.ts`, `@if`/`@for`/`@switch`, `AlertService`, 0 hex / 0 `font-family` littéral, uniquement `--ely-*` et kit `shared/ui`, jamais le mot « domaine » dans l'UI.
> 3. **Code en anglais, écran en français** (`memory-bank/systemPatterns.md`).
> 4. **Mobile local-first (`mobile-local-first-architecture`, `user-specific-data-access`, `mobile-version-bump`) :** écritures métier sur SQLite, filtrage strict `commercialUsername` / agence, API uniquement pour chargement initial & synchro, incrément simultané des 3 fichiers de version.
> 5. **Documentation & Gouvernance PR :** chaque lot livré met à jour `backend/src/main/resources/ai/schema-catalog.json` (si DDL), `user-guide/docs/` + index RAG (`python user-guide/generate_rag_index.py`), `docs/CHANGELOG.md` (+ versions SemVer), `memory-bank/` et les plans `.cursor/plans/`.

---

## Sommaire

1. [Réalignement par rapport à `ordre_migration_frontend_2027.plan.md`](#1-réalignement-par-rapport-à-ordre_migration_frontend_2027planmd)
2. [État des lieux vérifié dans le code (`migration-develop`)](#2-état-des-lieux-vérifié-dans-le-code-migration-develop)
3. [Architecture cible & invariants Spring Modulith](#3-architecture-cible--invariants-spring-modulith)
4. [Feuille de route synthétique (Étapes 0 à 6)](#4-feuille-de-route-synthétique-étapes-0-à-6)
5. [Plan d'implémentation détaillé étape par étape](#5-plan-dimplémentation-détaillé-étape-par-étape)
   - [Étape 0 — Cadrage, arbitrages métier & maquettes](#étape-0--cadrage-arbitrages-métier--maquettes)
   - [Étape 1 — Clients : Lot Validation 2027 (Priorité 1)](#étape-1--clients--lot-validation-2027-priorité-1)
   - [Étape 2 — Clients (archivage, compteurs, doublons) & Services en ligne](#étape-2--clients-archivage-compteurs-doublons--services-en-ligne)
   - [Étape 3 — Tontine : Packs prédéfinis & Alignement Mobile (Lot 9)](#étape-3--tontine--packs-prédéfinis--alignement-mobile-lot-9)
   - [Étape 4 — Personnel & Paie (Module `equipe` + Module Modulith `payroll`)](#étape-4--personnel--paie-module-equipe--module-modulith-payroll)
   - [Étape 5 — Pilotage & Rapports (`pilotage`)](#étape-5--pilotage--rapports-pilotage)
   - [Étape 6 — Administration (`admin`), résiduels & nettoyage post-production](#étape-6--administration-admin-résiduels--nettoyage-post-production)
6. [Impacts ciblés sur les modules déjà livrés](#6-impacts-ciblés-sur-les-modules-déjà-livrés)
7. [Réservation des versions Flyway & SQLite Mobile](#7-réservation-des-versions-flyway--sqlite-mobile)
8. [Matrice des arbitrages métier (`CH-xx` / `Q-xx`)](#8-matrice-des-arbitrages-métier-ch-xx--q-xx)
9. [Table transversale « Cas qui faussent l'opération »](#9-table-transversale--cas-qui-faussent-lopération-)
10. [Runbook de bascule 2027, risques et plan de repli](#10-runbook-de-bascule-2027-risques-et-plan-de-repli)
11. [Checklist de validation de chaque PR vers `migration-develop`](#11-checklist-de-validation-de-chaque-pr-vers-migration-develop)

---

## 1. Réalignement par rapport à `ordre_migration_frontend_2027.plan.md`

Le document d'origine [`.cursor/plans/ordre_migration_frontend_2027.plan.md`](ordre_migration_frontend_2027.plan.md) précisait : *« Aucune vérification dans le code n'a été faite pour ce document. »* L'audit complet de `migration-develop` au 2026-12-14 impose **quatre ajustements structurants** :

| Point dans `ordre_migration_frontend_2027.plan.md` | Constat vérifié sur `migration-develop` | Conséquence sur le plan d'implémentation |
|---|---|---|
| **Étape 1 bis : Finance & Caisse, lots 1 à 4** (en parallèle avant janvier 2027) | **Déjà livré et fusionné** : Lots 1 à 8 + revue PR #316 (`V090`–`V101`, Backend `2.34.1`, Frontend `3.19.2`, Mobile `3.5.1`). Seul le Lot 9 (nettoyage code déprécié après mise en prod) reste différé. | L'Étape 1 bis disparaît du chemin critique : **toute la capacité pré-bascule peut être consacrée à Clients Validation 2027** (et au démarrage parallèle de Personnel Lot 4.1). |
| **Étape 3 : Refonte Tontine + Packs dans la même livraison** | **Refonte Tontine déjà livrée et fusionnée** : Lots 1 à 7 & 10 (PR #327, `V102`–`V108`, Backend `2.35.0`, Frontend `3.20.0` avec 15 écrans standalone `features/tontine/pages/v2/`). Restent différés Lot 8 (nettoyage) et **Lot 9 (alignement mobile)**. | Les **Packs tontine** se greffent directement sur Tontine v2 (`/api/v2/tontine/**`, `BigDecimal`, `TontineArticlePrice`, `CommercialStockTontineGateway`, `SaleLinePricing`). Le **Lot 9 mobile** fusionne avec les Packs mobiles pour ne modifier le mobile tontine qu'une seule fois. |
| **Façade OAuth2 / OIDC** (non mentionnée) | **Déjà fusionnée** (PR #336, `V109`, Backend `2.36.0`, Frontend `3.21.0`, Mobile `3.6.0`, Customer-space `0.20.0`). | La règle `RG-05` du cahier Personnel (blocage des accès « Suspendu » / « Sorti ») doit couvrir **les 3 modes** (`JWT`, `HYBRID`, `OAUTH2` externe & embarqué) et révoquer `RefreshToken` + `OAuth2Authorization`. |
| **Clôture d'exercice annuel** (`year_end_closure.plan.md`) | Plan validé (sans code), dépendant de Finance Lots 1–8. | À synchroniser en Étape 6.3 avec les nouveaux soldes (avoirs restitués en fin de contrat, dettes personnel, reliquats packs tontine, clients archivés). |

---

## 2. État des lieux vérifié dans le code (`migration-develop`)

### 2.1 Couverture de migration des 8 modules Frontend (`app-modules.registry.ts`)

| Module | État actuel | Écrans V2 Standalone (`0 hex / 0 font`) | Dossiers legacy / dette design-tokens réelle (`hex / fontFamily`) |
|---|---|---|---|
| **`sale`** | **V2 fusionné** (+ 2 legacy actifs) | `features/sale` (18 SA, `0/0`) | Actifs : `debt` (`41/12`), `carnet-ecart` (`31/5`). Dépréciés redirigés : `credit` (`518/143`), `orders` (`187/26`) |
| **`tontine`** | **V2 fusionné** (Lot 8 en attente) | `features/tontine/pages/v2/` (15 SA, `0/0`) | Dépréciés : `TontineModule` (`382/96` résiduel), `stock-tontine` (`49/0`) |
| **`stock`** | **Partiellement V2** (Magasin v2 livré) | 16 SA dans `features/stock/pages/` | NgModule `stock` (`412/56`), `article` (`48/15`), `article-type` (`27/14`), `inventory` (`166/28`), `out` (`38/0`), `history` (`32/0`) |
| **`finance`** | **V2 fusionné** (Lot 9 en attente) | `features/finance` (12 SA, `0/0`) | Actifs : `cash-desk` (`51/4`), `mobile-money-config` (`10/5`). Dépréciés : `accounting-day` (`2/0`), `expense` (`91/43`), `operation` (`16/0`), `deposit` (`17/0`) |
| **`clients`** | **À migrer (Étapes 1–2)** | Aucun (`mobile-money-config` SA partiel) | `client` (`140/20`), `account` (`39/17`), `client-registrations` (`49/3`), `customer-payments` (`22/12`), `mobile-money-config` (`10/5`) → **`260 hex / 57 font`** |
| **`equipe`** | **À migrer (Étape 4)** | Aucun | `commercial` (`56/4`), `gestion` (`20/0`), `locality` (`31/13`), `recruitment` (`31/9`) → **`138 hex / 26 font`** |
| **`pilotage`** | **À migrer (Étape 5)** | Aucun | `report` (`391/39`), `bi` (`123/0`) → **`514 hex / 39 font`** |
| **`admin`** | **À migrer (Étape 6)** | `tontine-allocation-admin` (`0/0`), `company-settings` (`51/1`) | `user` (`55/15`), `security` (NgMod `0/0`), `customer-activity-audit` (`19/5`), `parameters` (`24/0`) → **`149 hex / 21 font`** |

*(Hors 8 modules : `module-home` `0/0`, `auth` `35/1`, `license` `9/0`, `dashboard` `116/7`, `dashboard-chart` `6/0`, `notifications` `20/8`, `ai-chat` `53/1`.)*

### 2.2 Incohérences de validation clients vérifiées dans le code (à corriger en Étape 1)

| Critère | Frontend Web (`ClientAddComponent`) | Mobile Création (`new-client.page.ts`) | Mobile Édition (`edit-client.page.ts`) | Mobile RM (`RmClientEditSheetComponent`) | Espace Client (`auth.page.ts`) | Backend (`ClientService` / `V000`) |
|---|---|---|---|---|---|---|
| **Âge minimum** | **16 ans** (`minAgeValidator(16)`) | **18 ans** (`ageValidator(18)`) | **18 ans** | N/A | **18 ans** (`adultDateOfBirthValidator(18)`) | Non contrôlé |
| **Téléphone** | `^[0-9]{8}$` (aucun préfixe) | `^(90\|…\|70\|71\|72\|79\|78)[0-9]{6}` (**sans `$`**, accepte > 8 chiffres, inclut `72`) | Même regex **sans `72` et sans `$`** | `length >= 8` uniquement | `^(70\|71\|78\|79\|9[0-3]\|9[6-9])\d{6}$` (ancré, sans `72`) | Non vérifié en format ; index `V000` exclut 4 génériques (`96666666`, `92190477`, `92942691`, `92654127`) |
| **Pièce d'identité** | Obligatoire (sans format) | 6–26 car. | 6–26 car. | N/A | Différé sur `/onboarding` | Obligatoire (sans format) ; index `V000` exclut 2 génériques (`215723491254`, `213545654333333341`) |
| **GPS / Photo** | Facultatifs | Photo face + GPS obligatoires | Photo fac., GPS obligatoire | GPS facultatif | Photo face + GPS obligatoires | Non contrôlés |
| **Date de saisie terrain** | Date serveur | Absente du `ClientDto` | Absente du `ClientDto` | N/A | Date serveur | `syncDate` uniquement — **pas de `capturedAt`** (`RG-14`) |
| **Statut d'activation** | `PENDING / ACTIVE / REJECTED` | **Inconnu** (absent de SQLite `clients`) | **Inconnu** | **Inconnu** | `PENDING` / `REJECTED` seulement | `CHECK` `V002` limité à 3 valeurs ; `isActivationActive()` traite `null` comme `true` |

### 2.3 Inventaire exhaustif des 12 points d'entrée d'opérations clients (`RG-31`)

Vérifié dans `backend/src/main/java/com/optimize/elykia/` :

| # | Module | Endpoint | Point d'entrée service | Contrôle actuel | Comportement cible 2027 |
|---|---|---|---|---|---|
| 1 | `sale` | `POST /api/v1/credits` | `CreditSaleService.createCredit` (`creditControlProcess`) | **Aucun** | **Refus si non `ACTIVE`** (et `PROMOTER` selon `Q-07`) |
| 2 | `sale` | `POST /api/v2/sales/distributions` & `@Deprecated PATCH /api/v1/credits/distribute-articles` | `CreditSaleService.distribute` (aussi appelé par `OrderService.soldOrder`) | `validateClientOperation()` (`PROMOTER` seul) | **Refus si non `ACTIVE`** |
| 3 | `sale` | `POST /api/v1/credits/rattrapage` | `RattrapageCreditService.createRattrapage` | **Aucun** | **Refus si non `ACTIVE`** |
| 4 | `sale` | `POST /api/v1/orders` | `OrderService.createOrder(dto, source)` | **Aucun** | **Refus si non `ACTIVE`** (couvre staff + espace client) |
| 5 | `sale` | `POST /api/v2/cash-sales` | `PosCashSaleService.sell` (`attachBuyer`) | Aucun (`clientId` fac.) | **Autorisé** : si client `DORMANT`/`ARCHIVED`, traité en client de passage (ou détaché proprement) |
| 6 | `tontine` | `POST /api/v1/tontines/members` & `/add-list` | `TontineService.registerMember(dto, source)` | **Aucun** | **Refus si non `ACTIVE`** (couvre web, mobile, espace client, décision demande) |
| 7 | `tontine` | `POST /api/v2/tontine/self-service/membership-requests` | `TontineMembershipRequestService.submit` | **Aucun** | **Refus si non `ACTIVE`** dès la soumission |
| 8 | `client` | `POST /api/v1/accounts`, `/sync`, `PUT /{id}`, `POST /activate/{id}` | `AccountService.openAccount` / `updateAccount` / `changeStatus` | `requireActiveClient` (absent sur `changeStatus`) | **Refus si non `ACTIVE`** partout (y compris `changeStatus`) |
| 9 | `customer` | `POST /api/v1/clients/{id}/adhesions`, `/{type}/top-up`, `/adhesion-submissions/{id}/validate` | `AdhesionService.applySubscribe` / `applyTopUp`, `CustomerAdhesionRequestService.validate` | `requireActiveAccount` seul | **Refus si non `ACTIVE`** |
| 10 | `customer` | `POST /api/customer/orders`, `/tontine/join`, `/adhesions/declarations` | `CustomerPortalService` → `CustomerOnboardingService.assertPortalFeatureAllowed` | Bloque `PENDING`/`REJECTED` seulement | **Refus si `DORMANT`/`ARCHIVED`** avec message métier d'invitation au renouvellement |
| 11 | `carnet` | `PATCH /api/v1/recovery-manager/clients/{id}/contact` | `RecoveryFieldPlanService.updateClientContact` → `ClientService.updatePhoneAndGeo` | Unicité tél. seulement | **Autorisé sur `DORMANT`**, mais **ne renouvelle jamais** le client (`RG-25`) |
| 12 | `sale` / `tontine` | Encaissements sur existant (recouvrements, cotisations, commandes/livraisons tontine en cours) | `CreditRecoveryApplicationService`, `TontineService.recordCollection`, `TontineDeliveryService` | Aucun blocage | **Maintenu ouvert** sur `DORMANT` selon `CH-04 = B` (recommandé) |

---

## 3. Architecture cible & invariants Spring Modulith

La vérifiabilité de `ModularityTests` (`20 modules` → **`21 modules`** en Étape 4) impose trois décisions d'architecture strictes :

```
                     ┌──────────────┐
                     │   entities   │  (OPEN)
                     └──────┬───────┘
                            ▼
                     ┌──────────────┐
                     │  securities  │  (OPEN) ◄── SPI optionnel / UserAccount.active + révocation tokens (RG-05)
                     └──────┬───────┘
                            ▼
                     ┌──────────────┐
                     │    shared    │  (OPEN)
                     └──────┬───────┘
                            ▼
                     ┌──────────────┐
                     │    client    │  (OPEN) ──► SPI ClientOngoingOperationPort (implémenté par sale, tontine, client)
                     └──────┬───────┘         ──► Événements Spring (ClientStatusChangedEvent) écoutés par notification/audit
                            ▼
                 ┌──────────────────────┐
                 │     organization     │  (OPEN) ──► Dossiers personnel & Contrats (Lot 4.1, zéro dép. finance/sale)
                 └──────────┬───────────┘
          ┌─────────────────┼─────────────────┐
          ▼                 ▼                 ▼
     ┌─────────┐      ┌──────────┐     ┌───────────────┐
     │inventory│      │ finance  │     │commercialstock│ (CLOSED :: api)
     └────┬────┘      └────┬─────┘     └───────┬───────┘
          └────────┬───────┴───────────┬───────┘
                   ▼                   ▼
              ┌────────┐          ┌─────────┐
              │  sale  │◄─────────│ tontine │  (Packs Tontine directement dans tontine v2)
              └────┬───┘          └────┬────┘
                   └─────────┬─────────┘
                             ▼
                     ┌───────────────┐
                     │    payroll    │  (NOUVEAU #21, CLOSED, @NamedInterface("api"))
                     │  (Lots 4.2-3) │  allowedDependencies: entities, securities, shared,
                     └───────┬───────┘  organization, finance, sale, tontine, carnet,
                             ▼          commercialstock :: api, notification :: api
                   ┌───────────────────┐
                   │   bi / reporting  │  (CLOSED — ajout de "payroll :: api")
                   └───────────────────┘
```

1. **Module `client` (`allowedDependencies = {entities, securities, shared}`) :**
   - Porte `ClientValidationPolicy`, `ClientReferenceConfig`, `ClientStatusHistory`, `ClientFieldChangeHistory`, `ClientActiveStatusGuard` (injecté directement dans `sale`, `tontine`, `customer`, `carnet`).
   - Pour vérifier si un client dormant a une opération en cours lors de l'archivage (`RG-33`, `RG-35`) sans cycle Modulith, `client` déclare le port SPI `ClientOngoingOperationPort` (`boolean hasOngoingOperations(Long clientId)` + `List<String> describeOngoingOperations(Long clientId)`), implémenté en parallèle par `sale` (crédits non soldés + commandes ouvertes), `tontine` (membres non livrés / non soldés) et `client` (comptes / adhésions à solde > 0).
   - Pour les notifications (doublon probable, archivage), `client` publie des événements Spring écoutés dans `reporting`/`notification` (car `notification` dépend déjà de `client`).
2. **Module `tontine` (`allowedDependencies` inclut déjà `finance`, `sale`, `inventory`, `commercialstock :: api`, `notification :: api`) :**
   - Porte les **Packs tontine** nativement (`tontine_pack`, `tontine_pack_item`, etc.).
   - Réutilise `SaleLinePricing.lineAmount` (déjà lu par `CreditArticles.getTotalPrice()` et `CommercialStockTontineGateway.consumeForDelivery`) pour la répartition prorata du prix du pack et le calcul exact des marges FIFO.
   - Peut appeler directement un service exposé par `finance` pour la sortie espèces du surplus si `CH-06 = B`.
3. **Module `organization` + Nouveau module `payroll` (#21, `CLOSED`, `@NamedInterface("api")`) :**
   - **Dossiers du personnel & Contrats (Lot 4.1)** vivent dans `organization` (extension de `Promoter` → annuaire unifié de tout le personnel + `StaffContract` + `StaffDocument` + `StaffChangeHistory`), sans aucune dépendance vers `finance`/`sale`/`tontine` : cela permet de lancer le Lot 4.1 en parallèle dès que souhaité.
   - **Barèmes, Cumul journalier, Avances/Prêts/Retenues, Paie & Bulletins (Lots 4.2 & 4.3)** vivent dans le nouveau module `com.optimize.elykia.payroll` (`CLOSED`), assis en aval de `organization`, `finance`, `sale`, `tontine`, `carnet`, `commercialstock :: api`, `notification :: api` — **zéro cycle Modulith**.
   - **Règle `RG-05` (`securities`) :** `securities` ne dépend que d'`entities`. La suspension ou la sortie d'un agent dans `organization` appelle `UserService.setActive(userId, false)` enrichi de la révocation immédiate des `RefreshToken` et `OAuth2Authorization` (avec gestion des comptes commerciaux partagés `CommercialAccountAssignment`).

---

## 4. Feuille de route synthétique (Étapes 0 à 6)

| Étape | Chantier & Modules | Lots | Prérequis durs | Cible calendaire / Parallélisation |
|---|---|---|---|---|
| **0** | **Cadrage, arbitrages & maquettes** | `0.1` Arbitrages `CH/Q`, `0.2` Maquettes HTML (`clients`, `tontine-packs`, `personnel`), `0.3` Répétition bascule | Validation métier des cahiers | **Immédiat** (bloque l'exécution de l'Étape 1) |
| **1** | **Clients — Lot Validation 2027** (`client`, `sale`, `tontine`, `customer`, `mobile`, `frontend`) | `1.1` Backend socle & 12 gardes `RG-31`, `1.2` Mobile SQLite `v47` & liste 2027, `1.3` Web Clients standalone `--ely-*` & paramétrage | Étape `0.1` (Clients `CH-01..07`, `Q-01..07`) | **Priorité 1** (avant la date de bascule `Q-01`) |
| **2** | **Clients (suite) & Services en ligne** (`client`, `customer`, `frontend`, `customer-space`) | `2.1` Archivage, compteurs & fin migration Web `clients`, `2.2` Espace client `DORMANT`/`ARCHIVED`, `2.3` Doublons probables (optionnel `CH-02`) | Lot `1.1` | Juste après la bascule 2027 (janvier 2027) |
| **3** | **Tontine — Packs prédéfinis + Mobile Lot 9** (`tontine`, `finance`, `frontend`, `mobile`, `customer-space`) | `3.1` Catalogue & choix adhésion, `3.2` Suivi, besoins, commande/remise « pack + argent » & marges FIFO, `3.3` Web v2 Packs, `3.4` Mobile SQLite `v48` (Lot 9 + Packs) & Espace client | Étape `0.1` (Packs `CH-01..17`), Lot `1.1` | **Avant ouverture des adhésions de la 5ᵉ édition** |
| **4** | **Personnel & Paie** (`organization`, `payroll` #21, `sale`, `finance`, `securities`, `frontend`, `mobile`) | `4.1` Dossiers, contrats, alertes & `RG-05` + Web `equipe`, `4.2` Module `payroll`, barèmes, cumul journalier Web + Mobile `v49`, `4.3` Dettes `SALARY_DEDUCTION`, avances/prêts/retenues, paie, bulletins PDF & solde de tout compte | Lot `4.1` **démarrable en parallèle** dès Étape 1/2 ; `4.2`–`4.3` après Étape `0.1` (Personnel `CH-01..22`) | Q1 2027 (`4.1` en parallèle, `4.2`–`4.3` ensuite) |
| **5** | **Pilotage & Rapports** (`reporting`, `bi`, `frontend`) | `5.1` Backend rapports consolidés (Clients 2027, Packs, Masse salariale & Rentabilité), `5.2` Migration Web `pilotage` (`report` + `bi` → `0 hex`) | Étapes 2, 3 et 4 | Après stabilisation des données métier |
| **6** | **Administration, résiduels & nettoyage** (`admin`, tous modules) | `6.1` Migration Web `admin` & écrans résiduels, `6.2` Suppression code `@Deprecated(forRemoval = true)` (Stock Lot 7, Sale, Finance Lot 9, Tontine Lot 8), `6.3` Raccordement `year_end_closure.plan.md` | Mise en prod + période d'observation | Fin de cycle migration 2027 |

---

## 5. Plan d'implémentation détaillé étape par étape

---

### Étape 0 — Cadrage, arbitrages métier & maquettes

#### Lot 0.1 — Atelier de validation des arbitrages prioritaires
- **Objectif :** Lever les choix bloquants (`CH-xx` / `Q-xx`, cf. [Section 8](#8-matrice-des-arbitrages-métier-ch-xx--q-xx)) avant l'ouverture de chaque branche d'implémentation, en commençant par **Clients 2027** (`Q-01`, `Q-02`, `Q-03`, `Q-04`, `Q-05`, `Q-07`, `CH-01`, `CH-03`, `CH-04`, `CH-05`, `CH-06`, `CH-07`, `CH-08`).
- **Livrable :** Tableau de décisions validées consigné dans `memory-bank/decisions.md` et reporté en en-tête des plans de maquettes.

#### Lot 0.2 — Maquettes HTML des nouveaux écrans web (règle projet)
- **Objectif :** Comme pour Stock (`docs/maquettes/stock/`), Ventes (`docs/maquettes/vente/`), Finance (`docs/maquettes/finance/`) et Tontine (`docs/maquettes/tontine/`), produire et faire valider les maquettes HTML `--ely-*` avant de coder les écrans web :
  1. `docs/maquettes/clients/` (liste filtrée par état, fiche client & bandeau renouvellement, archivage agence, paramétrage listes de référence, file doublons).
  2. `docs/maquettes/tontine-packs/` (catalogue packs & simulateur marge, suivi collecte/retards, prévision besoins, tableau de bord packs).
  3. `docs/maquettes/personnel/` (dossier personnel, contrats & échéancier, barèmes & simulateur, cumuls du jour, avances/prêts/retenues, paie & bulletin, solde de tout compte).
- **Livrable :** Maquettes validées dans `docs/maquettes/`.

#### Lot 0.3 — Préparation de la bascule 2027 (données réelles anonymisées)
- **Objectif :** Avant la date `Q-01`, mesurer sur un dump proche production le nombre de clients par agence, le nombre de fiches avec numéros génériques tolérés (`V000`), le nombre de fiches `PROMOTER` (`Q-07`), et répéter à blanc le script de bascule `ACTIVE → DORMANT`.
- **Livrable :** Rapport de répétition à blanc (temps d'exécution, compteurs avant/après, vérification que 100 % des crédits/tontines en cours restent encaissables).

---

### Étape 1 — Clients : Lot Validation 2027 (Priorité 1)

> **Cible :** Livrer le socle complet de validation, d'états, de renouvellement terrain hors ligne + web et de contrôle serveur avant la date de passage `Q-01`.

#### Lot 1.1 — Backend : Critères communs, états `DORMANT`/`ARCHIVED`, historique, `capturedAt`, 12 gardes `RG-31` & Bascule 2027

- **Migrations Flyway (`V110`–`V111`) :**
  - `V110__client_validation_reference_config.sql` :
    - Table `client_validation_config` (singleton ou par défaut global) : `min_age` (int, défaut `18`), `contact_person_required` (boolean, selon `Q-05`), `id_card_photo_required` (boolean, selon `CH-01`), `allowed_phone_prefixes` (`jsonb`/table dédiée `client_phone_prefix`), `forbidden_generic_phones` (table `client_forbidden_phone` pré-remplie avec les 4 numéros de `V000` : `96666666`, `92190477`, `92942691`, `92654127`), `forbidden_generic_card_ids` (pré-remplie avec `215723491254`, `213545654333333341`), `client_id_card_type` (`code`, `label`, `regex_pattern`, `min_length`, `max_length`, `active`).
    - Table `client_rollover_run` (`id`, `target_year`, `cutoff_date`, `exclude_promoters`, `executed_at`, `executed_by`, `affected_count`, `status`) pour l'idempotence de la bascule (`RG-16`, `RG-17`).
  - `V111__client_lifecycle_states_and_history.sql` :
    - Mise à jour contrainte `CHECK` sur `client.activation_status` (`V002`) → `IN ('PENDING', 'ACTIVE', 'REJECTED', 'DORMANT', 'ARCHIVED')`.
    - Colonnes sur `client` : `captured_at TIMESTAMP`, `last_renewed_at TIMESTAMP`, `last_renewed_by VARCHAR(100)`, `phone_verified_with_client BOOLEAN NOT NULL DEFAULT FALSE`, `active_cycle_year INTEGER`.
    - Backfill idempotent `captured_at = COALESCE(created_date, sync_date::timestamp)` pour l'existant.
    - Tables d'audit : `client_status_history` (`id`, `client_id`, `previous_status`, `new_status`, `changed_at`, `changed_by`, `source` ∈ `{MOBILE, WEB, CUSTOMER_SPACE, AUTOMATIC}`, `reason`) et `client_field_change_history` (`id`, `client_id`, `renewal_batch_id`, `field_name`, `old_value`, `new_value`, `captured_at`, `changed_at`, `changed_by`, `source`).
    - Nouvelles permissions (`V111` + `application.yml`) : `ROLE_CLIENT_ARCHIVE_DORMANT`, `ROLE_CLIENT_VALIDATION_SETTINGS`, `ROLE_CLIENT_DUPLICATE_RESOLVE` (défaut `GESTIONNAIRE` & `ADMIN`).
- **Services & règles métier (`com.optimize.elykia.client`) :**
  - `ClientActivationStatus` : ajout `DORMANT`, `ARCHIVED`. **Correction critique** de `Client.isActivationActive()` : retourner `ClientActivationStatus.ACTIVE.equals(this.activationStatus)` (ne plus traiter `null` comme `ACTIVE` !).
  - `ClientValidationPolicy` : source unique de vérité serveur (`RG-01`, `RG-03`, `RG-04`) vérifiant nom/prénom (≥ 2 lettres, sans chiffres), âge minimum (via `Clock`), téléphone (8 chiffres ancrés, préfixe autorisé, absent de `forbidden_generic_phones`, case `phoneVerifiedWithClient`), type/numéro pièce (format du type choisi, absent de `forbidden_generic_card_ids`), photo client / photo pièce (`CH-01`), quartier dans `Locality` (via SPI ou validation dédiée), adresse, GPS, profession, personne à contacter (`Q-05`, tél. différent du client), commerciaux crédit + tontine de l'agence.
  - Exposition `GET /api/v1/clients/validation-rules` (consommé et mis en cache par Web, Mobile et Espace client pour zéro dérive) + `PUT /api/v1/clients/validation-rules` (`ROLE_CLIENT_VALIDATION_SETTINGS`).
  - `ClientRenewalService` : endpoint `POST /api/v1/clients/{id}/renew` (et support transparent sur `PUT /api/v1/clients/{id}` / `PATCH /api/v1/clients/info-update` quand le client est `DORMANT`/`ARCHIVED` avec `renew=true`) :
    - Applique `ClientValidationPolicy` + `pg_advisory_xact_lock` unicité téléphone/pièce.
    - Autorise la correction du nom même avec un crédit en cours (`RG-23`) en historisant l'ancienne/nouvelle valeur (`client_field_change_history`, `RG-07`).
    - Passe `activationStatus` → `ACTIVE`, renseigne `lastRenewedAt`/`lastRenewedBy`/`activeCycleYear`, écrit `client_status_history` (`RG-06`).
  - `ClientRolloverService` : exécution idempotente de la bascule (`POST /api/v1/clients/rollover`, `ROLE_CLIENT_ARCHIVE_DORMANT`) : passe tous les `ACTIVE` (antérieurs à la date de coupure selon `CH-03` et hors `PROMOTER` si `Q-07=Non`) en `DORMANT` ; conserve `PENDING` (espace client, `RG-12`) ; sans effet sur ceux déjà créés/renouvelés depuis (`RG-16`).
  - `ClientDto` : ajout `capturedAt` (`RG-14`), `activationStatus`, `lastRenewedAt`, `phoneVerifiedWithClient`, `activeCycleYear`. `ClientService.addClient` utilise `capturedAt` (borné contre les dates futures absurdes via `Clock`) pour classer le client dans le cycle en cours (`RG-13`, `RG-14`).
  - **Recherche agence par numéro exact (`CH-06 A`) :** `GET /api/v1/clients/agency-lookup?phone=...&cardId=...` — retourne la fiche (si archivée ou sans commercial actif dans l'agence) ou uniquement le nom du commercial titulaire (sans fuiter le portefeuille d'un autre commercial).
  - **Port SPI `ClientOngoingOperationPort` (`client.api`) :** implémenté par `sale`, `tontine`, `client` (préparé dès le Lot 1.1 pour garantir les invariants de non-blocage et prêt pour l'archivage du Lot 2.1).
  - **Garde serveur `ClientActiveStatusGuard` (`RG-31`) :** injecté et testé sur **les 10 points d'entrée bloquants** recensés en § 2.3 (`CreditSaleService.createCredit`, `CreditSaleService.distribute`, `RattrapageCreditService.createRattrapage`, `OrderService.createOrder`, `TontineService.registerMember`, `TontineMembershipRequestService.submit`, `AccountService.*` dont `changeStatus`, `AdhesionService.applySubscribe`/`applyTopUp`, `CustomerAdhesionRequestService.validate`, `CustomerOnboardingService.assertPortalFeatureAllowed`), avec exception explicite documentée et testée pour `PosCashSaleService.sell` (client de passage) et `ClientService.updatePhoneAndGeo` (correction RM ne renouvelle pas, `RG-25`).
  - **Support `CH-05 A` (opération hors ligne saisie juste après renouvellement local refusé) :** si la synchro reçoit une opération accompagnée d'un marqueur `localRenewalAttemptId` dont le renouvellement vient d'être refusé, comportement configurable selon `CH-05` validé (si Option A : enregistrement de l'opération + création d'une alerte/anomalie gestionnaire tandis que le client reste `DORMANT` jusqu'à correction ; si Option B : refus propre HTTP 409 tracé dans `sync_logs` / `sale_sync_failure` / `tontine_sync_rejection`).
- **Tests obligatoires :** tests d'intégration Spring Boot par point d'entrée (`RG-31` × 12 endpoints), `ModularityTests`, `SystemClockUsageTest`, test Flyway upgrade Postgres 15 (`V000 → V111`), test d'idempotence de la bascule.

#### Lot 1.2 — Mobile (`mobile/`, SQLite `v47`) : Liste 2027, Clients existants, Renouvellement hors ligne & Synchro ordonnée

- **Migration SQLite `v47` (`migration.service.ts`, `database.service.ts`) :**
  - Ajout sur `clients` : `activationStatus TEXT DEFAULT 'ACTIVE'`, `capturedAt TEXT`, `lastRenewedAt TEXT`, `phoneVerifiedWithClient INTEGER DEFAULT 0`, `pendingRenewal INTEGER DEFAULT 0`, `activeCycleYear INTEGER`.
  - Nouvelle table locale `client_validation_rules_cache` (JSON des règles `GET /api/v1/clients/validation-rules`, synchronisée au login / pull, avec fallback embarqué conforme).
- **Correction des validations & harmonisation (`RG-01`, `RG-02`) :**
  - Créer un validateur partagé `ClientValidationUtil` utilisé par `NewClientPage`, `EditClientPage` et `RmClientEditSheetComponent` : corrige les regex téléphone non ancrées (`^...$`), aligne les préfixes sur `client_validation_rules_cache`, applique `minAge` dynamique, interdit les numéros génériques (`RG-04`), vérifie format pièce, photo pièce (`CH-01`), personne à contacter (`Q-05`) et case « Numéro vérifié avec le client ».
  - Bouton Enregistrer désactivé tant qu'un critère manque avec liste en direct des champs manquants (`RG-02`).
  - Renseigner `capturedAt` (date/heure locale civile de saisie) à la création et au renouvellement (`RG-14`).
- **Écran `Mes clientes` (`tabs/clients/clients.page.ts`) :**
  - Sélecteur à 2 positions au-dessus de la recherche : **`Clients 2027 (N)`** (actif par défaut à chaque ouverture, `RG-18`) et **`Clients existants (M)`** (clients `DORMANT`, mention « À renouveler »).
  - État vide dédié au jour 1 (« Aucun client 2027 pour l'instant » + boutons `Nouveau client` et `Clients existants`).
  - Filtres conservés (`Tous`, `Crédit en cours`, `Nouveau`, `Par quartier`) + recherche par nom, téléphone ou numéro de pièce, strictement filtrée par `commercialUsername`.
  - Action `Rechercher dans l'agence` (`CH-06 A`, si réseau) depuis `Clients existants` → appelle `GET /api/v1/clients/agency-lookup`, ajoute la fiche en SQLite locale si récupérable ou affiche le commercial titulaire.
- **Fiche client & Renouvellement (`RG-19`–`RG-24`) :**
  - Bandeau « Client existant — à renouveler » + bouton principal unique `Mettre à jour pour continuer` ; boutons de nouvelles opérations désactivés tant que `activationStatus !== 'ACTIVE'` et `pendingRenewal !== 1`.
  - Formulaire pré-rempli autorisant la correction du nom même avec crédit en cours (`RG-23`).
  - Enregistrement local passe immédiatement le client dans `Clients 2027` avec badge `Local` (`pendingRenewal = 1`, `RG-21`).
  - Sélecteurs clients dans `distribution`, `order`, `tontine/member-registration` : filtrent uniquement les `ACTIVE` (ou `pendingRenewal = 1` selon `CH-05 A`) + lien raccourci `Client existant ?` vers la vue `Clients existants` (`RG-24`).
  - Encaissements sur crédit/tontine en cours (`CH-04 B`) : restent 100 % ouverts avec bandeau non bloquant « Profitez-en pour renouveler ce client ».
  - `RmClientEditSheetComponent` (`rm-tabs`) : aligne la validation téléphone, mais **n'envoie jamais** de renouvellement (`RG-25`).
- **Pipeline de synchronisation (`SyncMasterService` & `ClientSyncService`) :**
  - Garantit l'ordre strict : `ClientSyncService.syncAll()` envoie d'abord les créations & renouvellements (`POST /api/v1/clients/{id}/renew` ou `PUT`) **avant** `AccountSyncService`, `OrderSyncService`, `DistributionSyncService`, `TontineMemberSyncService` (`CH-05`).
  - Si le serveur refuse un renouvellement (`RG-22`) : remet `activationStatus = 'DORMANT'` & `pendingRenewal = 0` en SQLite, journalise le motif exact dans `sync_logs` (`/sync-errors`) sans bloquer le reste du lot.
  - Au pull serveur : supprime de SQLite les clients passés `ARCHIVED` (`RG-26`).
- **Tests & Versioning :** tests Vitest (`npm run test:ci`) couvrant `ClientValidationUtil`, migration `v47`, renouvellement hors ligne, rollback local sur refus serveur, ordre de synchro ; incrément 3 fichiers version mobile (`mobile-version-bump`).

#### Lot 1.3 — Frontend Web : Migration socle module `clients` (standalone `--ely-*`) + Renouvellement Web + Paramétrage

- **Feature `features/client/` (migration NgModule → 100 % standalone Angular 21, `client.routes.ts`, `index.ts`, `--ely-*`, 0 hex / 0 font-family) :**
  - Liste `/client/list` : filtre par état **`Actifs`** (défaut, `RG-27`), **`Dormants`**, **`Archivés`**, compteurs en tête (`ely-kpi-card`), recherche paginée serveur, badge « Client 2027 » (`RG-08`).
  - Fiche `/client/details/:id` : bandeau `Client existant — à renouveler` + bouton `Mettre à jour pour continuer` (`RG-28`, `CH-07 A`), nouvel onglet **Historique des états & modifications** (`RG-06`, `RG-07`) à côté de « Commerciaux & Historique ».
  - Formulaire `/client/add` & `/client/renew/:id` : consomme `GET /api/v1/clients/validation-rules`, corrige `minAgeValidator(16)` → dynamique, applique préfixes/interdits/format pièce, case « Numéro vérifié », dépôt fichier ou capture webcam de la photo de pièce (`RG-29`), bouton Enregistrer actif seulement quand tous les critères sont verts (`RG-02`).
- **Écran de paramétrage des listes de référence (`RG-03`) :**
  - Route `/client/validation-settings` (enregistrée dans `app-modules.registry.ts` sous module `clients`, permission `ROLE_CLIENT_VALIDATION_SETTINGS` / `ROLE_ADMIN`), 100 % standalone `--ely-*` : gestion âge minimum, types de pièces + regex, préfixes téléphone, liste des numéros génériques interdits, options `CH-01`/`Q-05`, déclenchement protégé de la bascule annuelle (`ROLE_CLIENT_ARCHIVE_DORMANT`).
- **Garde UI sur les modules déjà livrés (`RG-30`) :**
  - `features/sale/pages/sale-new.component.ts` (`SaleOperationsService.ClientOption`) : ajout du champ `activationStatus`, filtre strict `activeOnly=true`.
  - `features/tontine/pages/v2/tontine-enroll.component.ts` : remplacement du champ numérique brut `clientId` par un sélecteur de clients actifs (`activeOnly=true`) avec lien rapide vers le renouvellement.
- **Cliquet CI :** mise à jour de `.github/design-tokens-baseline.json` (`client` : `140 hex / 20 font` → **`0 / 0`**). Tests Vitest verts.

---

### Étape 2 — Clients (archivage, compteurs, doublons) & Services en ligne

#### Lot 2.1 — Archivage des dormants par agence, Compteurs `RG-39` & fin de migration Web `clients`

- **Backend (`client`) :**
  - `ClientArchiveService` (`ROLE_CLIENT_ARCHIVE_DORMANT`) :
    - `GET /api/v1/clients/archive-preview?agencyId=...` : calcule `dormantCount`, `archivableCount`, `protectedByOngoingOpsCount` (via `ClientOngoingOperationPort`), export Excel/CSV de la liste (`RG-34`, `RG-35`).
    - `POST /api/v1/clients/archive` (`agencyId`, `confirm=true`) : passe les seuls dormants sans opération en cours à `ARCHIVED`, journalise `client_status_history` (`RG-35`, `RG-37`, `CH-08 A`).
  - `ClientDashboardStatsService` (`GET /api/v1/clients/dashboard`, `AttentionPointProvider`, `FeatureBadgeProvider`) :
    - Corrige `Clients actifs` pour compter **strictement** `activationStatus = ACTIVE` (`RG-39`), ventilé créés 2027 vs renouvelés.
    - Expose `Clients dormants` (dont avec opération en cours), `Clients archivés`, `Renouvellements de la semaine par commercial`, `Renouvellements refusés en attente de correction`.
- **Frontend Web (achèvement migration module `clients` → `0 hex / 0 font`) :**
  - Écran standalone `/client/archive` (`PU-06`, prévisualisation par agence, téléchargement liste, confirmation via `AlertService`).
  - Migration standalone `--ely-*` de :
    - `features/account/` (`39/17` → `0/0`)
    - `features/client-registrations/` (`49/3` → `0/0`, harmonisation validation `RG-01` à l'activation)
    - `features/customer-payments/` (`22/12` → `0/0`)
    - `features/mobile-money-config/` (`10/5` → `0/0`)
  - Mise à jour `app-modules.registry.ts` + `.github/design-tokens-baseline.json` (**module `clients` à 100 % V2, 0 hex**).

#### Lot 2.2 — Espace Client (`customer-space`) : Statuts `DORMANT`/`ARCHIVED` & Critères communs

- **Backend (`customer`) :**
  - Exposer `activationStatus` (`ACTIVE` / `PENDING` / `DORMANT` / `ARCHIVED` / `REJECTED`) dans `CustomerLoginResponse`, `CustomerDashboard`, `CustomerOnboardingStatus`.
  - Mettre à jour `CustomerOnboardingService.assertPortalFeatureAllowed(client)` pour autoriser la **consultation** en `DORMANT`/`ARCHIVED` mais bloquer toute nouvelle commande (`POST /api/customer/orders`), adhésion tontine (`POST /api/customer/tontine/join`) ou déclaration d'adhésion (`POST /api/customer/adhesions/declarations`) avec un code d'erreur stable `CLIENT_RENEWAL_REQUIRED`.
- **Frontend `customer-space/` (mobile + variantes `desktop/`) :**
  - `DashboardPage` : bandeau dédié si `DORMANT` (« Votre dossier doit être mis à jour pour 2027 — rapprochez-vous de votre commercial ou de votre agence ») ; consultation achats/tontines préservée.
  - `CartPage` & `TontineJoinPage` : désactivation des actions de soumission si `activationStatus !== 'ACTIVE'` + explication claire.
  - `AuthPage` (`registerForm`) & `/onboarding` : consomme `GET /api/public/clients/validation-rules` (ou miroir public non sensible) pour partager exactement les mêmes préfixes, âge minimum et formats que le web et le mobile (`RG-01`).
- **Tests obligatoires (`customer-space-testing`) :** tests Karma/Jasmine + E2E Playwright (client `DORMANT` consulte son tableau de bord et se voit bloquer une nouvelle commande).

#### Lot 2.3 — Doublons probables (optionnel selon `CH-02` / `Q-08`)

- **Migration Flyway `V112__client_probable_duplicates.sql` :**
  - Extension `pg_trgm` (si absente) ou normalisation phonétique/trigraphe, table `client_probable_duplicate` (`id`, `client_id`, `candidate_client_id`, `agency_id`, `match_reason` ∈ `{NAME_AND_DOB, NAME_AND_QUARTER}`, `score`, `status` ∈ `{OPEN, LINKED, DISMISSED}`, `decided_by`, `decided_at`, `note`), colonne `client.linked_primary_client_id`.
- **Backend & Frontend :**
  - Détection **non bloquante** (`CH-02 A`, `RG-05`) lors de la création ou du renouvellement ; notification gestionnaire.
  - Écran standalone `/client/duplicates` (`ROLE_CLIENT_DUPLICATE_RESOLVE`) : comparer deux fiches côte à côte, soit « Rattacher à la fiche principale » (archive le doublon avec `linked_primary_client_id`, **sans déplacer aucune opération**), soit « Deux personnes différentes ».

---

### Étape 3 — Tontine : Packs prédéfinis & Alignement Mobile (Lot 9)

> **Rappel critique :** Tontine v2 (`V102`–`V108`, 15 écrans standalone `features/tontine/pages/v2/`) est **déjà fusionné**. Cette étape construit les Packs directement sur Tontine v2 et profite de la livraison mobile pour solder le **Lot 9 mobile** différé de `tontine_redesign.plan.md`.
> **Échéance métier :** Lot 3.1 + Lot 3.3 (catalogue) + Lot 3.4 (adhésion pack mobile) prêts **avant l'ouverture des adhésions de la 5ᵉ édition**.

#### Lot 3.1 — Backend : Catalogue de packs & Choix à l'adhésion (`V113`)

- **Migration Flyway `V113__tontine_packs_catalog_and_enrollment.sql` :**
  - `tontine_pack` : `id`, `tontine_session_id`, `code`, `name`, `description`, `image_object_key`, `scope_all_agencies` (bool), `retail_value numeric(19,2)`, `pack_price numeric(19,2)`, `discount_amount numeric(19,2)`, `discount_percent numeric(7,4)`, `associated_daily_stake numeric(19,2)`, `estimated_cost numeric(19,2)`, `estimated_margin numeric(19,2)`, `quota`, `enrolled_count`, `status` ∈ `{DRAFT, PUBLISHED, CLOSED_TO_ENROLLMENT, ARCHIVED}`, `published_at`, `published_by`, `close_reason`, `version`.
  - `tontine_pack_agency` (`pack_id`, `agency_id`) pour le multi-agences (`RG-11`, `Q-07`).
  - `tontine_pack_item` : `id`, `pack_id`, `article_id`, `sale_pack_mode`, `pack_label`, `units_per_pack`, `quantity`, `tontine_unit_price numeric(19,2)`, `retail_line_amount numeric(19,2)`, `allocated_line_amount numeric(19,2)` (figé à la publication, `RG-36`–`RG-38`), `estimated_unit_cost numeric(19,2)` — contrainte unique `(pack_id, article_id)` (`RG-01`).
  - `tontine_pack_history` (`id`, `pack_id`, `action`, `old_json`, `new_json`, `actor`, `occurred_at`, `reason`, `RG-06`).
  - Extension `tontine_member` : `tontine_pack_id` (nullable si `CH-01 = B`), `formula_type` ∈ `{FREE, PACK}`, `pack_chosen_at`.
  - `tontine_member_pack_history` (`id`, `tontine_member_id`, `old_pack_id`, `new_pack_id`, `reason`, `status` ∈ `{APPLIED, PENDING_APPROVAL, REJECTED}`, `requested_by`, `approved_by`, `occurred_at`, `RG-15`, `CH-08`).
  - Extension `tontine_membership_request` (`V108` espace client) : `tontine_pack_id`.
  - Nouvelles permissions : `ROLE_TONTINE_PACK_MANAGE` (créer/publier/fermer/dupliquer, voir marges prévisionnelles — défaut `GESTIONNAIRE`/`ADMIN`), `ROLE_TONTINE_PACK_CHANGE_APPROVE` (changement hors délai / substitution — défaut `GESTIONNAIRE`/`ADMIN`).
  - Nouveaux paramètres `application.yml` : `TONTINE_PACK_MIN_DAILY_STAKE` (`200`), `TONTINE_PACK_MIN_MARGIN_PERCENT` (`Q-03`), `TONTINE_PACK_MARGIN_BLOCKING` (`CH-15`), `TONTINE_PACK_SELECTION_DEADLINE_DAYS` (`CH-02`/`Q-04`), `TONTINE_PACK_SURPLUS_MODE` (`ACCOUNT` | `CASH`, `CH-06`), `TONTINE_PACK_INSUFFICIENT_MODE` (`TOPUP_OR_LOWER_PACK` | `FREE_ORDER`, `CH-07`).
- **Services & règles (`com.optimize.elykia.tontine`) :**
  - `TontinePackCatalogService` : composition (≥ 2 articles distincts `RG-01`), valorisation depuis `TontinePriceGridService` (`RG-02`), contrôle `0 < packPrice <= retailValue` entier FCFA (`RG-03`), calcul coût prévu FIFO/dernier prix achat (`RG-04`) et alerte/blocage marge (`CH-15`), calcul **répartition prorata au franc entier** avec report de l'écart d'arrondi sur la ligne de plus forte valeur (`RG-37`, test mathématique exact `sum(allocated) == packPrice`), publication figée (`RG-06`, `CH-09`), duplication d'édition vers `DRAFT` (`RG-07`), fermeture auto à 100 % du quota (`RG-05`) + notification 90 % / 100 %, interdiction suppression si membre inscrit (`RG-08`).
  - `TontinePackEnrollmentService` (branché dans `TontineService.registerMember` et `TontineMembershipRequestService`) : vérifie client `ACTIVE` (Lot 1.1), pack `PUBLISHED` + agence compatible + quota sous verrou pessimiste (`@Lock(PESSIMISTIC_WRITE)` sur `tontine_pack`), mise ≥ 200 FCFA/j ou équivalent hebdo (`RG-10`), vérification couverture solde net prévisionnel ≥ prix du pack (`RG-12`), changement de pack dans délai ou demande au gestionnaire hors délai (`RG-15`, `CH-08`), mise à jour du reçu d'adhésion PDF `ELY-XXXX-XXXX` (`RG-13`).
  - API `/api/v2/tontine/packs/**` (paginée `PageResponse` + `SortWhitelist`, masquage strict coût/marge hors `ROLE_TONTINE_PACK_MANAGE`).

#### Lot 3.2 — Backend : Suivi collecte, Prévision besoins, Commande & Remise « pack + argent », Marges FIFO & Rapports (`V114`)

- **Migration Flyway `V114__tontine_pack_tracking_and_delivery.sql` :**
  - Extension `tontine_delivery` : `tontine_pack_id`, `pack_retail_value numeric(19,2)`, `pack_discount_amount numeric(19,2)`, `surplus_amount numeric(19,2)`, `surplus_payout_mode VARCHAR(20)`, `surplus_treasury_movement_id BIGINT`, `topup_amount numeric(19,2)`, `downgraded_from_pack_id BIGINT`.
  - Extension `tontine_delivery_item` : `tontine_pack_item_id`, `substituted_from_article_id`, `allocated_line_amount numeric(19,2)`.
  - Table `tontine_pack_substitution_request` (`id`, `delivery_id`, `original_article_id`, `replacement_article_id`, `quantity`, `reason`, `status` ∈ `{PENDING, APPROVED, REJECTED}`, `requested_by`, `decided_by`, `decided_at`, `RG-28`, `CH-11`).
  - Table `tontine_pack_need_snapshot` (calcul quotidien par `(snapshot_date, session_id, agency_id, article_id)` : `max_qty`, `probable_qty`, `warehouse_available`, `commercial_tontine_stock`, `pending_po_qty`, `to_buy_qty`, `RG-31`).
- **Moteurs métier :**
  - `TontinePackProgressService` : progression (`availableContribution / packPrice`), projection de fin d'édition, statut `{ON_TRACK, BEHIND, PACK_REACHED}` (`RG-16`–`RG-19`, `CH-05`), alerte passage `BEHIND` & synthèse hebdo chef de recouvrement / gestionnaire (Module 8).
  - `TontinePackNeedsService` + job planifié (`Clock` injectée, ShedLock) : prévision quotidienne par agence/commercial/article (`RG-31`) et alerte stock insuffisant en fin d'édition.
  - `TontinePackOrderService` :
    - Création automatique par lot des commandes de packs à la clôture de la collecte (`CH-13 A`, raccordée à `TontineSessionClosureService` dans la même logique de préparation).
    - Traitement des 3 cas (`collecte normale`, `collecte insuffisante` : complément encaissé comme collecte `RG-26` ou bascule vers pack inférieur / composition libre `CH-07`, `renoncement` via `TontineMemberSettlementService` déjà en place).
    - Workflow substitution magasinier → gestionnaire (`PU-12`, `RG-42` : l'article remplaçant hérite du `allocatedLineAmount` et utilise son propre coût réel FIFO).
  - `TontineDeliveryService.deliverDelivery` (remise atomique `RG-29`) :
    - Alimente `TontineDeliveryItem.saleLine.lineAmount = allocatedLineAmount` (et `unitPrice` cohérent) → `TontineCreditCreationService` + `CommercialStockTontineGateway` consomment les couches FIFO réelles et calculent automatiquement `lineMargin = allocatedLineAmount - linePurchaseCost` (**parité au franc près `sum(lineAmount) == packPrice`, zéro double comptage `RG-44`/`RG-45`**).
    - Surplus (`surplus = availableContribution - packPrice`) :
      - Si `CH-06 = A` : `clientAccountService.deposit(...)` existant (tracé comme reliquat de remise).
      - Si `CH-06 = B` : appel `finance` `TreasuryLedgerService.post(...)` avec nouvelle nature `TreasuryMovementNature.TONTINE_SURPLUS_REFUND` (ajoutée à `REQUIRES_FUNDS`, contrôle `financeDays.ensureWritable`).
    - Reçu PDF de remise `ELY-XXXX-XXXX` (`RG-30` : pack, articles, valeur au détail, prix pack, économie, solde net, surplus/complément) + Fiche pack PDF (support de vente terrain).
  - `TontinePackReportService` : tableau de bord packs, besoins par article (Excel/PDF), remises de packs, membres en retard, comparaison Packs vs formule libre (`RG-44`–`RG-46`).

#### Lot 3.3 — Frontend Web : Écrans Packs Tontine (`features/tontine/pages/v2/`)

- Ajout dans `features/tontine/pages/v2/` (100 % standalone Angular 21, `--ely-*`, 0 hex) + `tontine.routes.ts` + `app-modules.registry.ts` :
  - `/tontine/packs` : Catalogue des packs (création/édition, ajout articles avec grille tontine, calcul temps réel valeur détail / remise / mise associée / marge prévue avec garde `ROLE_TONTINE_PACK_MANAGE`, publication, duplication vers nouvelle édition, fermeture avec motif, export PDF fiche pack).
  - `/tontine/packs/tracking` : Suivi de collecte & membres en retard (filtres édition/agence/commercial/pack, export Excel tournées).
  - `/tontine/packs/needs` : Prévision des besoins par article (besoin max, probable, couverture, à acheter, export Excel).
  - `/tontine/packs/dashboard` : Tableau de bord & bilan packs (marge prévue vs réalisée, remise accordée, surplus, comparaison Packs vs formule libre, exports PDF/Excel).
- Enrichissement des écrans v2 existants :
  - `TontineEnrollComponent` (`/tontine/enroll`) : sélecteur formule `Pack` / `Libre`, choix du pack avec aperçu mise / part société / solde net / surplus prévu.
  - `TontineMemberDetailComponent` (`/tontine/members/:id`) : carte Pack + jauge de progression + action `Changer de pack` (`PU-06`).
  - `TontineOrdersComponent` (`/tontine/orders`) : filtre `Packs`, vue 3 onglets (`Collecte normale`, `Collecte insuffisante`, `Sans commande`), validation par lot, demandes de substitution (`PU-12`).
  - `TontineHandoversComponent` (`/tontine/handovers`) : remise « pack + argent », gestion complément ou pack inférieur.

#### Lot 3.4 — Mobile (`mobile/`, SQLite `v48`) : Alignement Tontine Lot 9 + Packs hors ligne & Espace Client

- **Mobile (`mobile/`, SQLite `v48`) :**
  - **Alignement Tontine Lot 9 (différé de PR #327) :**
    - Mise à jour statuts `deliveryStatus` pour prendre en charge `ORDER_AWAITING`, `READY`, `SETTLED_NO_DELIVERY`.
    - Ajout `cotisationDate` & `receivedOn` sur `tontine_collections` (collectes deux dates, `V105`).
    - Consultation des rejets de synchro (`tontine_sync_rejection`) et soumission de demande d'annulation COM → ADM.
  - **Packs Tontine hors ligne (`RG-14`, `PU-04`, `PU-07`, `PU-10`, `PU-11`) :**
    - Nouvelles tables SQLite `v48` : `tontine_packs` & `tontine_pack_items` (catalogue publié filtré sur l'agence de l'utilisateur) ; ajout `tontinePackId`, `formulaType`, `packName`, `packPrice` sur `tontine_members` et `tontine_deliveries`.
    - `MemberRegistrationPage` : choix formule Pack + galerie des packs publiés (visuel, articles, prix, mise, projection surplus), consentement, reçu d'adhésion mentionnant le pack ; si pack fermé entre-temps à la synchro → message clair dans `sync_logs`.
    - Nouvel écran `Mes packs` (`tabs/tontine` / route `/tontine/packs`) : liste des membres du commercial classés « En retard » en premier avec manque prévu & dernière collecte (`PU-07`).
    - `DeliveryCreationPage` / `MemberDetailPage` : remise « pack + argent », gestion collecte insuffisante (complément ou pack inférieur), impression reçu Bluetooth/PDF conforme `RG-30`.
  - Tests Vitest mobile + incrément 3 fichiers version (`mobile-version-bump`).
- **Espace Client (`customer-space`) :**
  - Mise à jour `CustomerTontineDeliveryStatus` (ajout `ORDER_AWAITING`, `READY`, `SETTLED_NO_DELIVERY`).
  - `TontineJoinPage` & `TontinesPage` (mobile + `desktop/`) : affichage du catalogue de packs publiés (jamais coût/marge, `RG-48`), sélection pack dans la demande d'adhésion (`CH-14 A`), jauge de progression dans le détail membre (`RG-21`).
  - Tests Karma + E2E Playwright (`customer-space-testing`).

---

### Étape 4 — Personnel & Paie (Module `equipe` + Module Modulith `payroll`)

> **Point clé de planification :** Le **Lot 4.1** (Dossiers du personnel, Contrats, Alertes, `RG-05` & migration Web `equipe`) ne dépend ni de Finance, ni de Tontine, ni de Ventes : il peut démarrer **en parallèle** des Étapes 2–3 si la capacité équipe le permet.

#### Lot 4.1 — Dossiers du personnel, Contrats, Alertes d'échéance, `RG-05` & Migration Web `equipe` (`V115`–`V116`)

- **Migrations Flyway (`V115`–`V116`) :**
  - `V115__staff_directory_and_contracts.sql` :
    - Extension de `promoter` (ou nouvelle table `staff_member` avec reprise automatique 1:1 de `promoter` + conservation `promoter_id` pour zéro casse sur `commercial_account_assignment`, `RG-03`) : `employee_code` (matricule unique `AGENCE-ANNÉE-NUMÉRO`, `RG-01`), `first_name`, `last_name`, `gender`, `birth_date`, `phone`, `address`, `quarter`, `photo_object_key`, `id_card_type`, `id_card_number`, `id_card_expiry_date`, `id_card_object_key`, `job_role_code` (`COMMERCIAL`, `RECOVERY_MANAGER`, `STOREKEEPER`, `CASHIER`, `SECRETARY`, `MANAGER`, `OTHER`), `agency_id`, `manager_staff_id`, `hire_date`, `user_id` (compte d'accès lié), `preferred_payment_mode` (`CASH`/`FLOOZ`/`MIXX_BY_YAS`/`BANK`), `payment_account_ref`, `emergency_contact_name/relation/phone`, `guarantor_name/phone/address`, `status` ∈ `{ACTIVE, SUSPENDED, EXITED}`, `suspended_at`, `suspension_reason`, `exit_date`, `exit_reason`.
    - Tables `staff_document` (MinIO : contrat signé, CNI, attestations), `staff_change_history` (`RG-06`), `staff_job_role_ref`, `staff_contract_type_ref` (`CDD`, `CDI`, `STAGE`, `PRESTATION`).
    - Table `staff_contract` : `id`, `staff_member_id`, `contract_type_code`, `start_date`, `end_date` (nullable uniquement si `CDI`, `RG-09`), `probation_end_date`, `job_role_code`, `agency_id`, `fixed_monthly_salary numeric(19,2)`, `pay_structure` (`FIXED_PLUS_VARIABLE` | `VARIABLE_ONLY` | `FIXED_ONLY`, `CH-04`), `guaranteed_minimum numeric(19,2)`, `signed_document_key`, `status` ∈ `{DRAFT, ACTIVE, EXPIRING_SOON, EXPIRED_NO_DECISION, RENEWED, ENDED, TERMINATED}`, `parent_contract_id`, `termination_reason`, `version` — contrainte anti-chevauchement (`EXCLUDE USING gist` ou vérification sous verrou `RG-08`).
    - Table `staff_contract_amendment` (avenants datés `RG-11` : poste, agence, fixe, taux particuliers, motif, auteur).
  - `V116__staff_permissions_and_alerts.sql` :
    - Permissions fines `ROLE_STAFF_VIEW`, `ROLE_STAFF_MANAGE`, `ROLE_STAFF_CONTRACT_DECIDE`, `ROLE_STAFF_SUSPEND`, `ROLE_PAYROLL_SETTINGS`, `ROLE_PAYROLL_PREPARE`, `ROLE_PAYROLL_VALIDATE`, `ROLE_PAYROLL_PAY`, `ROLE_PAYROLL_AUDIT`, `ROLE_STAFF_SELF_VIEW` (assignées dans `application.yml`).
    - Table `staff_alert_log` (déduplication des alertes J-30, J-15, J-7, J0, fin période d'essai J-7, CNI expirée, expiré sans décision quotidien, `RG-12`, `RG-54`).
- **Durcissement `securities` (`RG-05`) :**
  - `UserDetailsImpl.isEnabled()` : refléter réellement `userAccount.active && user.state == ENABLED` (et renvoyer `DisabledException` claire au login).
  - `UserService.setActive(Long userId, boolean active)` : lors du passage à `false`, révoquer immédiatement tous les `RefreshToken` (`refreshTokenService.deleteByUserId`) ET les `OAuth2Authorization` embarquées (`OAuth2TokenRevocationHandler`) afin de couper toute session active sur Web, Mobile et OAuth2.
  - Gestion des comptes commerciaux partagés (`CommercialAccountAssignment`) : lors d'une suspension/sortie d'un commercial, clôturer son affectation `CommercialAccountAssignment` à la date d'effet et désactiver le compte `COM...` uniquement si aucun autre titulaire actif n'est affecté (ou le suspendre jusqu'à réaffectation).
- **Services & Jobs (`com.optimize.elykia.organization`) :**
  - `StaffDirectoryService` (reprise auto `promoter`, import Excel initial des contrats `Q-06`, suspension/réactivation `PU-02`, historique complet `RG-06`, interdiction de suppression si contrat/affectation/opération `RG-04`).
  - `StaffContractLifecycleService` (création, activation, avenant `RG-11`, renouvellement J+1 `RG-10`, fin/rupture anticipée `PU-06`/`PU-07` avec fermeture accès J+1 `RG-16`).
  - `StaffContractAlertScheduler` (`Clock` injectée, ShedLock) : bascule `ACTIVE → EXPIRING_SOON` / `EXPIRED_NO_DECISION`, envoi des notifications (`CH-02`, `CH-03`, `CH-20`), disparition des alertes dès qu'une décision est prise (`RG-54`), alerte CNI expirée (`RG-07`).
- **Frontend Web — Migration complète module `equipe` (`138 hex / 26 font` → `0 / 0`) :**
  - Nouvelle feature standalone `features/staff/` (ou migration standalone de `features/commercial/` + `features/gestion/` + `features/locality/` + `features/recruitment/` en `--ely-*`, 0 hex) :
    - `/equipe/personnel` (reprend & redirige `/commercial/staff`) : annuaire tout personnel, filtres agence/poste/statut, création + raccourcis « Créer compte d'accès » / « Affecter compte commercial » / « Nouveau contrat », onglets Identité / Contrats / Documents / Historique.
    - `/equipe/contracts` : contrats à échéance & expirés sans décision triés par urgence (`PU-05`), actions Renouveler / Avenant / Mettre fin / Rompre.
    - `/my-profile` (web) & `Plus > Mon dossier` (mobile) : consultation dossier & contrat + « Signaler une correction » (`PU-03`).
  - Mise à jour `app-modules.registry.ts` + `.github/design-tokens-baseline.json`.

#### Lot 4.2 — Nouveau module Modulith `payroll` (#21) : Barèmes de commissions & Cumul journalier (`V117`–`V118`, Mobile SQLite `v49`)

- **Nouveau module Spring Modulith `com.optimize.elykia.payroll` (`CLOSED`, `@NamedInterface("api")`) :**
  - `package-info.java` : `allowedDependencies = {"entities", "securities", "shared", "organization", "finance", "sale", "tontine", "carnet", "commercialstock :: api", "notification :: api"}`.
  - Vérifié immédiatement par `ModularityTests` (21 modules, 0 cycle).
- **Migrations Flyway (`V117`–`V118`) :**
  - `V117__payroll_commission_scales.sql` :
    - `payroll_role_scale` (`id`, `job_role_code`, `effective_from`, `default_fixed_salary numeric(19,2)`, `created_by`, `created_at`).
    - `payroll_scale_rule` (`id`, `scale_id`, `rubric_code` ∈ `{CREDIT_SALES, CREDIT_RECOVERY, TONTINE_COLLECTION, CASH_SALES, ADHESIONS, RM_LATE_RECOVERY}`, `rate_percent numeric(7,4)`, `basis_mode` (`CH-05`/`CH-06`/`CH-07`), `tier_min numeric(19,2)`, `tier_max numeric(19,2)` [prêt pour paliers `CH-09`], `active`).
    - `payroll_contract_rate_override` (taux particuliers liés à `staff_contract` / avenant `RG-18`, avec `effective_from`, `reason`).
    - `payroll_scale_history` (`RG-25`).
  - `V118__payroll_daily_earnings_and_disputes.sql` :
    - `payroll_daily_earning` (`id`, `staff_member_id`, `agency_id`, `business_date`, `status` ∈ `{PROVISIONAL, FROZEN}`, `total_earned numeric(19,2)`, `total_pending_deposit numeric(19,2)`, `computed_at`, `frozen_at`, unique `(staff_member_id, business_date)`).
    - `payroll_daily_earning_line` (`id`, `daily_earning_id`, `rubric_code`, `basis_amount numeric(19,2)`, `rate_percent numeric(7,4)`, `earned_amount numeric(19,2)` [arrondi FCFA inférieur `RG-23`], `pending_amount numeric(19,2)`, `source_count`, `source_refs_json`).
    - `payroll_earning_adjustment` (`id`, `staff_member_id`, `target_month`, `source_date`, `rubric_code`, `amount numeric(19,2)` [positif ou négatif `RG-22`], `reason`, `source_ref`, `created_by`, `created_at`).
    - `payroll_earning_dispute` (`id`, `staff_member_id`, `daily_earning_line_id`, `message`, `status` ∈ `{OPEN, ACCEPTED, REJECTED}`, `resolution_note`, `adjustment_id`, `resolved_by`, `resolved_at`, `RG-31`).
- **Moteur de calcul (`com.optimize.elykia.payroll.application`) :**
  - `CommissionScaleService` : résolution du barème effectif à une date donnée (override contrat > barème poste, jamais rétroactif sur journées figées `RG-19`), simulateur temps réel `POST /api/v2/payroll/scales/simulate` (`RG-26`).
  - `DailyEarningsCalculator` :
    - Attribue chaque opération à la personne physique qui détenait le compte commercial à `businessDate` via `CommercialAccountAssignment` (`RG-20`), et après relais : `com` au vendeur, `recov` à l'encaisseur (`RG-21`), retards RM selon `CH-10`.
    - Exclut les ventes refusées / en attente / non synchronisées (`RG-24`).
    - Calcule les montants « En attente de versement » vs « Acquis » selon `CH-07` (lecture des `CommercialCashEntry` et `FinanceDeposit` de `finance`).
    - Se fige automatiquement (`FROZEN`) dès la clôture de `FinanceDay` (`RG-27`, écouteur d'événement `FinanceDayClosedEvent` / réconciliation).
    - Crée une ligne négative `payroll_earning_adjustment` sur toute vente/mise annulée après paiement du mois (`RG-22`).
  - Endpoints `/api/v2/payroll/scales/**`, `/api/v2/payroll/daily-earnings/**`, `/api/v2/payroll/my-remuneration` (filtré strictement sur l'utilisateur connecté, `RG-28`), `/api/v2/payroll/disputes/**`.
- **Frontend Web (standalone `--ely-*`) :**
  - `/equipe/remuneration/scales` : paramétrage barèmes par poste + simulateur (`PU-08`).
  - `/equipe/remuneration/daily` : « Cumuls du jour » tous agents par date/agence/poste + export Excel (`PU-11`) + traitement des contestations (`PU-12`).
  - `/my-remuneration` : page personnelle (gains du jour, en attente, cumul mois, déductions prévues, net estimé, graphique évolution, détail des pièces, bouton « Signaler une erreur »).
- **Mobile (`mobile/`, SQLite `v49`) :**
  - Nouvelles tables miroirs filtrées par `commercialUsername` : `payroll_remuneration_summary_copy`, `payroll_daily_earning_copy`, `payroll_deduction_preview_copy`, `payroll_active_scale_copy`.
  - `RemunerationMirrorService.pull()` branché dans `SyncMasterService` juste après `FinanceMirrorService.pull()`.
  - Calcul local temps réel (`CH-11 B`, badge `Estimation` effacé après synchro, horodatage dernière MAJ `RG-32`) sur les saisies hors ligne du jour.
  - Intégration du bloc « Ma rémunération » dans `MyCashPage` (`/my-cash`, `PU-10`) et sur `tabs/dashboard`, plus écran détail `/my-remuneration` et option impression ticket Bluetooth (`RG-33`, `Q-08`).

#### Lot 4.3 — Dettes (`SALARY_DEDUCTION`), Avances, Prêts, Retenues, Paie mensuelle, Bulletins PDF & Solde de tout compte (`V119`–`V120`)

- **Migrations Flyway (`V119`–`V120`) :**
  - `V119__payroll_deductions_and_debt_salary_mode.sql` :
    - Si contrainte `CHECK` sur `debt_settlement.settlement_mode` : autoriser `'SALARY_DEDUCTION'`.
    - `payroll_salary_advance` (`id`, `staff_member_id`, `agency_id`, `payroll_month`, `requested_amount`, `approved_amount`, `reason`, `status` ∈ `{REQUESTED, APPROVED, REJECTED, PAID, DEDUCTED, CANCELLED}`, `requested_by`, `decided_by`, `paid_at`, `payment_mode`, `treasury_movement_id`, `RG-34`, `CH-15`, `CH-16`).
    - `payroll_staff_loan` (`id`, `staff_member_id`, `agency_id`, `principal_amount`, `installments_count`, `start_month`, `status` ∈ `{ACTIVE, PAID_OFF, CANCELLED}`, `treasury_movement_id`) + `payroll_staff_loan_installment` (`loan_id`, `due_month`, `amount`, `paid_amount`, `status`, `RG-35`).
    - `payroll_deduction_item` (`id`, `staff_member_id`, `kind` ∈ `{ONE_OFF_PENALTY, RECURRING_FIXED}`, `deduction_type_code`, `target_month`, `amount`, `reason`, `document_object_key`, `active`, `cancelled_at`, `cancel_reason`, `RG-36`, `RG-42`).
  - `V120__payroll_runs_payslips_and_exit_settlement.sql` :
    - `payroll_run` (`id`, `agency_id`, `payroll_month`, `status` ∈ `{DRAFT, IN_PREPARATION, PENDING_VALIDATION, VALIDATED, PARTIALLY_PAID, PAID, CLOSED}`, `prepared_by`, `submitted_at`, `validated_by`, `validated_at`, `returned_reason`, unique `(agency_id, payroll_month)`).
    - `payroll_payslip` (`id`, `payroll_run_id`, `staff_member_id`, `contract_id`, `authenticity_code` unique `ELY-XXXX-XXXX` [`RG-48`], `fixed_salary`, `prorata_days`, `prorata_base_days`, `variable_total`, `bonuses_total`, `gross_total`, `deductions_total`, `carried_over_deductions`, `net_to_pay`, `paid_total`, `status`, `is_exit_settlement`).
    - `payroll_payslip_line` (`payslip_id`, `section` ∈ `{FIXED, VARIABLE, ADJUSTMENT, BONUS, DEDUCTION}`, `label`, `basis_amount`, `rate_percent`, `amount`, `source_type`, `source_ref` [dont `debt_document_id`, `advance_id`, `loan_installment_id`]).
    - `payroll_payment` (`id`, `payslip_id`, `amount`, `payment_mode` ∈ `{CASH, FLOOZ, MIXX_BY_YAS, BANK}`, `external_reference`, `paid_at`, `paid_by`, `expense_id`, `treasury_movement_id`, `RG-47`).
    - `staff_exit_settlement` (`id`, `staff_member_id`, `contract_id`, `payslip_id`, `checklist_json` [`RG-15`], `credit_balance_refunded`, `remaining_open_debt`, `validated_by`, `validated_at`).
- **Évolutions ciblées sur `sale` & `finance` :**
  - **`sale` (`DebtService`) :** ajout `DebtSettlementMode.SALARY_DEDUCTION`, méthode idempotente `settleFromPayroll(holderUsername, debtId, amount, payslipReference, actor)` (refuse si déjà réglée en espèces `RG-41`, passe la dette à `PARTIALLY_SETTLED`/`SETTLED` `RG-37`), autorise `ROLE_PAYROLL_VALIDATE` en plus de `ROLE_DEBT_MANAGEMENT` ; migration UI `features/debt/` (`41/12` → `0/0`) avec support du mode « Retenue sur salaire ».
  - **`finance` :**
    - Type de dépense standard `SALAIRES` (`counts_as_agency_charge = true`) seedé si absent.
    - Remise d'une avance ou d'un prêt (`RG-34`, `PU-15`) : contrôle `financeDays.ensureWritable` + `treasury.assertFunds`, écriture `TreasuryMovement` (`PAYROLL_ADVANCE` / `PAYROLL_LOAN`).
    - Paiement d'un salaire (`RG-47`, `PU-17`) : génère automatiquement la dépense `SALAIRES` via `FinanceExpenseService` (rattachée à l'agent et au mois) et le mouvement de trésorerie correspondant.
    - Solde de tout compte (`RG-14`, `PU-06`) : appelle `CreditBalanceService.refund(..., reason = "DEPARTURE")` déjà conforme !
- **Workflow Paie (`com.optimize.elykia.payroll`) :**
  - Préparation (`RG-43`, `CH-21`) : liste les blocages (journées `FinanceDay` non arrêtées, écarts `CashGap` non décidés, contestations ouvertes).
  - Calcul automatique (`RG-44`) : fixe proratisé (`CH-18`), gains figés, régularisations, primes manuelles motivées (`RG-45`), imputation ordonnée et plafonnée des déductions (`CH-12`, `CH-13`, `CH-14`), net ≥ 0 avec report automatique (`RG-39`).
  - Double contrôle (`CH-22 B` : préparateur ≠ valideur, `elykia-operations-rigor` Invariant 9) ; paie validée figée (`RG-46`), renvoi motivé possible seulement avant premier paiement.
  - **Solde de tout compte (`RG-14`–`RG-15`, `PU-06`) :** contrôle les 6 points (sacoche `commercialstock` = 0 ou dette marchandise, portefeuille clients transféré, affectation `CommercialAccountAssignment` clôturée, journées/versements soldés, dettes traitées, avoir restitué) avec forçage motivé gestionnaire.
  - **Exports PDF (skill `elykia-pdf-style` & `receipt-authenticity`) :** Bulletin de paie PDF `ELY-XXXX-XXXX` (vérifiable), Solde de tout compte PDF, Livre de paie PDF & Excel (`RG-48`–`RG-50`).
- **Frontend Web & Mobile :**
  - Web standalone `--ely-*` : `/equipe/deductions` (avances à valider, prêts & échéanciers, retenues), `/equipe/payroll` (préparation, contrôle blocages, soumission, validation, paiements partiels/multi-modes, téléchargement bulletins & livre de paie), `/equipe/exit/:contractId` (assistant solde de tout compte).
  - Mobile (`mobile/`) : demande d'avance hors ligne (`CH-16 A`, synchro `SyncMasterService`) + consultation hors ligne des bulletins PDF (`PU-18`, `RG-48`).

---

### Étape 5 — Pilotage & Rapports (`pilotage`)

#### Lot 5.1 — Backend : Consolidation `reporting` & `bi`
- Ajouter `"payroll :: api"` aux `allowedDependencies` de `reporting` et `bi` (vérifier `ModularityTests`).
- Enrichir les agrégations :
  - **Clients 2027 :** compteurs `Actifs` / `Dormants` / `Archivés` et taux de renouvellement par agence/commercial (`RG-39`).
  - **Packs Tontine :** synthèse packs dans les rapports tontine/marges, avec test de non-double-comptage (`RG-44`, `RG-45`).
  - **Personnel & Paie :** état des commissions, livre de paie consolidé, échéancier contrats, encours avances/prêts/retenues, **rentabilité par agent** (ventes + recouvrements + marge générée vs coût rémunération), classement des agents (`RG-51`, `RG-52`, `PU-19`).

#### Lot 5.2 — Frontend Web : Migration complète du module `pilotage` (`514 hex / 39 font` → `0 / 0`)
- Migration NgModule → standalone Angular 21 + `shared/ui` + `--ely-*` (0 hex / 0 font-family) :
  - `features/report/` (`391 hex / 39 font` → `0/0`) : `report.routes.ts`, cockpit commerciaux, fiche commercial, journal, recouvrement, rapports mensuels, intégration des liens/onglets clients 2027, packs et rentabilité agents.
  - `features/bi/` (`123 hex / 0 font` → `0/0`) : `bi.routes.ts`, tableaux de bord BI (global, ventes, recouvrement, stock, packs, masse salariale) avec palettes graphiques lues depuis les tokens `--ely-*` via `getComputedStyle`.
- Mise à jour `.github/design-tokens-baseline.json` (**module `pilotage` à 100 % V2, 0 hex**).

---

### Étape 6 — Administration (`admin`), résiduels & nettoyage post-production

#### Lot 6.1 — Migration Web module `admin` & écrans résiduels actifs
- Migration standalone Angular 21 + `--ely-*` (`0 hex / 0 font`) :
  - **Module `admin` (`149 hex / 21 font` → `0/0`) :** `features/user/` (affichage du lien dossier personnel + statut `Suspendu`/`Sorti` `RG-05`, gestion appareils & lien OAuth2), `features/security/` (NgModule → standalone), `features/customer-activity-audit/`, `features/parameters/`, et épuration des hex hors aperçu de palette dans `features/company-settings/`.
  - **Écrans actifs résiduels dans les autres modules :** `features/carnet-ecart/` (`31/5`), `features/cash-desk/` (`51/4`), `features/article/` (`48/15`), `features/article-type/` (`27/14`), `features/inventory/` (`166/28`), wrapper NgModule `features/stock/`, `features/notifications/` (`20/8`), `features/ai-chat/` (`53/1`), `features/dashboard/` (`116/7`), `features/auth/` (`35/1`), `features/license/` (`9/0`), `shared/components/` (`62/4`), `shared/report-ui/` (`23/5`).

#### Lot 6.2 — Suppression groupée du code `@Deprecated(forRemoval = true)` (après mise en prod & observation)
- Conformément à la règle de transition commune aux 4 refontes, dans une itération dédiée **après validation en production** :
  - **Stock Lot 7 (`V121`–`V122`) :** suppression colonnes `Articles.stockQuantity`/`reservedQuantity`, silos `StockMovement`/`ArticleHistory`, `features/out/`, `features/history/`.
  - **Sale cleanup :** suppression `features/credit/` (`518/143`), `features/orders/` (`187/26`), `CommercialMonthlyStock*`, `sale_sync_dispute`.
  - **Finance Lot 9 :** suppression `AccountingDay`, `DailyAccountancy`, `CashDeposit`, `CashPeriodRemittance`, `CashSurplusReallocation`, `features/accounting-day/`, `features/expense/`, `features/operation/`, `features/deposit/`.
  - **Tontine Lot 8 :** suppression `TontineStock*`, `StockTontine*`, `TontineModule` legacy (`382/96`), `features/stock-tontine/` (`49/0`).
  - **Coque v1 :** suppression `layout/sidebar/` et `layout/breadcrumb/` une fois `UI_NAVIGATION_V2` généralisé.
  - **Résultat CI :** `.github/design-tokens-baseline.json` tombe à **`0 hex / 0 fontFamily`** sur 100 % du frontend admin.

#### Lot 6.3 — Raccordement avec la clôture d'exercice annuel (`.cursor/plans/year_end_closure.plan.md`)
- Vérifier que le bilan de clôture intègre :
  - les dettes du personnel (y compris reliquats de prêts/avances & dettes ouvertes post-sortie `CH-19`),
  - les avoirs commerciaux (imputés en fin d'exercice vs restitués en fin de contrat `RG-40`),
  - les soldes comptes clients issus des surplus/reliquats de packs tontine (`CH-06 A`),
  - la non-interférence entre clients archivés et historique comptable figé (`RG-09`).

---

## 6. Impacts ciblés sur les modules déjà livrés

Répond à la 3ᵉ action demandée par `ordre_migration_frontend_2027.plan.md` : ces évolutions restent **chirurgicales**, sans rouvrir la migration des modules déjà livrés.

| Module livré | Impact issu de **Clients 2027** | Impact issu de **Packs Tontine** | Impact issu de **Personnel & Paie** |
|---|---|---|---|
| **Ventes & Recouvrement (`sale`)** | Injection `ClientActiveStatusGuard` sur `createCredit`, `distribute`, `createRattrapage`, `createOrder` (`RG-31`). Exemption `PosCashSaleService` (passage). Implémentation `ClientOngoingOperationPort` (crédits/commandes en cours). Filtre `activeOnly=true` sur `/sales/new`. | Aucun changement de moteur FIFO : `CreditArticles.getTotalPrice()` lit déjà `SaleLinePricing.lineAmount` (à couvrir par un test d'intégration dédié). | Ajout `DebtSettlementMode.SALARY_DEDUCTION` + `DebtService.settleFromPayroll(...)` (`RG-37`, `RG-41`). Migration UI `features/debt/`. Lecture assiettes ventes/recouvrements/annulations par `payroll`. |
| **Finance & Caisse (`finance`)** | Aucun blocage des versements / recouvrements sur clients dormants (`CH-04 B`). | Si `CH-06 = B` : ajout `TreasuryMovementNature.TONTINE_SURPLUS_REFUND` (dans `REQUIRES_FUNDS`) + appel `financeDays.ensureWritable`. | Seed type dépense `SALAIRES` ; écriture `Expense` + `TreasuryMovement` au paiement paie/avances/prêts (`RG-34`, `RG-47`) ; raccordement `CreditBalanceService.refund(..., "DEPARTURE")` pour solde de tout compte ; événement/lecture clôture `FinanceDay` (`RG-27`, `RG-43`) et `FinanceMonthClosure` (`CH-21`). |
| **Tontine (`tontine`)** | Injection `ClientActiveStatusGuard` sur `registerMember` et `TontineMembershipRequestService.submit`. Implémentation `ClientOngoingOperationPort` (membres non livrés/non soldés). Sélecteur clients actifs sur `/tontine/enroll`. | Extension directe sur Tontine v2 (`/api/v2/tontine/packs/**`, `V113`–`V114`, `pages/v2/` + Mobile Lot 9). | Lecture des cotisations tontine par `payroll` (si commission tontine activée `CH-08`). |
| **Carnet (`carnet`)** | `RecoveryFieldPlanService.updateClientContact` → `ClientService.updatePhoneAndGeo` : aligne la validation téléphone, **ne renouvelle jamais** le client (`RG-25`). | Suivi des membres en retard sur leur pack (`PU-08`). | Lecture des encaissements de retard du chef de recouvrement par `payroll` (`CH-10`). |
| **Sécurité (`securities`)** | Permissions `ROLE_CLIENT_ARCHIVE_DORMANT`, `ROLE_CLIENT_VALIDATION_SETTINGS`, `ROLE_CLIENT_DUPLICATE_RESOLVE`. | Permissions `ROLE_TONTINE_PACK_MANAGE`, `ROLE_TONTINE_PACK_CHANGE_APPROVE`. | `UserService.setActive(false)` révoque `RefreshToken` + `OAuth2Authorization` ; `UserDetailsImpl.isEnabled()` branché (`RG-05`) ; permissions `ROLE_STAFF_*` / `ROLE_PAYROLL_*`. |

---

## 7. Réservation des versions Flyway & SQLite Mobile

> **Rappel garde-fou CI (`.github/scripts/check-flyway-versions.py`) :** `V001`–`V051` identiques à `main`, `V052`–`V061` réservés à `main`, `V062`–`V109` occupés sur `migration-develop`.

| Flyway | Lot | Contenu principal | Catalogue IA (`schema-catalog.json`) |
|---|---|---|---|
| `V110` | `1.1` | `client_validation_config`, préfixes, interdits, types de pièces, `client_rollover_run` | +4 tables |
| `V111` | `1.1` | `client.activation_status` (`DORMANT`/`ARCHIVED`), `captured_at`, `last_renewed_at`, `client_status_history`, `client_field_change_history`, permissions | MAJ `client` + 2 tables |
| `V112` | `2.3` | `client_probable_duplicate`, `client.linked_primary_client_id` *(optionnel `CH-02`)* | +1 table |
| `V113` | `3.1` | `tontine_pack`, `tontine_pack_agency`, `tontine_pack_item`, `tontine_pack_history`, `tontine_member.tontine_pack_id`, `tontine_member_pack_history`, permissions | +5 tables + MAJ `tontine_member` |
| `V114` | `3.2` | Colonnes packs sur `tontine_delivery*`, `tontine_pack_substitution_request`, `tontine_pack_need_snapshot` | +2 tables + MAJ `tontine_delivery*` |
| `V115` | `4.1` | Dossiers personnel unifiés (`staff_member`, `staff_document`, `staff_change_history`), `staff_contract`, `staff_contract_amendment` | +5 tables *(sans données salariales sensibles hors droits)* |
| `V116` | `4.1` | Permissions `ROLE_STAFF_*` / `ROLE_PAYROLL_*`, `staff_alert_log` | — |
| `V117` | `4.2` | `payroll_role_scale`, `payroll_scale_rule`, `payroll_contract_rate_override`, `payroll_scale_history` | Exclu ou filtré selon confidentialité |
| `V118` | `4.2` | `payroll_daily_earning`, `payroll_daily_earning_line`, `payroll_earning_adjustment`, `payroll_earning_dispute` | Exclu (confidentialité salaires) |
| `V119` | `4.3` | `SALARY_DEDUCTION` sur `debt_settlement`, `payroll_salary_advance`, `payroll_staff_loan*`, `payroll_deduction_item` | MAJ `debt_settlement` |
| `V120` | `4.3` | `payroll_run`, `payroll_payslip*`, `payroll_payment`, `staff_exit_settlement` | Exclu (confidentialité salaires) |
| `V121+` | `6.2` | Nettoyage post-prod des tables/colonnes `@Deprecated(forRemoval = true)` | Retrait tables supprimées |

| SQLite Mobile | Lot | Contenu principal |
|---|---|---|
| `v47` | `1.2` | Colonnes `activationStatus`, `capturedAt`, `lastRenewedAt`, `phoneVerifiedWithClient`, `pendingRenewal`, `activeCycleYear` sur `clients` + `client_validation_rules_cache` |
| `v48` | `3.4` | Alignement Tontine Lot 9 (`cotisationDate`, `receivedOn`, statuts v2) + `tontine_packs`, `tontine_pack_items`, colonnes pack sur `tontine_members`/`tontine_deliveries` |
| `v49` | `4.2` / `4.3` | `payroll_remuneration_summary_copy`, `payroll_daily_earning_copy`, `payroll_deduction_preview_copy`, `payroll_active_scale_copy`, `payroll_advance_request_local`, `payroll_payslip_copy` |

---

## 8. Matrice des arbitrages métier (`CH-xx` / `Q-xx`)

> Tous les paramètres configurables (âge, préfixes, seuils, modes) sont stockés en base / `application.yml` afin qu'un ajustement métier ultérieur ne nécessite aucun redéploiement. Les points marqués **Bloquant** doivent être tranchés avant le démarrage du lot indiqué.

### 8.1 Clients Validation 2027 (bloque Étape 1)
| Code | Sujet | Recommandation / Défaut technique | Criticité |
|---|---|---|---|
| `Q-01` | Date du passage à 2027 + date prévue d'archivage | 1er janvier 2027 (à confirmer selon fenêtre APK + formation) | **Bloquant Lot 1.1** |
| `CH-03` | Clients créés/MAJ juste avant le passage | **Option A** (tous dormants ; simple et uniforme) | **Bloquant Lot 1.1** |
| `CH-04` | Encaissement sur crédit/tontine en cours d'un dormant | **Option B** (toujours encaissé + rappel non bloquant) | **Bloquant Lot 1.1** |
| `CH-05` | Opération hors ligne juste après renouvellement local | **Option A** (autorisé, synchro renouvellement avant opération) | **Bloquant Lot 1.2** |
| `Q-03` | Âge minimum unique | **18 ans** (paramétrable `RG-03`) | **Bloquant Lot 1.1** |
| `Q-04` | Préfixes téléphone + numéros génériques interdits | Préfixes Togo (`70,71,78,79,90-93,96-99`, statuer sur `72`) + 4 numéros `V000` (paramétrables) | **Bloquant Lot 1.1** |
| `Q-07` | Fiches `PROMOTER` passent-elles dormantes ? | À trancher (exclues par défaut si non clientes) | **Bloquant Lot 1.1** |
| `CH-01`, `Q-02`, `Q-05` | Photo pièce obligatoire, formats pièces, personne à contacter | **CH-01=A** (paramétrable), liste types pièces + regex, `Q-05` paramétrable | Paramétrable (Lot 1.1) |
| `CH-06`, `CH-07`, `CH-08` | Recherche agence, renouvellement web, archivage manuel | **CH-06=A**, **CH-07=A**, **CH-08=A** | Lot 1.2 / 1.3 / 2.1 |
| `CH-02`, `Q-06`, `Q-08` | Doublons probables, répétition annuelle, périmètre reporté | **CH-02=A** (Lot 2.3 séparé), `RG-17` prêt pour 2028 | Non bloquant Étape 1 |

### 8.2 Packs Tontine (bloque Étape 3)
| Code | Sujet | Recommandation / Défaut technique | Criticité |
|---|---|---|---|
| `CH-01`, `CH-03`, `CH-04` | Coexistence libre/packs, lien mise↔pack, périmètre 200 F | **CH-01=B**, **CH-03=A**, **CH-04=A** | **Bloquant Lot 3.1** |
| `CH-06` | Forme du surplus (« + argent ») | **Option A** (compte client) ; **Option B** (espèces guichet) nécessite le hook `TreasuryMovementNature.TONTINE_SURPLUS_REFUND` | **Bloquant Lot 3.2** |
| `CH-07`, `CH-05` | Collecte insuffisante & définition « collecte normale » | **CH-07=A** (complément ou pack inférieur), **CH-05=A** (montant) | **Bloquant Lot 3.2** |
| `CH-10` | Répartition remise pack pour marges | **Option A** (prorata prix tontine sur `SaleLinePricing.lineAmount`) | **Bloquant Lot 3.1** |
| `CH-02`, `CH-08`, `CH-09`, `CH-11..17`, `Q-01..09` | Délais, changements, garantie prix, substitution, création auto, espace client, catalogue 5ᵉ édition | **CH-02/08/09/11/12/13/14/15/17=A**, **CH-16=B** ; catalogue `Q-02` fourni avant ouverture 5ᵉ éd. | Lots 3.1–3.4 |

### 8.3 Gestion du personnel (bloque Étape 4)
| Code | Sujet | Recommandation / Défaut technique | Criticité |
|---|---|---|---|
| `CH-01`, `CH-02`, `CH-03`, `Q-01`, `Q-06` | Personnel couvert, rappels échéance, expiré sans décision, postes/contrats initiaux | **CH-01=A**, **CH-02=A** (30/15/7/J0), **CH-03=B** | **Bloquant Lot 4.1** |
| `CH-04..10`, `Q-02`, `Q-03` | Fixe+variable, assiette `com` (validée vs encaissée, prix vs marge), condition versement `recov`, rubriques actives, paliers, RM | **CH-04=A**, **CH-05=B**, **CH-06=A**, **CH-07=B**, **CH-08=B**, **CH-09=A**, **CH-10=A** | **Bloquant Lot 4.2** |
| `CH-11`, `Q-08` | Calcul cumul téléphone (serveur vs estimation locale) & ticket Bluetooth | **CH-11=B** (estimation locale confirmée à la synchro) | **Bloquant Lot 4.2** |
| `CH-12..19`, `CH-21`, `CH-22` | Dettes auto, ordre/plafond déductions, plafond/demande avance, prorata, clôture mois Finance, double contrôle paie | **CH-12/13/14/15/16/17/18/19=A**, **CH-21=B**, **CH-22=B** | **Bloquant Lot 4.3** |
| `CH-20`, `Q-04`, `Q-05`, `Q-07`, `Q-09` | Canal SMS, durée essai, types retenues/seuil pièce, alerte agent | **CH-20=A** (app d'abord) | Paramétrable |

---

## 9. Table transversale « Cas qui faussent l'opération »

À reprendre, enrichir et prouver par un test automatisé par ligne dans **chaque lot** (skill `.cursor/skills/elykia-operations-rigor/SKILL.md`) :

| Lot | Cas critique | Fait observable attendu (invariant) | Type de test exigé |
|---|---|---|---|
| `1.1` | Nouvelle opération sur client `DORMANT`, `ARCHIVED` ou `PENDING` | Refus métier stable sur les 10 points d'entrée (`sale`, `tontine`, `client`, `customer`) ; aucune ligne écrite. | IT Spring Boot par endpoint (`RG-31`) |
| `1.1` | Encaissement sur crédit ou tontine en cours d'un client `DORMANT` | Accepté sans erreur (`CH-04 B`) ; le solde/registre Finance est mis à jour normalement. | IT `CreditRecovery` + `TontineService` |
| `1.1` | Correction tél./GPS par Chef de recouvrement sur client `DORMANT` | Tél./GPS mis à jour ; `activationStatus` reste `DORMANT` (`RG-25`). | IT `RecoveryFieldPlanService` |
| `1.1` | Rejeu de la bascule 2027 après renouvellements et créations | Zéro impact sur les clients créés/renouvelés après `cutoff_date` et sur `PENDING` (`RG-12`, `RG-16`). | IT `ClientRolloverService` |
| `1.1` | Création hors ligne le 30/12 synchronisée le 02/01 | Classé selon `capturedAt` (30/12), pas `syncDate` (`RG-14`). | IT `ClientService` (`Clock` fixe) |
| `1.1` | Numéro générique hérité (`96666666`) présenté au renouvellement | Refus métier clair (`RG-04`) ; aucune mise à jour enregistrée. | Unit + IT `ClientRenewalService` |
| `1.2` | Synchro mobile : renouvellement + vente sur le même client | Le renouvellement part en premier ; en cas de refus serveur, le client repasse `DORMANT` localement, l'erreur va en `sync_logs` et les autres pièces du lot continuent. | Vitest `SyncMasterService` + `ClientSyncService` |
| `2.1` | Archivage d'un client `DORMANT` ayant un crédit, une tontine, une commande ou un solde compte > 0 | Protégé par `ClientOngoingOperationPort` : reste `DORMANT`, compté dans « conservés » (`RG-33`, `RG-35`). | IT multi-modules `ClientArchiveService` |
| `3.1` | Répartition prorata d'un pack sur N articles avec arrondis | `sum(allocatedLineAmount) == packPrice` au franc exact ; écart porté sur la ligne de plus forte valeur (`RG-37`). | Tests paramétrés `BigDecimal` |
| `3.1` | Deux adhésions simultanées sur la dernière place d'un quota pack | Verrou pessimiste sur `tontine_pack` : une passe (ferme le pack), l'autre reçoit un refus métier propre (`RG-05`). | Test concurrence 2 threads |
| `3.2` | Remise « pack + argent » avec stock insuffisant ou échec trésorerie | Transaction unique : ni stock consommé, ni `Credit` créé, ni surplus versé, ni statut `DELIVERED` (`RG-29`). | IT `TontineDeliveryService` |
| `3.2` | Agrégation chiffre d'affaires & marges avec packs + formule libre | Le pack est compté une seule fois pour `packPrice` ; `margePack == sum(margeLigneFIFO)` (`RG-44`, `RG-45`). | IT `TontinePackReportService` + `Sale` |
| `4.1` | Suspension ou sortie d'un agent connecté (JWT, OAuth2 externe/embarqué) | Accès coupé immédiatement ; refresh token & session OAuth2 révoqués ; affectation `COM...` clôturée sans bloquer un nouveau titulaire (`RG-05`). | IT `SecurityAuthFacade` + `StaffDirectoryService` |
| `4.1` | Deux contrats qui se chevauchent pour la même personne | Refus métier + contrainte base ; aucune période dupliquée (`RG-08`). | IT `StaffContractLifecycleService` |
| `4.2` | Changement de taux de commission ou changement de titulaire de compte `COM` | Les journées `FROZEN` ne changent jamais ; les gains passés restent au titulaire d'origine (`RG-19`, `RG-20`). | IT `DailyEarningsCalculator` |
| `4.2` | Vente ou mise annulée après paiement de la paie du mois | Crée une ligne négative de régularisation sur le mois suivant ; le bulletin payé reste immuable (`RG-22`, `RG-46`). | IT `DailyEarningsCalculator` |
| `4.3` | Préparation de paie avec journée `FinanceDay` ouverte ou écart non décidé | Bloquée avec la liste exacte des journées/écarts bloquants (`RG-43`). | IT `PayrollRunService` |
| `4.3` | Dette déjà payée en espèces au guichet + préparation paie | Jamais déduite une seconde fois (`RG-41`) ; net à payer jamais négatif, excédent reporté (`RG-39`). | IT `PayrollRunService` + `DebtService` |
| `4.3` | Validation de paie par le préparateur (`CH-22 B`) ou accès bulletin d'un collègue | Refus `403` strict (`RG-28`, Invariant 9) ; code `ELY-XXXX-XXXX` hors périmètre répond document inconnu. | IT sécurité Spring |
| `4.3` | Solde de tout compte avec sacoche non rendue ou avoir commercial | Check-list signale chaque point ; restitution avoir passe par `CreditBalanceService.refund(..., "DEPARTURE")` sans jamais passer sous zéro (`RG-14`, `RG-15`). | IT `StaffExitSettlementService` |

---

## 10. Runbook de bascule 2027, risques et plan de repli

### 10.1 Risques majeurs & parades
1. **Fenêtre serrée avant le 1er janvier (`Q-01`) :** même si Finance Lots 1–8 sont déjà livrés, le déploiement APK terrain + la formation des commerciaux exigent une marge d'au moins **10 jours ouvrés** avant la bascule.
   - **Plan de repli :** si la date `Q-01` est imminente, livrer **Lot 1.1 + Lot 1.2 + formulaire web minimal du Lot 1.3** (critères, états, contrôle serveur, liste mobile 2027 + renouvellement), et décaler la refonte esthétique complète de `clients`, l'archivage (`2.1`) et les doublons (`2.3`) en janvier.
2. **Synchronisation mobile en retard au moment de la bascule :** un commercial qui n'a pas synchronisé avant le passage pourrait pousser des fiches saisies le 30/12 le 02/01.
   - **Parade :** déploiement de l'APK portant `capturedAt` (`Lot 1.2`) **avant** la bascule (`RG-14`) + consigne de synchronisation complète la veille.
3. **Changement de modèle de validation sur le web et le mobile simultanément :** risque de blocage terrain si une règle de référence (`Q-02`, `Q-04`) est trop stricte.
   - **Parade :** toutes les listes de référence sont paramétrables à chaud sans redéploiement (`RG-03`) ; répétition à blanc (`Lot 0.3`) sur un dump réel avant le jour J.
4. **Confidentialité des salaires dans Elykia IA :** les nouvelles tables `payroll_*` contiennent des rémunérations individuelles.
   - **Parade :** **ne jamais exposer** les tables de bulletins/salaires individuels dans `backend/src/main/resources/ai/schema-catalog.json` (seules les tables non nominatives ou agrégats autorisés, jamais de fuite cross-agent).

### 10.2 Séquence opérationnelle du jour de bascule 2027
1. **J-10 :** Déploiement Backend `Lot 1.1` + Web `Lot 1.3` en test, puis prod (mode préparatoire : bascule pas encore exécutée, `capturedAt` actif, règles `RG-03` vérifiées par le gestionnaire).
2. **J-7 :** Publication APK Mobile `Lot 1.2` + vérification du taux de mise à jour des téléphones + formation courte (< 1 h) des commerciaux.
3. **J-1 (soir, après clôture `FinanceDay` & `SaleDayClosure`) :** Sauvegarde PostgreSQL complète + synchronisation finale des téléphones.
4. **J0 (00:05 GMT) :** Exécution idempotente de `POST /api/v1/clients/rollover` par le gestionnaire (`ROLE_CLIENT_ARCHIVE_DORMANT`), vérification des compteurs par agence (`Actifs = 0`, `Dormants = N`, `En attente espace client = inchangé`), contrôle smoke test d'un encaissement sur crédit/tontine d'un client dormant (`CH-04 B`).
5. **J+1 à J+15 :** Suivi quotidien de l'indicateur « Renouvellements refusés en attente de correction » et ajustement à chaud des listes de référence si besoin.

---

## 11. Checklist de validation de chaque PR vers `migration-develop`

Chaque lot est livré dans sa propre branche tirée de `origin/migration-develop` et fusionné par PR vers `migration-develop` uniquement si **tous** les points suivants sont verts :

- [ ] **Backend :** `mvn test` vert (dont `ModularityTests`, `SystemClockUsageTest`, seuils JaCoCo non assouplis) + test d'upgrade Flyway sur PostgreSQL 15 + `python3 .github/scripts/check-flyway-versions.py`.
- [ ] **Frontend :** `npm run test:ci` (Vitest) vert + `python3 .github/scripts/check-frontend-architecture.py` + `python3 .github/scripts/check-frontend-design-tokens.py` (strict 0 hex/font sur les nouvelles pages, cliquet abaissé) + test de couverture `app-modules.registry.ts` + vérif palette fictive (si tokens touchés) + aucun mot « domaine » visible dans l'UI.
- [ ] **Mobile (si touché) :** `npm run test:ci` (Vitest) vert + local-first SQLite & filtrage `commercialUsername` vérifiés + 3 fichiers de version incrémentés (`mobile-version-bump`) + nouvelles icônes déclarées dans `register-icons.ts`.
- [ ] **Espace client (si touché) :** `npm run test:unit` (Karma/Jasmine) + `npm run test:e2e` (Playwright) verts.
- [ ] **Rigueur opérationnelle :** table « Cas qui faussent l'opération » complète, chaque ligne prouvée par un test exécutant la chaîne réelle.
- [ ] **Documentation & IA :** `backend/src/main/resources/ai/schema-catalog.json` (si DDL queryable), `user-guide/docs/` + `python user-guide/generate_rag_index.py` + `frontend/src/user-guide/`, `docs/CHANGELOG.md` + versions SemVer, `memory-bank/` (`activeContext.md`, `progress.md`, `decisions.md`) et `.cursor/plans/` inclus dans le commit.
