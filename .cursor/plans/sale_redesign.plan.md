---
name: Refonte du module Vente
overview: Refonte métier du module Vente d'ELYKIA (ventes à crédit des commerciaux, distribution mobile hors ligne, vente comptant à la caisse, commandes, retours et annulations, recouvrement, clôture journalière), dans la continuité de la refonte du stock (PR 309/310). Livrable 1 = ce plan, à valider avant les maquettes HTML de docs/maquettes/vente/ (web uniquement ; alignement mobile reporté).
status: Réponses métier du 2026-11-30 = référence. Première vague (V081–V087) puis corrections de revue (V088–V089, contrat v2) dans la branche ; reste la migration standalone de features/credit, le réalignement des maquettes et l’alignement mobile (lot 8).
branch: migration/sale-redesign-maquettes
maquettes: docs/maquettes/vente/
---

# Refonte du module Vente

> **Statut : réponses métier du 2026-11-30 = référence.** Une première vague est déjà dans la branche (`V081`–`V087` : caisse, registre, demandes, balance, clôture, historique des 400). Elle est encore branchée sur `PATCH /api/v1/credits/distribute-articles`. Le contrat cible est `POST /api/v2/sales/distributions` ; l'ancien point d'entrée est à déprécier, pas à prolonger. Les maquettes web restent à réaligner (§10, lot 8 pour le mobile).
>
> **Revue PR 312 (2026-11-30) corrigée.** Remise magasin des ventes caisse, remise caisse par ligne avec permission, Flooz / Mixx by Yas, échange seulement, `POST /api/v2/sales/distributions`, mise ≥ reste ÷ 30, plafond par commercial, commandes `READY` et réservation paramétrable, retours en attente réservés, instantané mobile lu dans le stock continu, fusion retirée, ancien code déprécié. Écart assumé : avec `ORDER_STOCK_RESERVATION = COMMERCIAL`, l'acceptation passe la commande à « prête » si le stock du commercial la couvre, sans réservation ferme dans son stock. Les refus de synchronisation sont historisés (`sale_sync_failure`) et corrigés par le commercial plutôt que décidés par le gestionnaire (décision du propriétaire).
>
> **2026-11-30 : réponses métier intégrées** (§13). Les maquettes web restent à réaligner sur ces réponses : fusion de crédits retirée, paiements Flooz / Mixx by Yas, paramètre « distribution par commande uniquement », réservation de commande paramétrable, clôture à 21 h par SEC / GES / ADM, ventes tontine hors de la liste des ventes.
>
> **Règle de transition (s'applique à tout le chantier).** Tout ancien mécanisme remodelé par la migration (stock mensuel, vente comptant sur le stock d'un commercial, commercial d'agence, fusion de crédits, ancien contrat de distribution…) est marqué **`@Deprecated(forRemoval = true)`** côté Java (et `/** @deprecated */` côté TypeScript) **dès que son remplaçant existe**, avec un renvoi vers le remplaçant. Il ne reçoit plus de nouvelle fonctionnalité. Il n'est conservé que le temps de la mise en production et de la vérification que tout le projet fonctionne sur le nouveau code ; une **itération de nettoyage** dédiée (lot 7) le supprime ensuite en bloc.

## Sommaire

1. [Résumé](#1-résumé)
2. [Analyse de l'existant](#2-analyse-de-lexistant)
3. [Problèmes relevés](#3-problèmes-relevés)
4. [Principes de la cible](#4-principes-de-la-cible)
5. [Processus cibles](#5-processus-cibles)
6. [Rôles et droits](#6-rôles-et-droits)
7. [Pilotage : tableau de bord et indicateurs](#7-pilotage--tableau-de-bord-et-indicateurs)
8. [Écrans et maquettes](#8-écrans-et-maquettes)
9. [Écarts avec le backend](#9-écarts-avec-le-backend)
10. [Mobile](#10-mobile)
11. [Mise en œuvre par lots](#11-mise-en-œuvre-par-lots)
12. [Reprise des données et risques](#12-reprise-des-données-et-risques)
13. [Questions métier ouvertes](#13-questions-métier-ouvertes)

---

## 1. Résumé

La refonte du stock (PR 310) a donné au magasin **une seule vérité par agence** et un seul moteur de mouvement. Le module Vente, lui, vend encore sur l'**ancien stock commercial mensuel** (`CommercialMonthlyStock`) : le stock commercial continu (`commercialstock`, couches FIFO) n'est alimenté qu'en **miroir** après coup (`LegacyStockShadowSync`). Trois constats dominent :

1. **Deux stocks commerciaux vivent en parallèle.** La distribution (mobile et web), la vente comptant, les annulations, les retours et les rattrapages écrivent dans `CommercialMonthlyStock` ; `commercialstock` est recopié par événement après commit. Le paramètre `CREDIT_SALE_PRICE_SOURCE` existe mais **n'est pas appliqué** à la vente : le prix vient du prix moyen pondéré du mois (`weightedAverageUnitPrice`).
2. **La vente comptant est bricolée sur le stock d'un commercial.** Une vente au comptoir exige un commercial rattaché au client, crée une demande de sortie « validée » à son nom, puis gonfle artificiellement son stock (`quantityTaken` + `quantitySold`) à la remise. L'encaissement est compté **deux fois** : dans la caisse « Ventes comptant » et, par l'événement `CreditCollectionEvent` (source `INITIAL_SALE`), dans le « à verser » du rapport journalier du commercial.
3. **Les contrôles reposent sur le terrain et ne sont pas pilotés.** Pas de plafond d'encours par client ni par commercial, pas de remise encadrée, pas de file de litiges de synchronisation, une caisse globale qui s'ouvre toute seule, des droits caisse contrôlés par nom de profil (et jamais appelés à la création d'une vente comptant), des retards calculés en mémoire.

La cible tient en une phrase : **une vente = un document typé (crédit, distribution, comptant, tontine) qui consomme un seul stock (magasin de l'agence ou stock continu du commercial) par un seul moteur, encaisse dans une seule caisse (journée du commercial ou session de caisse), et se clôture chaque jour par agence.**

Le module **Ventes & Recouvrement** gagne : un point de vente pour la caisse, une file de travail des ventes à traiter (litiges de synchronisation, remises, annulations), une balance âgée du portefeuille, et une clôture journalière des ventes.

---

## 2. Analyse de l'existant

### 2.1 Backend — module `sale` (`com.optimize.elykia.sale`, 64 classes de domaine, 53 services)

| Brique | Classes | Ce qu'elle fait | État |
|---|---|---|---|
| Vente (agrégat) | `Credit` (table `credit`), `CreditArticles`, `SaleType {CREDIT, CASH, TONTINE}`, `SaleLifecyclePolicy` (`CreditSalePolicy`, `CashSalePolicy`, `TontineSalePolicy`) | Une seule entité porte crédits, ventes comptant et ventes tontine. Statuts `CREATED → VALIDATED → INPROGRESS → (DELIVERED) → ENDED / SETTLED`, + `MERGED`, `CANCELLED` | ~60 colonnes dont des indicateurs dénormalisés (`riskLevel`, `paymentRegularityScore`, `customerSegment`…) jamais pilotés. `MERGED` = reste de la **fusion de crédits** (voir ci-dessous) |
| Fusion de crédits (héritée, abandonnée) | `CreditStatus.MERGED`, `MergeCreditDto` (backend), `credit-merge-modal`, `README-CREDIT-MERGE.md`, `CreditService.mergeCredits / mergeable` (frontend), exclusions `MERGED` dans `CreditArticlesRepository` et `CreditArticleUnitPricePolicy` | Datait de l'époque sans stock mensuel : on créait des crédits de type commercial puis on les fusionnait pour constituer le stock du commercial | **Plus utilisée** : à supprimer (§5.5, lot 1) |
| Crédit magasin | `CreditSaleService.createCredit / validateCredit / startCredit(distribution=false)` | Saisie web, validation, démarrage = sortie magasin par `WarehouseStockPort.releaseStockWithFifo` | Aligné sur le stock v2 (PR 310) |
| Distribution | `CreditSaleService.distributeArticlesV2` (`PATCH /api/v1/credits/distribute-articles`) | Vente sur le stock déjà sorti par le commercial : contrôle de stock, prix = PMP du `CommercialMonthlyStockItem`, crédit validé et démarré en une fois | Écrit l'ancien stock mensuel ; le stock continu suit en miroir |
| Vente comptant | `CashSaleService` + `CashSalesRegisterService` (module `finance`) | Devis magasin (`WarehouseCashSalePricingPort`, conditionnements, prix gros), réservation `CASH_SALE`, demande de sortie validée, encaissement immédiat, règlement à la remise magasin | Voir §3.2 |
| Vente tontine | `TontineSaleService` (appelé par `TontineCreditCreationService`) | Crée une vente `TONTINE` à la livraison d'une commande tontine | Reste au module Tontine ; visible dans la liste des ventes |
| Commandes clients | `Order`, `OrderService`, `OrderStockRequestService` | `PENDING → ACCEPTED → SOLD` (+ `DENIED`, `CANCEL`) ; acceptation groupée ; la vente passe par `transformOrderToCredit` → `distributeArticlesV2` | La commande ne réserve rien ; la vente échoue si le commercial n'a pas le stock |
| Recouvrement | `CreditRecoveryUseCase` / `CreditRecoveryApplicationService`, `CreditTimeline`, `RecoverySource` | Port unique (web, lot TFJ, mobile, chef de recouvrement, Mobile Money, écarts de carnet), `POST /api/v1/credits/recoveries/batch` | Unifié (PR 2.17.0) ; base saine |
| Retards & échéances | `CreditLateService` (`DELAI`, `ECHEANCE`), `CreditEcheanceService` | Retard de délai (fin prévue dépassée) et d'échéance (mises payées < jours écoulés) ; « échéances » = crédits dont la fin prévue tombe aujourd'hui / cette semaine | Calcul en mémoire sur tous les crédits ; pas d'échéancier stocké ; pas de balance âgée |
| Annulations | `SaleCancellationService` (annulation **en masse** par commercial et période, aperçu, PDF, outbox), `PATCH {id}/cancel-cash` | Exclut les ventes déjà encaissées ; restaure le stock mensuel | Pas d'annulation unitaire demandée/validée ; pas de retour client après encaissement |
| Retours commerciaux (hérités) | `StockReturnService` (`CREATED → RECEIVED`) | Retour au magasin ; miroir vers `CommercialStockReturn` (v2, contrôlé) | Remplacé par le retour contrôlé v2 côté stock |
| Rattrapages | `RattrapageCreditService` | Vente oubliée sur un stock mensuel passé | Concept légitime (régularisation antidatée) mais branché sur l'ancien stock |
| Dettes | `DebtService` (1 039 lignes), `DebtDocument` | Dettes commerciales et magasinier (manquants, écarts) | Raccordé au stock continu (`DEBT_WRITE_OFF`) |
| Portefeuille | `ClientCommercialPortfolioService` (`client`), `InProgressCreditsTransferService`, `CollectorTransferReportService`, `change-collector` | Multi-assignation, relais, transfert des crédits en cours | Fonctionnel ; pas de vue « portefeuille » côté Ventes |
| Pilotage | `VentesModuleDashboardController` (`/api/v1/ventes/dashboard`), `SaleNavigationProvider`, `CreditListSummaryService` | 4 indicateurs (ventes, retards, en cours, part en retard), points d'attention retards | Mélange les types de vente ; aucun indicateur de recouvrement ni de caisse |

### 2.2 Modules voisins

| Module | Lien avec la vente |
|---|---|
| `commercialstock` | Positions et couches FIFO par commercial et activité (CREDIT / TONTINE), `CommercialStockFacade` (consommation FIFO, restauration, réalignement de prix), `SalePriceResolver` (`LAYER_FIFO` / `CURRENT_CATALOG`). **Pas appelé par la vente** : seulement en miroir. |
| `inventory` (stock v2) | `WarehouseStockPort` : réservation `CASH_SALE`, sortie FIFO au démarrage d'un crédit magasin, demandes de sortie v2 (préparation, remise « reçu par »). |
| `carnet` | Chef de recouvrement : board, plan terrain, contrôles, écarts de carnet (`CarnetEcartDecisionService` → `CreditRecoveryUseCase`). |
| `finance` | Journée comptable (`DailyAccountancy` par commercial), versements, caisse (`/cash-desk`), caisse « Ventes comptant » (`CashSalesRegisterSession` / `Entry`), rapport journalier (onglet caisse). |
| `reporting` | `DailyReportEventListener` : chaque `CreditCollectionEvent` augmente les encaissements et le « à verser » du commercial. |
| `client` | Unicité du crédit en cours par objet (`PERSONAL`, `BUSINESS`, `EVENT`), autorisation crédit affaires, adhésion (`assertCreditAllowed`). |

### 2.3 Frontend admin

- Module **Ventes & Recouvrement** (`app-modules.registry.ts`) : Liste des ventes, Articles vendus, Annulation ventes, Retards, Échéances, Recouvrements, Rattrapages, Écarts de carnet, Dettes, Transfert ventes, Ancien portefeuille.
- `features/credit/` est encore en **NgModule** (`credit.module.ts`, `credit-routing.module.ts`) ; la saisie (crédit **et** vente comptant) est un seul formulaire `credit-add` ; la distribution web `credit/distribute/:id`.
- La caisse « Ventes comptant » est dans le module **Finance & Caisse** (`/cash-desk/daily-operation`) et l'onglet du rapport journalier ; les commandes sont dans le module **Clients** (`/orders`).
- Maquettes de navigation existantes : `docs/maquettes/navigation-modules/Domaine-Ventes.dc.html`, `Ventes-Retards.dc.html` (tableau de bord générique du module).

### 2.4 Mobile (`mobile/`, Ionic 9, local-first SQLite)

- `features/distributions` (nouvelle / modification de distribution), `core/services/distribution.service.ts` (974 lignes), synchronisation `distribution-sync.service.ts` → `PATCH /api/v1/credits/distribute-articles`.
- Contrôle de stock local sur `commercialStockRepository.getStockItem(...).quantityRemaining`, prix = `stockItem.unitPrice`.
- Pas de vente comptant sur le mobile. Reçus via `printing.service.ts` (`SHOW_RECEIPT_UNIT_PRICE`).
- Recouvrement, rapport journalier, commandes (`features/orders`) et stock (`features/stock`) en local-first.

---

## 3. Problèmes relevés

### 3.1 Stock commercial : deux vérités et risque de double comptage

| # | Constat | Où | Conséquence |
|---|---|---|---|
| V1 | La vente consomme `CommercialMonthlyStock`, le stock continu est recopié par `LegacyStockMovementEvent` **après commit**, dans une transaction séparée | `CreditSaleService.checkAndUpdateStockCommercial`, `CommercialStockMovementService`, `LegacyStockShadowSync` | Si le miroir échoue, les deux stocks divergent sans alerte ; la couche FIFO consommée n'est pas celle de la vente (coût d'achat de la ligne = PMP du mois, pas le coût de couche) |
| V2 | `CREDIT_SALE_PRICE_SOURCE` documenté mais non appliqué | `applyDistributionPricingFromStock` (PMP), `SalePriceResolver` inutilisé par la vente | Le gestionnaire croit régler le prix des distributions ; il ne règle rien |
| V3 | Trois historiques de la même vente : `CommercialStockMovement`, `CommercialMonthlyStockItemSoldValueHistory`, `CommercialStockLedgerEntry` | `sale` + `commercialstock` | Écarts entre rapports (stock du mois, couches, BI) |
| V4 | Mobile : la création contrôle le stock commercial local et prend `stockItem.unitPrice` ; la **modification** recalcule au prix catalogue (`article.creditSalePrice`) et ajuste `article.stockQuantity` (catalogue) au lieu du stock du commercial | `distribution.service.ts` (`updateDistributionLocally`, `updateArticleStock`, `restoreArticleStock`) | Prix différent entre création et modification ; stock local faux après modification ; le serveur recalcule ensuite (sauf `mobileFinancialTermsLocked`) |
| V5 | Annulation, retour, rattrapage et vente comptant écrivent l'ancien stock mensuel | `SaleCancellationService`, `StockReturnService`, `RattrapageCreditService`, `CashSaleService.handleStockCommercialForCashSale` | Même divergence que V1, à chaque flux |

### 3.2 Vente comptant à la caisse

| # | Constat | Conséquence |
|---|---|---|
| C1 | Une vente comptant **exige un commercial rattaché au client** et passe par une demande de sortie à son nom. En pratique c'est le **commercial d'agence** (`Client.agencyCommercialUsername`), un commercial désigné pour porter le stock de la caisse afin de suivre ce qui s'y passe | Impossible de vendre à un client de passage ; la vente gonfle le stock « pris » du commercial d'agence (`quantityTaken` + `quantitySold`) alors qu'il n'a rien pris |
| C2 | **Double comptage de l'encaissement** : `CashSalesRegisterService.recordCashSaleReceipt` (caisse) **et** `recordInitialSaleRecovery` → `CreditCollectionEvent` → `DailyReportEventListener` ajoute le montant au « à verser » du commercial | Ne touche que le **commercial d'agence**, pas les commerciaux de terrain. La cible **abandonne le commercial d'agence** : la caisse est gérée indépendamment des commerciaux (§5.3) |
| C3 | Session de caisse **globale** (`findFirstByStatusOrderByOpenedAtDesc(OPEN)`) alors que la table porte `agency_id` et `cashier_username` ; ouverture **automatique** à la première vente | Deux caissiers ou deux agences partagent la même session ; pas de fond de caisse réel, écart de clôture non significatif |
| C4 | Droits caisse vérifiés **par nom de profil** (`user.is(CASHIER)…`) et `canSellAtCashRegister` **n'est appelé nulle part** ; `POST /api/v1/credits` (type `CASH`) sans `@PreAuthorize` | Toute personne qui peut saisir un crédit peut faire une vente comptant ; contraire à la règle « permissions `ROLE_*` uniquement » |
| C5 | Échec d'écriture caisse **avalé** (`log.warn`) | Vente encaissée sans trace en caisse |
| C6 | Un seul mode de paiement implicite (espèces) ; pas de ticket numéroté ; pas de remise en coffre / banque reliée aux versements | Mobile Money au comptoir non tracé ; rapprochement manuel avec la finance |
| C7 | Vente comptant non modifiable (bien) mais annulation possible seulement avant remise | Retour client après remise non géré |

### 3.3 Crédit, contrôles et recouvrement

| # | Constat | Conséquence |
|---|---|---|
| R1 | Pas de **plafond d'encours** par client (au-delà de l'unicité par objet et de l'adhésion) ni par commercial (stock + créances) | Risque concentré sur quelques commerciaux / clients ; aucun signal avant le retard |
| R2 | **Remises** non encadrées : la mise, l'acompte et le montant peuvent être verrouillés depuis le mobile (`mobileFinancialTermsLocked`) sans validation ni motif | Prix de vente réel invisible du gestionnaire |
| R3 | Retards : `getLateCredits` charge tous les crédits et filtre en Java ; pas de **balance âgée** (1–7, 8–30, 31–90, > 90 jours), pas de PAR30 | Lent quand le portefeuille grossit ; pas d'indicateur de risque standard |
| R4 | « Échéances » = date de fin prévue, pas un échéancier | Le commercial ne voit pas « ce qui est dû aujourd'hui » par client ; le retard d'échéance est recalculé à la volée |
| R5 | Indicateurs dénormalisés sur `credit` (`riskLevel`, `paymentRegularityScore`, `customerSegment`, `seasonPeriod`…) calculés par `CreditEnrichmentService` mais **non exploités** à l'écran | Coût de maintenance sans valeur ; à brancher ou supprimer |
| R6 | Annulation **en masse** seulement (outil d'administration) ; pas de demande d'annulation unitaire par le commercial avec validation | Le terrain contourne (vente laissée en place, rattrapage, dette) |
| R7 | Commande client : aucune réservation ; la vente échoue à la conversion si le commercial n'a pas le stock | Taux de transformation non mesuré ; commandes acceptées jamais servies |
| R8 | Ventes tontine comptées dans les indicateurs « ventes » sans distinction | Le gestionnaire ne sait pas ce qui vient du crédit, du comptant ou de la tontine |

### 3.4 Synchronisation mobile

| # | Constat | Conséquence |
|---|---|---|
| S1 | Idempotence par `reference` (bien) mais aucune **file de litiges** : une distribution refusée à la synchronisation (stock insuffisant côté serveur, client inactif, unicité) part dans `sync-errors` du téléphone | Le chef d'agence ne voit pas les ventes faites chez le client mais refusées par le serveur ; stock et créance faux |
| S2 | Le stock local n'a pas de **version** : après une sortie ou un retour validé au magasin, le téléphone peut vendre sur un instantané périmé | Ventes refusées a posteriori (S1) |
| S3 | Pas de **clôture de journée** sur le mobile (récapitulatif ventes / encaissements / à verser signé par le commercial) | Écarts découverts au versement |

### 3.5 Interface

- Formulaire unique `credit-add` pour crédit et comptant ; liste des ventes sans segmentation par type ; caisse rangée en Finance, commandes en Clients : le parcours « vendre » est éclaté sur trois modules.
- `features/credit/` encore en NgModule (règle `frontend-lazy-loading-migration`).
- Pas de pagination serveur `PageResponse` / `ely-paginator` sur les listes de ventes, retards, recouvrements.

---

## 4. Principes de la cible

1. **Une vente, un document typé.** `CREDIT` (magasin), `DISTRIBUTION` (stock du commercial), `CASH` (caisse), `TONTINE` (livraison). Le type décide du stock consommé et de la caisse qui encaisse ; il est visible partout (liste, indicateurs, filtres).
2. **Un seul stock par canal, un seul moteur.** Magasin → `WarehouseStockPort` (déjà fait). Commercial → `CommercialStockFacade.consume` (couches FIFO, prix selon `CREDIT_SALE_PRICE_SOURCE`, coût de couche sur la ligne). Plus aucune écriture dans `CommercialMonthlyStock` : il devient une **vue** (rapport mensuel calculé depuis le ledger du stock continu).
3. **Une seule caisse par encaissement.** Terrain → journée du commercial. Comptoir → session de caisse du caissier, par agence. Un encaissement n'alimente jamais les deux.
4. **Contrôles avant, pas après.** Plafonds (client, commercial), prix et remises vérifiés à la vente — y compris hors ligne, sur un instantané daté — et rejoués au serveur ; tout refus serveur devient un **litige** traité par une personne.
5. **Séparation des rôles.** Celui qui vend ne valide pas sa remise, son annulation ni sa clôture de caisse.
6. **Clôture journalière par agence.** Chaque jour : journées des commerciaux, sessions de caisse, litiges, demandes en attente. Une journée close interdit les saisies antidatées sans régularisation motivée (règle déjà posée pour le stock commercial).
7. **Pilotable.** Indicateurs de vente, de risque (balance âgée, PAR30), de recouvrement et de caisse ; points d'attention avec lien vers l'écran qui permet d'agir.
8. **Paginé côté serveur** (`PageResponse`, `ely-paginator`, état dans l'URL), comme le stock v2.
9. **En ligne et hors ligne.** Le commercial vend sur le mobile (hors ligne puis synchronisation, ou en ligne) **et sur le web avec son compte**. Les mêmes contrôles s'appliquent dans les deux cas : en ligne, le serveur décide tout de suite ; hors ligne, le téléphone contrôle sur un instantané et le serveur rejoue.
10. **L'ancien code est déprécié puis supprimé.** Voir la règle de transition en tête du plan : `@Deprecated(forRemoval = true)` dès que le remplaçant existe, suppression groupée au lot 7.
11. **La marge se calcule toujours sur le coût d'achat** (coût de couche FIFO de la ligne), quelle que soit la source du prix de vente.

---

## 5. Processus cibles

Abréviations : **COM** commercial, **CR** chef de recouvrement (`RECOVERY_MANAGER`), **CAI** caissier (`CASHIER`), **SEC** secrétaire, **GES** gestionnaire, **MAG / CM** magasinier / chef magasinier, **ADM** administrateur.

### 5.1 Vente à crédit depuis le magasin (web)

- **Étapes.** SEC ou GES saisit (client, articles, mise, acompte, objet) → `CREATED` ; contrôle automatique (plafond client, unicité par objet, remise) ; GES valide → `VALIDATED` (réservation magasin, nouveau) ; MAG remet (demande de sortie v2 « reçu par ») → `INPROGRESS` (sortie moteur, comme aujourd'hui).
- **Contrôles.** Plafond d'encours client selon l'adhésion (§5.2.1) ; mise et durée (§5.2.1) ; disponible de l'agence ; le saisisseur ne valide pas.
- **Indicateurs.** Crédits en attente de validation (âge), délai saisie → remise, montant moyen, marge (sur coût d'achat).

### 5.2 Distribution par le commercial (mobile et web, hors ligne et en ligne)

Le commercial vend depuis **son stock** (stock continu, activité CREDIT), sur le mobile ou sur le web avec son compte. Les deux canaux appellent le même service serveur ; seul le mobile peut travailler hors ligne.

- **Étapes (mobile hors ligne).** COM choisit le client (portefeuille actif) → panier depuis **Mon stock** → conditions (acompte, mise calculée, durée) → récapitulatif avec plafonds → signature / code de consentement → reçu → vente `PENDING_SYNC` en local, stock local décrémenté.
- **Étapes (mobile en ligne ou web).** Mêmes écrans ; la vente part immédiatement au serveur, qui accepte (crédit `INPROGRESS`) ou refuse avec le motif **avant** la remise de l'article au client. Le mobile en ligne écrit quand même d'abord en SQLite (local-first), puis synchronise tout de suite.
- **Étapes (serveur).** Contrôle et consommation FIFO du stock continu → crédit `INPROGRESS`. Rejeu idempotent par référence générée sur le poste. Un refus à la synchronisation d'une vente faite **hors ligne** crée un **litige** (`SYNC_REJECTED`, voir §5.2.3) ; la vente reste visible (non comptée) sur le téléphone avec l'état « Refusée ».
- **Contrôles (en ligne : immédiats ; hors ligne : sur instantané daté, rejoués au serveur).** Stock **disponible** du commercial = restant − retours en attente (version de l'instantané, §5.2.4), prix selon `CREDIT_SALE_PRICE_SOURCE` (le prix vient de la couche ou du catalogue ; le commercial ne le saisit pas), mise et durée (§5.2.1), plafond d'encours client selon l'adhésion et plafond du commercial (§5.2.2), unicité du crédit en cours par objet.
- **Indicateurs.** Ventes du jour (nombre, montant), litiges ouverts et âge, ventes non synchronisées depuis plus de 24 h, stock du commercial restant (valeur, jours de couverture).

#### 5.2.1 Mise et durée

- **La mise est calculée à partir du total de l'achat**, pas saisie librement : une vente à crédit se recouvre en **30 jours au plus**. Mise minimale = ⌈(total − acompte) ÷ 30⌉ (déjà la règle par défaut de `Credit` : `totalAmount / 30`, `remainingDaysCount` = 30). Le vendeur peut proposer une mise plus forte (durée plus courte), jamais plus faible.
- **Les mises sont dues chaque jour** : pas d'échéancier stocké (§5.6). Le retard d'échéance reste « mises payées < jours écoulés ».
- Une restructuration (`change-daily-stake`) qui dépasserait 30 jours est une exception validée par GES et tracée (règle déjà présente dans `Credit.changeDailyStake`).

#### 5.2.2 Plafonds

- **Client : selon l'adhésion** (`customer` : `AdhesionService.assertCreditAllowed`, `CreditCeilingPolicy`), même règle en ligne, hors ligne et à la caisse :

  | Adhésion (`AdhesionType`) | Objet du crédit (`CreditPurpose`) | Plafond actuel |
  |---|---|---|
  | `PERSONAL` | personnel | Montant fixe `app.credit.personal-ceiling` (35 000 F par défaut) |
  | `BUSINESS` | affaires | Solde de l'adhésion × coefficient `app.credit.dividend` (6 par défaut) |
  | `EVENT` | événement | Solde de l'adhésion × coefficient |

  Adhésion active obligatoire pour le type demandé ; un seul crédit en cours par objet. Quand l'autorisation à deux niveaux est éteinte, seul le crédit personnel est permis (contrôle historique `ENABLED_ACCOUNT_BALANCE_CONTROL`). Écart à traiter : ces valeurs sont des propriétés applicatives ; la cible les expose dans **Paramètres des ventes** (lecture, modification par ADM) et les embarque dans l'instantané mobile.
- **Commercial : configuration par commercial** (plafond d'encours de ses crédits en cours, facultatif). **Pas de seuil sur son stock** : une fois le stock remis, il le vend ; c'est le GES qui autorise (ou réduit) le stock qu'il demande (circuit des demandes de stock commercial déjà en place).

#### 5.2.3 Distribution par commande uniquement (paramètre)

Paramètre `SALE_DISTRIBUTION_ORDER_ONLY` (désactivé par défaut). Activé, le commercial **ne peut plus distribuer directement** : il crée une **commande** pour le client (§5.4) et sa vente naît de la **livraison** de cette commande (`READY → SOLD`). Le bouton « Nouvelle distribution » est masqué sur le mobile et le web ; le serveur refuse une distribution sans commande d'origine (motif typé). L'instantané mobile porte la valeur du paramètre.

#### 5.2.4 Retours en attente et litiges de synchronisation

**Retours en attente : réservés dès la demande.** Le commercial est à l'origine de ses demandes de retour. Dès qu'il crée une demande (`CommercialStockReturnStatus.CREATED`, puis `INSPECTED`), les quantités demandées sont **réservées** dans son stock : elles ne sont plus vendables, ni sur le téléphone (y compris hors ligne, l'instantané porte les retours en attente) ni au serveur. Disponible à la vente = restant − retours en attente.

- **Il veut finalement vendre ces articles** : il doit d'abord **annuler sa demande de retour**, ce qui n'est possible que tant qu'elle n'est pas validée (`CREATED` ou `INSPECTED` → `CANCELLED`, réservation libérée). L'annulation se fait en ligne (le magasin doit le savoir avant de contrôler la marchandise) ; hors ligne, la demande reste réservée.
- **La demande est refusée** (`REFUSED`) : la réservation est libérée, les articles redeviennent vendables à la prochaine synchronisation.
- **La demande est validée** : les articles sortent de son stock. Si une vente arrive ensuite sur ces articles (téléphone non synchronisé, contournement), le serveur **refuse l'enregistrement de la vente pour motif « stock manquant »**.

Écart avec l'existant : aujourd'hui une demande de retour ne réserve rien dans le stock du commercial ; la réservation et l'annulation par le commercial sont à ajouter au module `commercialstock` (lot 1).

**Exemple de litige qui subsiste.** Le matin, le commercial A synchronise : 3 réchauds disponibles. À 10 h, il part en zone sans réseau. À 11 h, le GES enregistre un **inventaire du stock commercial** de A qui constate 1 réchaud manquant : côté serveur, A n'en a plus que 2. À 14 h, hors ligne, A vend 3 réchauds. Le soir, à la synchronisation, le serveur refuse la vente pour **stock manquant**. Aujourd'hui, ce refus reste dans les `sync-errors` du téléphone et personne ne le voit : le client a la marchandise, la créance n'existe pas, le stock est faux.

Avec le litige, le refus est enregistré au serveur (vente complète, motif « stock manquant : 2 disponibles, 3 vendus »), visible du GES dans « À traiter » ; il décide : accepter avec correction (régularisation du stock du commercial et création du crédit), refuser (récupération de la marchandise) ou contacter le commercial. Autres causes du même type : client désactivé entre-temps, crédit déjà en cours pour le même objet (vendu par un autre commercial), plafond d'adhésion dépassé après un autre crédit, journée déjà clôturée. Le cas n'existe que pour les ventes **hors ligne** : en ligne, le refus est immédiat.

### 5.3 Vente comptant à la caisse

- **Qui.** CAI, ou SEC / GES qui détient la permission caisse (`ROLE_CASH_REGISTER_SALE` pour vendre, `ROLE_CASH_REGISTER_MANAGE` pour ouvrir / clôturer sa session). La caisse est **indépendante des commerciaux** : le commercial d'agence est abandonné, une vente comptant au comptoir ne compte ni dans le stock ni dans les objectifs ni dans le « à verser » d'un commercial ; elle compte dans les **ventes de la caisse**.
- **Étapes.** CAI ouvre **sa** session (agence, fond de caisse compté) → point de vente : client (fiche ou **client comptoir**, fiche générique par agence, nom et téléphone facultatifs), articles du **stock magasin de l'agence** (prix magasin, conditionnements, prix gros), mode(s) de paiement → encaissement → ticket numéroté → `PAID_AWAITING_DELIVERY` (réservation `CASH_SALE`) → MAG remet au client (bon de remise) → `SETTLED` (sortie moteur). Plus de demande de sortie au nom d'un commercial ni de passage par son stock.
- **Remise caisse (seul canal où une remise existe).** Permission spéciale `ROLE_CASH_SALE_DISCOUNT`, accordée nominativement. Règles pour que les rapports restent exacts :
  - la remise est **saisie à la ligne** (montant ou pourcentage converti en montant) ou au ticket puis **répartie au prorata sur les lignes**, arrondie au franc, le reste d'arrondi sur la dernière ligne : chaque ligne porte `prix catalogue`, `remise`, `prix net` ;
  - **motif obligatoire** (liste paramétrable + commentaire), auteur et horodatage tracés ; plafond paramétrable (`CASH_SALE_DISCOUNT_MAX_PERCENT`) au-delà duquel la vente est refusée ;
  - **prix net ≥ coût d'achat** de la couche par défaut ; vendre à perte exige un paramètre explicite et reste signalé ;
  - **chiffre d'affaires = prix nets** (ce qui est encaissé) ; la remise est un indicateur à part (« remises accordées », brut − net), jamais une dépense ni un encaissement ;
  - **marge = prix net − coût d'achat** ; la remise réduit la marge, pas le coût ;
  - encaissement attendu de la session = Σ prix nets : le Z de caisse et l'écart de caisse se calculent sur le net, avec une ligne « dont remises » ;
  - en cas d'échange ou d'annulation, l'avoir et le complément se calculent sur le **prix net payé**, jamais sur le catalogue ;
  - rapports concernés : Z de caisse, clôture du jour, tableau de bord, BI, ventes par caissier (remises par caissier et par motif).
- **Modes de paiement.** Espèces, **Flooz**, **Mixx by Yas** (référence de transaction obligatoire). Le **paiement mixte** (plusieurs modes sur un ticket) est autorisé si le paramètre `CASH_SALE_MIXED_PAYMENT` est activé ; la liste des modes actifs est paramétrable.
- **Clôture de session.** Billetage, Flooz et Mixx by Yas rapprochés, écart motivé, remise au coffre ou versement → **Z de caisse** (PDF) ; validation par GES si écart > seuil.
- **Contrôles.** Session ouverte obligatoire (plus d'ouverture automatique) ; une session par caissier et par agence ; `@PreAuthorize(ROLE_CASH_REGISTER_SALE)` ; aucune écriture dans la journée d'un commercial (correction C2) ; échec d'écriture caisse = échec de la vente (correction C5) ; pas de commission ni d'objectif commercial sur une vente caisse.
- **Vente comptant sur le terrain.** Un commercial peut vendre comptant depuis son stock : c'est une **distribution soldée immédiatement** (§5.2), encaissée dans sa journée, comptée dans ses objectifs ; jamais une vente caisse.
- **Indicateurs.** Chiffre du jour par mode de paiement, panier moyen, ventes payées non remises (âge), écarts de caisse.

### 5.4 Commandes clients (déplacées dans Ventes)

- **Étapes.** Client (espace client) ou COM (mobile ou web) crée → `PENDING` ; GES accepte → `ACCEPTED` ; marchandise disponible chez le commercial → `READY` (nouveau) ; livraison = vente → `SOLD` (distribution) ; refus / annulation motivés.
- **Réservation paramétrable** (`ORDER_STOCK_RESERVATION` : `NONE` par défaut, `WAREHOUSE`, `COMMERCIAL`). Le commercial **n'a pas besoin d'avoir le stock** pour prendre une commande : il peut faire sa demande de stock ensuite (bouton « Demander le stock » depuis la commande, qui crée la demande de stock commercial liée). Avec `WAREHOUSE`, l'acceptation réserve au magasin de l'agence ; avec `COMMERCIAL`, elle réserve dans le stock du commercial s'il l'a.
- Avec `SALE_DISTRIBUTION_ORDER_ONLY` (§5.2.3), la commande devient le seul chemin de vente du commercial.
- **Indicateurs.** Taux de transformation, délai acceptation → vente, commandes acceptées non servies (âge), commandes en attente de stock.

### 5.5 Annulations, retours et remises

| Cas | Qui demande | Qui valide | Effet |
|---|---|---|---|
| **Annulation** d'une vente sans encaissement (erreur de saisie, client absent) | COM (mobile) ou SEC | GES | Vente `CANCELLED`, stock restauré dans la **couche d'origine** (`CommercialStockFacade` restauration idempotente) ou au magasin |
| **Retour client** après encaissement (article défectueux) | COM ou CAI | GES | **Pas de remboursement.** **Échange** seulement, si le paramètre `SALE_CUSTOMER_EXCHANGE` est activé : article rendu en quarantaine via le retour contrôlé v2, article de remplacement sorti du même stock, écart de prix réglé (complément) ; sinon le retour est refusé |
| **Remise** (prix de vente inférieur au prix catalogue) | CAI / SEC / GES avec `ROLE_CASH_SALE_DISCOUNT` | Aucune validation a posteriori (la permission vaut autorisation, plafond paramétré) | **Caisse uniquement**, règles §5.3. Aucune remise côté commercial : son prix vient de la couche ou du catalogue |
| **Annulation en masse** (outil existant) | GES / ADM | ADM | Conservée, réservée aux régularisations de fin de mois |

**Fusion de crédits : supprimée.** Fonctionnalité de l'époque où le stock mensuel du commercial n'existait pas (crédits de type commercial fusionnés pour faire son stock). Plus utilisée : retrait au lot 1 du modal `credit-merge-modal`, de `README-CREDIT-MERGE.md`, des appels `mergeCredits` / `mergeable` du frontend, de `MergeCreditDto`, et des branches `MERGED` (`CreditArticlesRepository`, `CreditArticleUnitPricePolicy`). La valeur `CreditStatus.MERGED` est dépréciée tant qu'il reste des lignes historiques, puis retirée au lot 7 après vérification des données.

### 5.6 Recouvrement et retards

- **Mises dues chaque jour, pas d'échéancier.** La fonctionnalité « Échéances » est conservée pour son vrai usage : lister les crédits **qui doivent se clôturer** sur une période (fin prévue aujourd'hui, cette semaine, période choisie), en SQL paginé.
- **Balance âgée** (SQL, paginée) : à jour, 1–7 j, 8–30 j, 31–90 j, > 90 j (tranches validées), par commercial, localité, chef de recouvrement ; **PAR30** (encours en retard > 30 j ÷ encours total), cible ≤ 5 %.
- **Actions.** Relance (appel, visite) avec **promesse de paiement** datée (**nouvelle fonctionnalité** : rien n'est noté aujourd'hui), réaffectation (relais de portefeuille existant), restructuration de mise (`change-daily-stake`, avec validation GES et historique), passage en contentieux / dette (`DebtService`), contrôle terrain (`carnet`).
- **Rôles.** CR pilote son plan terrain ; GES décide restructuration et passage en perte.
- **Indicateurs.** Taux de recouvrement du jour (encaissé ÷ mises attendues), PAR30, promesses tenues, retards entrants / sortants de la semaine, écarts de carnet.

### 5.7 Clôture journalière des ventes

- **Par agence, chaque soir**, avant l'**heure limite paramétrable** (`SALE_DAY_CLOSE_TIME`, **21 h** par défaut), par SEC (avec `ROLE_SALE_DAY_CLOSE`), GES ou ADM : liste de contrôle — journées des commerciaux versées, sessions de caisse closes, ventes payées non remises, litiges de synchronisation ouverts, demandes d'annulation / remise en attente, ventes non synchronisées.
- **Effet.** Journée `CLOSED` : ventes et encaissements de la date figés ; une saisie tardive devient une **régularisation** datée du jour avec référence (permission dédiée), comme les ventes oubliées du stock continu.
- **Rapport.** PDF « Clôture des ventes du jour » (ventes par type, encaissements par canal, écarts).
- **Chiffre d'affaires marchandises du jour.** Les ventes tontine restent dans le module Tontine (pas dans la liste des ventes), mais la clôture et le tableau de bord affichent **tout ce qui est sorti comme marchandise dans la journée**, quel que soit le canal : caisse, distribution / crédit, tontine. C'est le chiffre d'affaires que le métier demande.

---

## 6. Rôles et droits

| Action | COM | CR | CAI | SEC | GES | ADM |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Distribuer sur son stock (mobile hors ligne / en ligne, web) | ✓ | | | | | |
| Créer une commande client | ✓ | | | ✓ | ✓ | ✓ |
| Accepter une commande, autoriser une demande de stock | | | | | ✓ | ✓ |
| Saisir un crédit magasin | | | | ✓ | ✓ | ✓ |
| Valider un crédit magasin | | | | | ✓ | ✓ |
| Vendre en caisse | | | ✓ | ✓ (perm.) | ✓ | ✓ |
| Ouvrir / clôturer sa session de caisse | | | ✓ | ✓ (perm. caissier) | ✓ | ✓ |
| Valider un écart de caisse | | | | | ✓ | ✓ |
| Accorder une remise à la caisse | | | ✓ (perm.) | ✓ (perm.) | ✓ (perm.) | ✓ |
| Demander une annulation / un échange client | ✓ | | ✓ | ✓ | ✓ | |
| Approuver une annulation / un échange client | | | | | ✓ | ✓ |
| Traiter un litige de synchronisation | | | | | ✓ | ✓ |
| Restructurer une mise | | ✓ (demande) | | | ✓ | ✓ |
| Enregistrer relance / promesse | ✓ | ✓ | | | ✓ | |
| Clôturer la journée des ventes | | | | ✓ (perm.) | ✓ | ✓ |
| Rouvrir une journée | | | | | | ✓ |

« perm. » : seulement si la permission est accordée à l'utilisateur (le droit suit la permission, jamais le nom du profil). Le SEC ouvre / clôture sa session de caisse s'il a le rôle caissier (`ROLE_CASH_REGISTER_MANAGE`) et clôture la journée des ventes s'il a `ROLE_SALE_DAY_CLOSE`.

Permissions proposées (contrôlées par `@PreAuthorize`, jamais par nom de profil) : `ROLE_CASH_SALE_DISCOUNT` (remise caisse), `ROLE_SALE_CANCEL_REQUEST`, `ROLE_SALE_CANCEL_APPROVE`, `ROLE_SALE_SYNC_DISPUTE`, `ROLE_SALE_DAY_CLOSE`, `ROLE_SALE_DAY_REOPEN`, `ROLE_SALE_SETTINGS`, `ROLE_RECOVERY_PROMISE`. Existantes conservées : `ROLE_CASH_REGISTER_SALE`, `ROLE_CASH_REGISTER_MANAGE`, `ROLE_VALIDATE_CREDIT`, `ROLE_CANCEL_RECOVERY`, `ROLE_ASSIGN_CREDIT_COLLECTOR`, `ROLE_KPI_FINANCIER_*`. `CashSalesRegisterService.canSellAtCashRegister / canManageCashRegister` sont remplacés par des `@PreAuthorize`.

---

## 7. Pilotage : tableau de bord et indicateurs

Tableau de bord du module (maquette `01`), adapté au profil (GES, CR, CAI) et à l'agence.

| Indicateur | Définition | Cible / alerte (à confirmer) |
|---|---|---|
| Ventes de la période | Montant et nombre par type (crédit, distribution, comptant caisse) | Tendance vs période précédente |
| Chiffre d'affaires marchandises | Tout ce qui est sorti comme marchandise sur la période, tous canaux : caisse, crédit / distribution, **tontine** (lu depuis le module Tontine) | — |
| Marge brute | Σ (prix − coût d'achat de la couche FIFO) | — |
| Encours | Σ reste dû des crédits en cours | — |
| PAR30 | Encours en retard > 30 j ÷ encours | ≤ 5 % |
| Balance âgée | Encours par tranche de retard | Tranche > 90 j en rouge |
| Taux de recouvrement du jour | Encaissé ÷ mises attendues | ≥ 90 % |
| Promesses tenues | Promesses honorées ÷ promesses échues | — |
| Caisse | Chiffre du jour par mode, sessions ouvertes, écarts | Écart ≠ 0 en orange |
| Ventes payées non remises | Ventes comptant `PAID_AWAITING_DELIVERY` | Âge > 24 h en orange |
| Litiges de synchronisation | Ouverts, âge, montant | Âge > 48 h en rouge |
| Remises caisse | Σ (brut − net) ÷ ventes caisse brutes, par caissier et par motif | ≤ plafond paramétré |
| Commandes | Taux de transformation, acceptées non servies, en attente de stock | — |
| Clôture | Journée du jour close avant l'heure limite ? Journée précédente close ? | Non close à l'heure limite (21 h par défaut) en orange, veille non close en rouge |

Points d'attention (`ely-attention-list`) du plus urgent au moins urgent, chacun avec un lien d'action.

---

## 8. Écrans et maquettes

Maquettes dans `docs/maquettes/vente/` (après validation), sur le modèle de `docs/maquettes/stock/` : pages HTML autonomes, navigation 3 colonnes construite par un `assets/shell.js`, feuille `assets/vente.css` aux noms des tokens `--ely-*`, charte marine `#0a2472` (skill PDF Elykia), langage « rapport v2 » (Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle), composants `shared/ui` (`ely-page-header`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel`, `ely-pill`, `ely-segmented`, `ely-empty-state`, `ely-paginator`), bandeau « Maquette — simuler le profil » (`?profil=GES|CR|CAI|SEC`). Jamais « domaine » : « module » et « fonctionnalités ». Chiffres fictifs.

### 8.1 Menu du module Ventes & Recouvrement (colonne de droite)

| Section | Fonctionnalité | Route proposée | Profils |
|---|---|---|---|
| — | Vue d'ensemble | `/ventes` | tous |
| Ventes | Liste des ventes (tous types) | `/ventes/liste` (remplace `/credit/list`) | SEC, GES, CR |
| | Nouvelle vente à crédit | `/ventes/nouvelle` | SEC, GES |
| | Commandes | `/ventes/commandes` (déplacé depuis Clients, lien conservé) | SEC, GES |
| | Articles vendus | `/credit/articles-vendus` | GES |
| Caisse | Point de vente | `/ventes/caisse` | CAI, SEC, GES |
| | Sessions de caisse | `/ventes/caisse/sessions` | CAI, GES |
| À traiter | File de travail (annulations, échanges, litiges) | `/ventes/a-traiter` | GES |
| Recouvrement | Portefeuille et balance âgée | `/ventes/portefeuille` | GES, CR |
| | Retards | `/credit/late` (refondu) | GES, CR |
| | Recouvrements | `/credit/recouvrements` | GES, CR |
| | Écarts de carnet, Dettes, Transfert ventes, Ancien portefeuille | routes actuelles | inchangés |
| Contrôle | Clôture du jour | `/ventes/cloture` | SEC (perm.), GES, ADM |
| Réglages | Paramètres des ventes | `/ventes/parametres` | GES, ADM |

« Rattrapages » rejoint la régularisation du stock commercial (module Stock, déjà refondu). « Annulation ventes » (en masse) devient l'écran `/sales/bulk-cancel` (outil d'administration).

**Fait (2026-11-30).** `features/credit` et `features/orders` ne sont plus migrés mais remplacés : écrans reconstruits dans `features/sale` (`/sales/new`, `/sales/orders`, `/sales/closing`, `/sales/recoveries`, `/sales/sold-articles`, `/sales/transfers`, `/sales/former-portfolio`, `/sales/bulk-cancel`, restructuration de mise sur la fiche), anciennes routes redirigées, les deux dossiers dépréciés et supprimés au lot 7. La saisie « crédit magasin » distincte n'existe pas dans l'usage réel : la vente à crédit web est une vente du commercial du client sur son stock (contrat v2).

### 8.2 Maquettes web

| Fichier | Écran | Objectif et contenu |
|---|---|---|
| `index.html` | Sommaire | Liens, légende des profils |
| `01-tableau-de-bord.html` | Vue d'ensemble | Indicateurs §7 par profil (GES / CR / CAI), points d'attention, ventes par type, balance âgée mini |
| `02-ventes.html` | Liste des ventes | `ely-segmented` par type, filtres (état, commercial, période, agence), totaux `/summary`, paginée ; panneau latéral de la vente sélectionnée |
| `03-fiche-vente.html` | Fiche d'une vente | En-tête (type, état, client, commercial), onglets : articles (prix, coût de couche, marge), paiements (timeline), échéancier attendu vs payé, historique (commerciaux, mises, remises, contrôles terrain, carnet), actions (annuler, restructurer, transférer) |
| `04-nouvelle-vente.html` | Saisie d'un crédit magasin | Client avec encours et plafond, articles du stock de l'agence, conditions, contrôles en direct (plafond, remise), circuit de validation |
| `05-caisse.html` | Point de vente | Session ouverte (bandeau), client fiche / comptoir, recherche article (disponible magasin, conditionnements, prix gros), panier, remise, paiement multi-mode, ticket |
| `06-sessions-caisse.html` | Sessions et Z de caisse | Ouverture (fond compté), session en cours, clôture avec billetage et Mobile Money, écart motivé, historique paginé, ventes payées non remises |
| `07-commandes.html` | Commandes clients | Pipeline `En attente → Acceptée → Prête → Vendue`, réservation, délais, transformation |
| `08-a-traiter.html` | File de travail | Onglets : annulations / échanges clients, litiges de synchronisation (motif, téléphone, action : accepter avec correction, refuser, contacter) |
| `09-portefeuille.html` | Portefeuille et balance âgée | Balance par tranche × commercial / localité / chef de recouvrement, PAR30, tendance, détail cliquable |
| `10-retards.html` | Retards et relances | Liste paginée par tranche, dernière relance, promesse en cours, actions (relancer, promesse, restructurer, contentieux, contrôle terrain) |
| `11-cloture.html` | Clôture du jour | Liste de contrôle par agence (§5.7), écarts, bouton clôturer, PDF |
| `12-parametres.html` | Paramètres des ventes | Prix des distributions (`CREDIT_SALE_PRICE_SOURCE` : `LAYER_FIFO` figé / `CURRENT_CATALOG` courant), distribution par commande uniquement (`SALE_DISTRIBUTION_ORDER_ONLY`), réservation des commandes (`ORDER_STOCK_RESERVATION`), plafonds par adhésion (personnel, coefficient business / événement) et plafond par commercial, modes de paiement caisse (espèces, Flooz, Mixx by Yas) et paiement mixte, échange client (`SALE_CUSTOMER_EXCHANGE`), reçus (`SHOW_RECEIPT_UNIT_PRICE`, prix comptant), seuils d'écart de caisse, heure limite de clôture (21 h) |

| `13-distribution.html` | Suivi de la distribution (côté gestionnaire) | Par commercial : stock sorti restant (valeur, couverture), ventes du jour et de la période, prix appliqués (source `CREDIT_SALE_PRICE_SOURCE`, écarts au catalogue), remises, ventes non synchronisées depuis plus de 24 h, litiges ouverts ; panneau du commercial avec ses dernières distributions et l'écart stock mensuel ↔ stock continu pendant la transition |

### 8.3 Mobile : pas de maquette dans ce livrable

Les maquettes de ce livrable sont **uniquement web**. La distribution mobile reste dans l'analyse (§2.4, §3.4, §5.2) et dans les écarts backend (§9). **Pas de compatibilité avec l'ancienne application** : la mise en production démarre une nouvelle année avec une nouvelle version, aucune ancienne version ne doit fonctionner (contrôle de version au login) ; `PATCH /api/v1/credits/distribute-articles` n'a pas à être conservé. L'alignement des écrans mobiles (accueil ventes, nouvelle distribution, récapitulatif et reçu, ventes refusées, fin de journée) est une **étape ultérieure** (§10, lot 8), à traiter après la validation des écrans web.

---

## 9. Écarts avec le backend

### 9.1 API

| Besoin | Existant | Écart |
|---|---|---|
| Liste des ventes typée, paginée | `POST /api/v1/credits/fetch` (Pageable), `list-summary` | `GET /api/v2/sales?type=&status=&…` + `/summary` (`PageResponse`, tri en liste blanche) |
| Distribution sur stock continu | `PATCH /api/v1/credits/distribute-articles` | **Nouveau contrat** `POST /api/v2/sales/distributions` (mobile et web, en ligne ou en rejeu), sur `CommercialStockFacade.consume`, motif de refus typé, version d'instantané, commande d'origine. L'ancien point d'entrée est déprécié puis supprimé (aucune ancienne version en production) |
| Litiges de synchro | — | `GET/POST /api/v2/sales/sync-disputes` (création serveur sur refus, décision) |
| Point de vente | `POST /api/v1/credits` (type `CASH`) | `POST /api/v2/cash-sales` (`@PreAuthorize`), client comptoir, paiements multiples |
| Sessions de caisse | `/api/v1/cash-sales-register/{current,open,close,report}` | Par caissier et agence ; billetage ; validation d'écart ; Z PDF |
| Annulations, échanges clients | `cancel-cash`, annulation en masse | `/api/v2/sales/{id}/cancel-requests`, `/customer-exchanges` + décisions. Remise caisse portée par la ligne de `POST /api/v2/cash-sales` (pas de demande séparée) |
| Balance âgée, retards | `/api/v1/credits/late*` (mémoire) | `GET /api/v2/sales/portfolio/aging` (SQL), `/late` paginé |
| Promesses de paiement | — | `/api/v2/sales/{id}/promises` |
| Commandes | `/api/v1/orders` (module Clients) | `/api/v2/sales/orders` : `READY`, réservation selon `ORDER_STOCK_RESERVATION`, « Demander le stock » lié, livraison = distribution |
| Échéances (crédits à clôturer sur une période) | `CreditEcheanceService` (mémoire) | `GET /api/v2/sales/closing?from=&to=` (SQL, paginé) |
| Fusion de crédits | `MergeCreditDto`, appels frontend `merge` / `mergeable` | Supprimée |
| Clôture du jour | — | `GET /api/v2/sales/day-closures/{agency}/{date}` (contrôles) + `POST …/close` |
| Tableau de bord | `/api/v1/ventes/dashboard` | Indicateurs §7, ventilation par type |

### 9.2 Services

- **Dépréciation systématique.** Chaque classe, méthode, point d'entrée ou écran remplacé ci-dessous est annoté `@Deprecated(forRemoval = true)` (Javadoc `@deprecated` avec le remplaçant) dans la PR qui livre le remplaçant, puis supprimé au lot 7. Liste suivie dans le changelog de chaque lot.
- `CreditSaleService.distributeArticlesV2`, `CashSaleService`, `SaleCancellationService`, `StockReturnService`, `RattrapageCreditService` : remplacer les écritures `CommercialMonthlyStock*` par `CommercialStockFacade` ; `CommercialMonthlyStock` devient une projection en lecture (puis disparaît, comme `Articles.stockQuantity` pour le magasin).
- Commercial d'agence (`Client.agencyCommercialUsername` / `agencyCollector` pour la caisse) : déprécié ; la caisse ne s'appuie plus sur aucun commercial.
- Mise : calcul serveur ⌈(total − acompte) ÷ 30⌉ minimum, refus d'une mise plus faible ; `mobileFinancialTermsLocked` déprécié.
- Plafonds : `AdhesionCreditPort.assertCreditAllowed` appelé par **tous** les canaux (magasin, distribution mobile / web, caisse si vente à crédit, commande) ; plafond par commercial dans une nouvelle table de configuration.
- `CashSaleService` : supprimer `createValidatedCashSaleRequest` et `handleStockCommercialForCashSale` ; sortie par demande de remise magasin v2 liée à la vente ; `recordInitialSaleRecovery` ne publie plus d'événement vers le rapport du commercial (C2) ; caisse obligatoire et transactionnelle (C5).
- `CashSalesRegisterService` : session par `(agency_id, cashier_username)`, plus d'ouverture automatique, modes de paiement.
- `CreditLateService` : requêtes SQL paginées ; balance âgée calculée en base.
- `CreditEnrichmentService` : règle décidée (§13 q. 16) — exploiter ce qui sert au pilotage (`riskLevel` calculé depuis la balance âgée, `paymentRegularityScore` depuis les mises payées / attendues, affichés dans la fiche et la liste), déprécier puis supprimer au lot 7 les autres colonnes jugées non pertinentes (`customerSegment`, `seasonPeriod`…). Inventaire colonne par colonne au lot 3.
- Mobile : voir §10.

### 9.3 Migrations Flyway proposées

Dernière migration sur `migration-develop` : `V078` ; `V079`–`V080` sont réservées au Lot 7 du stock ; `V052`–`V061` à `main`. La refonte Vente commence donc à **`V081`** :

| Migration | Contenu |
|---|---|
| `V081__sale_type_and_cash_register_scope.sql` | `credit.sale_channel` (`STORE`, `DISTRIBUTION`, `CASH_DESK`, `TONTINE`), contrainte d'unicité de session ouverte par `(agency_id, cashier_username)`, table `cash_register_payment` (mode `CASH` / `FLOOZ` / `MIXX_BY_YAS`, montant, référence de transaction), client comptoir par agence, `commercial_sale_limit` (plafond par commercial), paramètres `SALE_DISTRIBUTION_ORDER_ONLY`, `ORDER_STOCK_RESERVATION`, `CASH_SALE_MIXED_PAYMENT`, `SALE_CUSTOMER_EXCHANGE` |
| `V082__sale_requests.sql` | `sale_cancel_request`, `sale_customer_exchange` (+ lignes), statuts et auteurs ; colonnes de remise sur la ligne de vente (`catalog_unit_price`, `discount_amount`, `discount_reason`, `discount_by`) |
| `V083__sale_sync_disputes.sql` | `sale_sync_dispute` (référence mobile, commercial, charge utile, motif, décision) |
| `V084__recovery_promises_and_aging.sql` | `recovery_promise`, index de la balance âgée |
| `V085__sale_day_closure.sql` | `sale_day_closure` (agence, date, statut, contrôles, auteur), paramètres (`SALE_DAY_CLOSE_TIME` = 21:00, seuils), permissions `ROLE_SALE_*` |

Chaque DDL met à jour `backend/src/main/resources/ai/schema-catalog.json`.

---

## 10. Mobile (étape ultérieure)

> Hors du livrable de maquettes actuel (web uniquement). À reprendre après la validation des écrans web. Pas de compatibilité ascendante à garder : en production, seule la nouvelle version de l'application fonctionne (nouvelle année, contrôle de version APK au login).

- **Hors ligne et en ligne.** Les deux cas sont gérés : hors ligne, vente locale puis rejeu (litige si refus) ; en ligne, synchronisation immédiate et refus affiché avant la remise.
- **Distribution par commande uniquement.** Si `SALE_DISTRIBUTION_ORDER_ONLY` est actif (instantané), « Nouvelle distribution » est masqué ; la vente se fait par livraison d'une commande.
- **Mise calculée** depuis le total (30 jours maximum) ; plafond d'adhésion du client et plafond du commercial dans l'instantané.
- **Vente comptant terrain** = distribution soldée immédiatement.

- **Distribution.** Prix lu sur la couche (plus de recalcul au prix catalogue en modification) ; modification et suppression ajustent le **stock du commercial** (pas `article.stockQuantity`) ; référence d'opération générée sur le téléphone (idempotence) ; instantané de stock et de plafonds **versionné et daté** ; état `Refusée` avec motif reçu du serveur.
- **Fin de journée.** Récapitulatif signé avant versement (m5).
- **Local-first conservé** : toute vente s'écrit d'abord en SQLite ; l'API n'est utilisée qu'à la synchronisation (règle `mobile-local-first-architecture`), filtre `commercialUsername`.
- Montée de schéma SQLite + version dans `package.json`, `environment.ts`, `environment.prod.ts` (règle `mobile-version-bump`).

---

## 11. Mise en œuvre par lots

| Lot | Contenu | Dépend de | Priorité |
|---|---|---|---|
| **1. Un seul stock, une seule caisse** | Vente / annulation / retour / rattrapage sur `CommercialStockFacade` ; nouveau contrat de distribution v2 (mobile et web, en ligne / hors ligne) ; `CREDIT_SALE_PRICE_SOURCE` appliqué, marge sur coût d'achat ; mise calculée (30 jours max) ; plafonds par adhésion sur tous les canaux + plafond par commercial ; `SALE_DISTRIBUTION_ORDER_ONLY` ; réservation des retours en attente dans le stock du commercial et annulation de la demande par le commercial ; caisse : correction du double comptage (C2), abandon du commercial d'agence, sessions par caissier et agence, `@PreAuthorize`, écriture caisse transactionnelle ; **suppression de la fusion de crédits** ; **`@Deprecated(forRemoval = true)` sur tout l'ancien code remplacé** ; script de contrôle stock mensuel ↔ stock continu | Stock v2 (fait) | **Avant janvier 2027** |
| **2. Point de vente** | Vente comptant sans commercial, client comptoir, espèces / Flooz / Mixx by Yas, paiement mixte paramétrable, remise magasin directe, Z de caisse (`V081`) | 1 | **Avant janvier 2027** |
| **3. Liste, fiche et pilotage** | `/api/v2/sales` paginé, fiche vente, tableau de bord, migration `features/credit` en standalone, navigation §8.1 | 1 | Haute |
| **4. Commandes, demandes et litiges** | Commandes déplacées dans Ventes (`READY`, réservation paramétrable, demande de stock liée) ; annulations, échanges clients, litiges de synchro côté serveur et écran web (`V082`, `V083`) | 1 | Haute |
| **5. Recouvrement** | Balance âgée SQL, PAR30, échéances (crédits à clôturer) en SQL, relances, promesses (`V084`) | 3 | Moyenne |
| **6. Clôture** | Clôture du jour (21 h par défaut, SEC / GES / ADM), chiffre d'affaires marchandises tous canaux, régularisations (`V085`) ; fin de journée mobile au lot 8 | 2, 4 | Moyenne |
| **7. Nettoyage (itération de suppression)** | Suppression en bloc de **tout ce qui a été marqué `@Deprecated(forRemoval = true)`** : écritures et tables du stock mensuel, ancien contrat `distribute-articles`, commercial d'agence, `CreditStatus.MERGED`, colonnes `credit` non retenues, écrans hérités | Production stable sur le nouveau code | Après production |
| **8. Alignement mobile** | Maquettes puis écrans mobiles (§10) : prix de couche, ajustement du stock du commercial, état « Refusée » avec motif, fin de journée ; montée SQLite et version | 1, 4 | Après les écrans web |

Chaque lot : changelog par composant, guide utilisateur + index RAG, `schema-catalog.json`, memory-bank, tests (unitaires + intégration Testcontainers sur vente, annulation, caisse).

---

## 12. Reprise des données et risques

| Risque | Parade |
|---|---|
| Stock mensuel et stock continu déjà divergents | Script de contrôle (lecture seule) par commercial et article avant bascule ; réalignement par inventaire du stock commercial (retour / recomptage) plutôt que par script |
| « À verser » du **commercial d'agence** gonflé par les ventes comptant passées (C2) ; les commerciaux de terrain ne sont pas touchés | Le mécanisme disparaît avec le commercial d'agence (caisse indépendante) ; l'historique n'est pas corrigé, sauf décision du GES |
| Téléphones en circulation sur l'ancien contrat | Aucun : la production démarre une nouvelle année avec la nouvelle version ; contrôle de version APK au login, ancienne version refusée |
| Ancien code laissé en place trop longtemps | Tout est marqué `@Deprecated(forRemoval = true)` dès son remplacement ; le lot 7 est planifié dès la mise en production |
| Ventes antérieures sans coût de couche | Coût = PMP du mois d'origine, marqué « estimé » |
| Charge de validation (remises, annulations) | Seuils paramétrables ; approbation groupée dans « À traiter » |

---

## 13. Réponses métier (2026-11-30)

| # | Question | Décision | Où dans le plan |
|---|---|---|---|
| 1 | Vente comptant et commercial | Une vente comptant faite à la caisse ne compte pas dans les objectifs du commercial, mais dans les **ventes de la caisse** | §5.3 |
| 2 | Client comptoir | **Oui**, pour les ventes comptant | §5.3 |
| 3 | Modes de paiement | Espèces, **Flooz**, **Mixx by Yas** ; paiement mixte **paramétrable** | §5.3 |
| 4 | Caisse dans le menu | Dans **Ventes** | §8.1 |
| 5 | Plafonds | Client : **selon l'adhésion** (politique `CreditCeilingPolicy` existante). Commercial : **configuration par commercial** | §5.2.2 |
| 6 | Remises | Commercial : **pas de seuil sur son stock** une fois remis ; le GES autorise le stock demandé. Remise (baisse du prix de vente) : **caisse uniquement**, permission spéciale `ROLE_CASH_SALE_DISCOUNT`, règles de calcul pour des rapports exacts ; aucune remise côté commercial | §5.2.2, §5.3, §5.5 |
| 7 | Prix des distributions | **Paramétrable** : `LAYER_FIFO` = prix figé à la sortie, `CURRENT_CATALOG` = prix courant. La marge se calcule **toujours** sur le coût d'achat | §4, §5.2 |
| 8 | Échéancier | **Non** : les mises sont dues chaque jour (mise ≥ total ÷ 30, 30 jours maximum). « Échéances » = crédits qui doivent se clôturer sur une période | §5.2.1, §5.6 |
| 9 | Retour client après encaissement | **Pas de remboursement** ; **échange** paramétrable | §5.5 |
| 10 | Litiges de synchronisation | Les retours demandés par le commercial sont **réservés dès la demande** ; pour revendre, il annule la demande tant qu'elle n'est pas validée ; sinon le serveur refuse la vente (« stock manquant »). Litiges restants traités par GES / ADM dans « À traiter » | §5.2.4 |
| 11 | Clôture journalière | Heure limite **paramétrable, 21 h par défaut** ; clôture par **SEC (permission), GES, ADM** ; saisie sur journée close = régularisation motivée | §5.7, §6 |
| 12 | Balance âgée | Tranches et PAR30 **validés** | §5.6 |
| 13 | Promesses de paiement | **Non** notées aujourd'hui : **nouvelle fonctionnalité** | §5.6 |
| 14 | Commandes | **Déplacées dans Ventes** ; réservation de stock **paramétrable** (le commercial n'a pas besoin du stock pour commander, il le demande ensuite) | §5.4 |
| 15 | Ventes tontine | **Seulement dans le module Tontine** ; le chiffre d'affaires marchandises du jour reste visible tous canaux (caisse, crédit, tontine) | §5.7, §7 |
| 16 | Indicateurs dénormalisés de `credit` | **Exploiter** ce qui est exploitable, **supprimer** le reste | §9.2 |
| 17 | Vente comptant sur mobile | **Oui** : distribution soldée immédiatement | §5.3, §10 |

Décisions transverses du même jour : règle de transition `@Deprecated(forRemoval = true)` puis itération de suppression (en tête, lot 7) ; commercial **en ligne et hors ligne, mobile et web** (§4, §5.2) ; paramètre **distribution par commande uniquement** (§5.2.3) ; **fusion de crédits supprimée** (§5.5) ; **SEC** ouvre / clôture sa session de caisse avec le rôle caissier et clôture la journée avec la permission (§6) ; **commercial d'agence abandonné**, caisse indépendante (§3.2, §5.3) ; **aucune ancienne version en production**, nouveau contrat de distribution sans compatibilité (§8.3, §9.1, §10).

Aucune question ouverte à ce jour.
