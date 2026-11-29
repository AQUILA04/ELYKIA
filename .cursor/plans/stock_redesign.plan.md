---
name: Refonte du stock magasin et des inventaires
overview: Refonte complète de la gestion du stock magasin multi-agences et des inventaires d'ELYKIA (processus, modèle, écrans, maquettes) — Lots 1 à 6 implémentés et complétés (Backend 2.20.0, Frontend 3.8.0, Flyway V072–V078) ; Lot 7 (V079–V080) réservé après observation en production.
status: Lots 1–6 implémentés et complétés (Lot 7 après mise en production)
branch: migration/stock-redesign-contrat-backend
maquettes: docs/maquettes/stock/
---

# Refonte du stock magasin et des inventaires

> **Statut : Lots 1 à 6 implémentés (Backend `2.20.0`, Frontend `3.8.0`, Flyway `V072`–`V078`).** Un audit de la PR 310 a montré que la réception v2, la préparation, les retours contrôlés, la réception comptée des transferts et le tableau de bord manquaient : ils ont été livrés ensuite, selon `stock_completion_lots_3_5.plan.md` (migration `V078`). Le Lot 7 (`V079`–`V080` : suppression des colonnes et silos hérités) reste volontairement prévu après la mise en production et une période d'observation. Les maquettes HTML restent dans `docs/maquettes/stock/`.

## Sommaire

1. [Résumé](#1-résumé)
2. [Analyse de l'existant](#2-analyse-de-lexistant)
3. [Incohérences relevées](#3-incohérences-relevées)
4. [Principes de la cible](#4-principes-de-la-cible)
5. [Modèle cible](#5-modèle-cible)
6. [Processus cibles](#6-processus-cibles)
7. [Rôles et droits](#7-rôles-et-droits)
8. [Pilotage : tableau de bord et indicateurs](#8-pilotage--tableau-de-bord-et-indicateurs)
9. [Écrans et maquettes](#9-écrans-et-maquettes)
10. [Écarts avec le backend actuel](#10-écarts-avec-le-backend-actuel)
11. [Mobile](#11-mobile)
12. [Plan de mise en œuvre par lots](#12-plan-de-mise-en-œuvre-par-lots)
13. [Reprise des données et risques](#13-reprise-des-données-et-risques)
14. [Questions métier ouvertes](#14-questions-métier-ouvertes)

---

## 1. Résumé

Le stock magasin est devenu multi-agences (PR #297, `V070`) : positions `WarehouseStockPosition`, réservations, grand livre `WarehouseStockLedgerEntry`, lots FIFO par agence, transferts. Mais ces briques ont été **posées à côté** de l'ancien modèle, pas **à sa place**. Trois choses le montrent :

1. **Deux sources de vérité vivent en parallèle.** Les écrans web et l'application mobile appellent toujours les anciens services (`/api/stock-requests`, `/api/v1/stock-tontine-*`). Ces services sortent le stock en décrémentant `Articles.stockQuantity`, sans toucher la position de l'agence. Le moindre mouvement passé par `WarehouseStockService` recopie ensuite la somme des positions dans `Articles.stockQuantity` et **efface la sortie**. Inventaires, ventes comptant, démarrage de crédit magasin et remise à zéro ont le même défaut.
2. **Trois journaux** enregistrent les mêmes mouvements (`ArticleHistory`, `StockMovement`, `WarehouseStockLedgerEntry`), chacun incomplet.
3. **Les processus de contrôle sont faibles.** Pas de fournisseur ni de bon de commande, pas d'écart à la réception, un inventaire global (toutes agences) qui fige tout le magasin, pas d'ajustement motivé, pas de clôture de période.

La cible tient en une phrase : **un document métier par opération, un seul moteur de mouvement par agence, un seul journal, et des contrôles (inventaire, clôture) qui s'appuient dessus.** Le module Stock gagne un tableau de bord de pilotage (valeur, couverture, ruptures, taux de service, fiabilité d'inventaire, démarque).

La mise en œuvre est découpée en **7 lots** (§12). Les lots 1 et 2 corrigent la double source de vérité et doivent passer **avant janvier 2027**, même si le reste de la refonte glisse.

---

## 2. Analyse de l'existant

### 2.1 Backend — module `inventory` (`com.optimize.elykia.inventory`)

| Brique | Classes | Ce qu'elle fait | État |
|---|---|---|---|
| Catalogue | `Articles`, `ArticleType`, `ArticleSalePack`, `ArticlePriceHistory`, `ArticleStateHistory` | Référentiel global, prix, conditionnements | `Articles.stockQuantity` / `reservedQuantity` dépréciés (`forRemoval`) mais **encore écrits** par 8 chemins (§3) |
| Positions | `WarehouseStockPosition` `(agency_id, article_id)` | `on_hand`, `reserved`, `available()`, seuils `reorder_point` / `optimal_stock_level` copiés de l'article | Canonique. Création paresseuse dans `lockOrCreatePosition`, qui **reprend `Articles.stockQuantity`** si aucune position n'existe |
| Réservations | `WarehouseStockReservation`, types `COMMERCIAL_STOCK_REQUEST`, `TRANSFER`, `CASH_SALE` | Réservation à la validation, reliquat `BACKORDERED`, ré-allocation FIFO automatique à chaque entrée | Le type `CASH_SALE` n'est **jamais utilisé** : la vente comptant réserve sur `Articles` |
| Grand livre | `WarehouseStockLedgerEntry` | Avant/après en stock et réservé, coût, référence | Canonique mais incomplet : inventaires, remises à zéro, ventes comptant et crédits magasin n'y écrivent pas |
| Journaux hérités | `ArticleHistory`, `StockMovement` (`StockMovementService`) | Historique article et mouvements | Encore alimentés par réception, inventaire, anciens services de demandes, tontine |
| Lots FIFO | `ArticleStockLot` (+ `agency_id`, `parent_lot_id`), `ArticleStockLotConsumption`, `FifoStockValuationService`, `StockValuationFacade`, `FifoStockActivationService` | Coût d'achat par lot, consommation FIFO, traçabilité de liquidation | Paramètre `ENABLED_FIFO_STOCK_VALUATION` ; deux modes (FIFO / prix catalogue). Repli **inter-agences** si l'agence n'a pas de lot ouvert ; création de lots « de comblement » à la volée |
| Réceptions | `StockReception`, `StockReceptionItem`, `StockReceptionService`, saisie via `ArticlesService.makeStockEntries` | Saisie magasinier → validation gestionnaire (prix FIFO modifiables à la validation) → entrée + dépense (`SupplyExpensePort`) | Pas de fournisseur, pas de bon de commande, pas d'écart commandé/reçu. `makeStockEntries` ne renseigne pas `agency_id` |
| Réapprovisionnement | `SupplierRestockOrderService` | Calcule un bon de commande PDF à partir des **seules demandes commerciales en attente** | Pas de seuil, pas de consommation moyenne, pas de suivi de commande |
| Transferts | `WarehouseStockTransfer` (+ `Item`, `LotSlice`), `WarehouseStockTransferService` | `CREATED → VALIDATED → SHIPPED → RECEIVED`, lots enfants à destination | La réception reprend la quantité expédiée : **aucun écart déclarable**. Le stock en transit n'apparaît nulle part |
| Inventaires | `Inventory`, `InventoryItem`, `InventoryReconciliation`, `InventoryService`, `InventoryReconciliationService`, `InventoryWarehouseGuard` | Un inventaire **complet unique** ; saisie des quantités physiques ; écarts `DEBT` / `SURPLUS` ; actions `ADJUST_TO_PHYSICAL`, `MARK_AS_DEBT` (dette magasinier via `InventoryDebtPort`), `CANCEL_DEBT` | `agency_id` existe en base (`V069`) mais n'est **jamais renseigné**. Instantané pris sur `Articles.stockQuantity` (somme de toutes les agences). Ajustement écrit dans `Articles`, pas dans la position. Gel **global** du magasin |
| Tableau de bord | `StockModuleDashboardController` (`GET /api/v1/stock/dashboard`) | Indicateurs du module | Socle à enrichir |
| API | `WarehouseStockController` (`/api/v2/warehouse-stocks`), `StockReceptionController`, `InventoryController`, `InventoryReconciliationController`, `StockFifoController`, `ArticlesController` | — | Préfixes mélangés `/api`, `/api/v1`, `/api/v2` |

### 2.2 Interactions avec les autres modules

| Module | Point de contact | Constat |
|---|---|---|
| `commercialstock` | `CommercialStockRequestService` (canonique, `/api/v2/commercial-stock-requests`) implémente `WarehouseCommercialStockPort` : réserve, livre (FIFO agence + ledger + couches commerciales `originWarehouseLotId`), reliquat automatique, retours | **Non utilisé par les écrans.** Les écrans passent par `sale.StockRequestService` / `tontine.StockTontineRequestService` (dépréciés), qui recopient leur état dans le canonique via `syncLegacyRequestState` dans un `try/catch` qui **avale l'erreur** |
| `sale` | `CashSaleService` (réservation comptant), `CreditSaleService.releaseWarehouseStockForCreditStart` (crédit démarré depuis le magasin, `distribution=false`), `StockRequestService`, `StockReturnService` | Tous écrivent `Articles` via `ArticlesService.reserveWarehouseQuantity` / `makeStockRelease` / `makeRelease`, hors positions et hors ledger |
| `tontine` | `StockTontineRequestService`, `StockTontineReturnService`, `TontineDeliveryService`, `TontineStockService` | Mêmes chemins hérités ; écrivent `ArticleHistory` / `StockMovement` |
| `finance` | `SupplyExpensePort` (dépense d'approvisionnement à la validation d'une réception, contre-passation à l'annulation) | Référence `STOCK-<timestamp>` sans lien avec la réception ni le fournisseur |
| `reporting` | `InventoryControlPdfPort`, PDF réceptions du jour, bon de commande fournisseur | À rebrancher sur le nouveau modèle |
| `bi` | `BiStockAnalyticsService` | Lit `Articles.stockQuantity` (seuils codés en dur : 5, 20) |
| `customer` | `CustomerPortalService` (disponibilité catalogue client) | Lit `Articles.stockQuantity` (toutes agences) |

### 2.3 Migrations

- `V069__multi_agency_management.sql` (renumérotation de l'ancien `V054` de la branche) : `agency_id` sur les tables opérationnelles, dont `inventory`, `stock_request`, `stock_return`, `tontine_stock`.
- `V070__warehouse_stock_multi_agency_and_lot_traceability.sql` : positions, réservations, ledger, transferts, `agency_id` / `parent_lot_id` sur les lots, reprise des compteurs `Articles` dans les positions de l'agence par défaut.
- Plage libre pour la refonte : **à partir de `V072`** (`V052`–`V061` réservés à `main`, `V071` est le dernier script).

### 2.4 Frontend admin (`frontend/src/app/features/`)

| Écran | Route | Source | Remarque |
|---|---|---|---|
| Articles (avec colonnes stock) | `/article/list` | `ArticlesController` + positions | Seul endroit où l'on voit le stock magasin ; repli `warehouseOnHandQuantity ?? stockQuantity` |
| Historique des entrées | `/stock/receptions`, `/stock/receptions/:id` | `/api/v1/stock-receptions` | Validation par dialogue `stock-reception-validate-dialog` |
| Demandes de sortie | `/stock/request` (+ `create`, `edit`) | **`/api/stock-requests` (hérité)** | — |
| Retours | `/stock/return` (+ `create`, `historique`) | **`/api/stock-returns` (hérité)** | — |
| Stock commercial | `/stock/my-stock` (+ fiche, régularisation, `classic`) | `/api/commercial-stocks` et `/api/v2/commercial-stocks` | Deux générations d'API côte à côte |
| Traçabilité des lots | `/stock/lot-traceability` | `/api/v2/warehouse-stocks/lots/trace` | — |
| Transferts | `/stock/transfers` | `/api/v2/warehouse-stocks/transfers` | — |
| Inventaires | `/inventory/list`, `add`, `history`, `reconciliation/:id`, `trajectory/:itemId` | `InventoryController` | Encore en `NgModule` (non standalone) |
| Sorties, historique | `/out/*`, `/history/*` | `StockMovement` / `ArticleHistory` | Écrans hérités, hors du registre |
| Stock tontine | `/stock-tontine` | — | Redirections |

**Pas d'écran « Stock magasin »** par agence (positions, réservé, disponible, seuils), **pas de journal** du grand livre, **pas d'écran de réapprovisionnement** (le bon de commande est un PDF à la demande), **pas d'ajustement** hors inventaire.

Registre `core/navigation/app-modules.registry.ts`, module `stock` : sections « Catalogue & Magasin » (Articles, Types d'article, Inventaires, Historique entrées) et « Stock Commercial & Flux » (Demandes, Stock commercial, Retours, Lots, Transferts).

### 2.5 Mobile (`mobile/src/app/features/stock/`)

Le commercial crée ses demandes et retours (formulaires séparés crédit / tontine : `request-form`, `tontine-request-form`, `return-form`, `tontine-return-form`) en local (SQLite, local-first) puis synchronise vers **les endpoints hérités** (`/api/stock-requests/create`, `/api/stock-returns/create`, `/api/v1/stock-tontine-request`, `/api/v1/stock-tontine-return`). Le catalogue affiche `warehouseAvailableQuantity` (SQLite v41). Aucun écran magasinier sur mobile.

---

## 3. Incohérences relevées

Gravité : **B** bloquant pour la production (stock faux), **M** majeur (contrôle absent ou contournable), **m** mineur.

### 3.1 Double source de vérité `Articles.stockQuantity` / positions

| # | G | Où | Constat | Effet |
|---|---|---|---|---|
| D1 | B | `sale.StockRequestService.deliverRequest` (l. ~505), `tontine.StockTontineRequestService` | Livraison d'une demande via l'écran : FIFO global + `article.makeRelease()` sur `Articles`. La position de l'agence n'est pas décrémentée. | La sortie disparaît au prochain `syncLegacyArticleCounters` (réception, transfert, retour…) : le stock « remonte ». |
| D2 | B | `CashSaleService.reserveWarehouseForCashSale` → `ArticlesService.reserveWarehouseQuantity` | Réservation comptant sur `Articles.reservedQuantity` ; `WarehouseReservationType.CASH_SALE` inutilisé. | Écrasée au prochain `syncLegacyArticleCounters` ; un magasinier peut sortir un article déjà vendu comptant. |
| D3 | B | `CreditSaleService.releaseWarehouseStockForCreditStart` → `ArticlesService.makeStockRelease` | Crédit démarré depuis le magasin : sortie sur `Articles` + FIFO global, sans position ni ledger. | Même effet que D1. |
| D4 | B | `InventoryService.createInventory` / `resumeInventory` | Quantité système = `Articles.stockQuantity` (somme **de toutes les agences**), `agency_id` jamais renseigné. | Écarts faux dès qu'il y a deux agences. |
| D5 | B | `InventoryReconciliationService.reconcileDebt` / `reconcileSurplus` | L'ajustement écrit `Articles.stockQuantity` puis `alignLotsToArticleStock` (global). Position et ledger non touchés. | L'ajustement d'inventaire est annulé au prochain mouvement. Lots alignés toutes agences confondues. |
| D6 | B | `ArticlesService.resetAllStockQuantities` / `resetStockForArticle` | Remise à zéro sur `Articles` uniquement. | Idem. |
| D7 | M | `WarehouseStockService.lockOrCreatePosition` / `getOrBuildPositionView` | Si aucune position n'existe pour l'article, reprend `Articles.stockQuantity` dans la nouvelle position. | Un compteur hérité faux devient le stock d'une agence. |
| D8 | M | `StockReceptionService.validateStockAvailabilityForCancellation` | Contrôle d'annulation sur `Articles.stockQuantity`, pas sur le disponible de l'agence (ignore les réservations). | Annuler une réception peut passer sous le réservé. |
| D9 | M | `FifoStockValuationService.topUpUnlottedStock`, `assertLotQuantityMatchesArticle` | Compare lots globaux et `Articles.stockQuantity`, crée des lots `MIGRATION` / `INVENTORY_ADJUSTMENT` au prix catalogue, agence possiblement nulle. | Valorisation qui dérive ; lots sans agence. |
| D10 | M | `BiStockAnalyticsService`, `CustomerPortalService`, `CashSalePricingService`, `ArticleStockTrajectoryService`, `ArticlesService.getOutOfStock` (seuil 6 codé en dur) | Lectures sur `Articles`. | Ruptures et disponibilité client faux. |
| D11 | m | `WarehouseStockService.syncLegacyArticleCounters` | Recopie la **somme de toutes les agences** dans `Articles` après chaque mouvement. | Masque D1–D6 tant qu'on ne compare pas ; à supprimer avec eux. |

Le correctif récent de la réception (compteur incrémenté avant `recordStockEntry`) relève de la même cause : **tant que deux compteurs coexistent, chaque nouveau chemin peut compter deux fois ou zéro fois.**

### 3.2 Doublons

| # | G | Constat |
|---|---|---|
| X1 | M | Deux services de demandes/retours (hérités `sale` + `tontine`, canonique `commercialstock`), reliés par une recopie silencieuse (`syncLegacy*State`, erreurs avalées). |
| X2 | M | Trois journaux (`ArticleHistory`, `StockMovement`, `WarehouseStockLedgerEntry`). |
| X3 | m | Deux modes de valorisation (FIFO / prix catalogue) avec deux adaptateurs (`FifoStockValuationService`, `LegacyStockValuationAdapter`). |
| X4 | m | Deux API stock commercial (`/api/commercial-stocks`, `/api/v2/commercial-stocks`), écran `my-stock/classic`. |
| X5 | m | Écrans hérités `/out`, `/history` hors du registre de navigation. |

### 3.3 Processus manquants ou bricolés

| # | G | Constat |
|---|---|---|
| P1 | M | **Pas de fournisseur** ni de bon de commande ; la réception n'a ni n° de BL ni de facture ; la dépense porte une référence `STOCK-<timestamp>`. |
| P2 | M | **Pas d'écart à la réception** : la quantité saisie est la quantité entrée ; pas de refus partiel, pas de casse à la livraison. |
| P3 | M | **Transferts sans écart** : la destination reçoit forcément la quantité expédiée ; le stock en transit n'est ni visible ni valorisé. |
| P4 | M | **Retours sans contrôle qualité** : tout retour réintègre le stock vendable ; nouveau lot au coût moyen (rupture de traçabilité avec le lot d'origine) ; coût de repli `1.0` si le prix d'achat est nul. |
| P5 | M | **Inventaire** : un seul type (complet), global, qui gèle **tout le magasin de toutes les agences** ; pas de comptage à l'aveugle, pas de second comptage, pas de seuil de tolérance, pas de valorisation de l'écart, pas de validation à deux niveaux (le magasinier peut créer, saisir et suspendre ; le chef réconcilie et finalise, mais rien n'oblige la séparation). |
| P6 | M | Le gel d'inventaire (`InventoryWarehouseGuard`) n'est **pas appelé** par le service canonique `commercialstock` ni par les transferts. |
| P7 | M | **Pas d'ajustement motivé** hors inventaire (casse, péremption, vol, don, échantillon) ; seule la remise à zéro existe. |
| P8 | M | **Pas de clôture de période** : valorisation de fin de mois non figée, mouvements antidatables sans contrôle côté magasin. |
| P9 | m | Réapprovisionnement calculé sur les seules demandes en attente (ni seuil, ni consommation moyenne, ni délai fournisseur). |
| P10 | m | Seuils (`reorder_point`, `optimal_stock_level`) copiés de l'article dans la position, sans écran de réglage par agence. |
| P11 | m | `recordStockRelease` : contrôle de disponibilité difficile à lire (double condition) ; à réécrire avec le nouveau moteur. |
| P12 | m | Contrôles de droits par profil (`currentUser.is(GESTIONNAIRE)`) dans `StockReceptionService` au lieu de permissions `ROLE_*` (cf. `systemPatterns.md`). |
| P13 | m | `GET /api/v1/inventories/{id}` exige `ROLE_CONSULT_INVENTORY_HISTORY`, que n'a ni le magasinier ni le chef magasinier. |

---

## 4. Principes de la cible

1. **Une seule vérité par agence.** Le stock d'un article dans une agence = sa `WarehouseStockPosition`, et la somme des lots ouverts de cette agence = `on_hand`. `Articles` redevient un pur catalogue : `stock_quantity` et `reserved_quantity` sont supprimés.
2. **Un document par opération.** Chaque mouvement naît d'un document métier avec un numéro, un cycle de vie et un auteur : bon de commande, réception, demande de sortie, retour, transfert, vente comptant, ajustement, inventaire.
3. **Un seul moteur de mouvement.** Tous les documents passent par une seule porte (`StockMovementEngine`, évolution de `WarehouseStockService`) qui, dans la même transaction : verrouille la position, consomme ou crée les lots de l'agence, écrit le ledger, met à jour les réservations. Personne d'autre n'écrit une position, un lot ou le ledger.
4. **Un seul journal.** `WarehouseStockLedgerEntry` devient l'unique historique (avec agence, lot, coût, document). `ArticleHistory` et `StockMovement` passent en lecture seule puis sont archivés.
5. **L'agence est toujours explicite.** Plus de repli « agence par défaut » ni de consommation de lots d'une autre agence.
6. **Contrôle par séparation des rôles.** Celui qui saisit ne valide pas : réception, ajustement, écart d'inventaire et clôture passent par le chef magasinier, au-delà d'un seuil par le gestionnaire.
7. **Gel ciblé.** Un inventaire gèle uniquement les articles qu'il compte, dans son agence.
8. **Pilotable.** Chaque document porte des dates d'étape (créé, validé, préparé, remis…) pour mesurer les délais et le taux de service.

---

## 5. Modèle cible

### 5.1 Ce qui reste

`WarehouseStockPosition`, `WarehouseStockReservation`, `WarehouseStockLedgerEntry`, `ArticleStockLot` (+ consommations), `WarehouseStockTransfer` (+ items, tranches de lots), `StockReception` (+ items), `CommercialStockRequest` / `CommercialStockReturn` et tout `commercialstock`, `Articles` (sans compteurs).

### 5.2 Ce qui change

| Objet | Changement |
|---|---|
| `WarehouseStockPosition` | + `in_transit_quantity` (transferts entrants expédiés), + `quarantine_quantity` (retours à contrôler, réceptions en litige), + `frozen_by_count_id` (gel ciblé), + `min_quantity` / `max_quantity` / `safety_stock` / `lead_time_days` réglables par agence, + `bin_location` (emplacement, facultatif), + `abc_class`. |
| `WarehouseStockLedgerEntry` | + `lot_id`, `document_type` / `document_id` normalisés, `reason_code`, `period_id` ; `movement_type` en énumération fermée. Seule table d'historique. |
| `ArticleStockLot` | `agency_id` **non nul** ; + `status` `QUARANTINE` ; + `expiry_date` (facultatif, si le métier gère les dates limites) ; le retour réintègre le **lot d'origine** quand il est connu (`origin_warehouse_lot_id` des couches commerciales). |
| `StockReception` | + `supplier_id`, `purchase_order_id`, `delivery_note_number`, `invoice_number` ; items : `quantity_ordered`, `quantity_received`, `quantity_accepted`, `quantity_rejected`, `rejection_reason`. Statuts : `DRAFT → SUBMITTED → VALIDATED` (+ `REFUSED`, `CANCELLED`). |
| `WarehouseStockTransfer` | Items : `quantity_received`, `discrepancy_quantity`, `discrepancy_reason` ; statut `RECEIVED_WITH_DISCREPANCY` ; l'écart crée un ajustement à valider. |
| `CommercialStockReturn` | Items : `quantity_good`, `quantity_damaged`, `quantity_expired`, décision par ligne (réintégrer, quarantaine, rebut, imputer au commercial). |
| `Inventory` → `StockCount` | Refonte (§5.3). |

### 5.3 Ce qui est nouveau

| Objet | Rôle |
|---|---|
| `Supplier` | Fournisseur : nom, contacts, délai moyen, conditions. |
| `PurchaseOrder` / `PurchaseOrderLine` | Bon de commande fournisseur : `DRAFT → SENT → PARTIALLY_RECEIVED → RECEIVED → CLOSED` (+ `CANCELLED`). Lignes avec quantité commandée, reçue, prix convenu. Généré depuis les suggestions de réapprovisionnement. |
| `StockCount` (remplace `Inventory`) | Campagne d'inventaire par agence. Type `FULL` (complet), `CYCLE` (tournant), `SPOT` (ciblé : un article, un rayon, une alerte). Statuts : `PLANNED → COUNTING → REVIEW → APPROVED → POSTED` (+ `CANCELLED`). Périmètre (articles / emplacements), comptage à l'aveugle (option), second comptage. |
| `StockCountLine` | Quantité système figée au démarrage, 1er comptage, 2e comptage, quantité retenue, écart, valeur de l'écart (coût FIFO), décision (`ACCEPT`, `RECOUNT`, `IMPUTE_STOREKEEPER`), motif. |
| `StockAdjustment` / `StockAdjustmentLine` | Ajustement motivé hors inventaire (casse, péremption, vol, perte, échantillon, don, correction de saisie) : `DRAFT → SUBMITTED → APPROVED → POSTED` (+ `REJECTED`). Aussi produit par un inventaire validé ou un écart de transfert. |
| `StockReasonCode` | Référentiel de motifs (paramétrable) : sens (+/−), imputable ou non, seuil de validation. |
| `StockPeriod` | Période mensuelle par agence : `OPEN → CLOSING → CLOSED`. À la clôture : valorisation figée (quantité et valeur FIFO par article), rapport PDF, interdiction des mouvements antidatés dans une période close. |
| `StockValuationSnapshot` | Instantané de clôture (par agence, article, période) : quantité, valeur, entrées, sorties, ajustements. Base des indicateurs mensuels et du rapport mensuel. |

Les dettes magasinier (`InventoryDebtPort` → `sale`) restent, mais sont déclenchées par la décision `IMPUTE_STOREKEEPER` d'une ligne d'inventaire ou d'ajustement approuvée.

---

## 6. Processus cibles

Pour chaque processus : déclencheur, étapes et états, rôles, contrôles, indicateurs. Abréviations de rôles : **MAG** magasinier (`STOREKEEPER`), **CM** chef magasinier (`STOREKEEPER_MANAGER`), **GES** gestionnaire, **ADM** administrateur, **COM** commercial.

### 6.1 Réapprovisionnement et commandes fournisseur

- **Déclencheur.** Suggestions calculées chaque nuit et à la demande, par agence : `à commander = max(0, stock max − (disponible + en transit + commandé non reçu) + demandes en attente non couvertes)`, déclenché quand `disponible + commandé ≤ point de commande`. Le point de commande vaut `consommation moyenne journalière × délai fournisseur + stock de sécurité` si le seuil n'est pas saisi.
- **États du bon.** `DRAFT` (CM) → `SENT` (CM, PDF envoyé) → `PARTIALLY_RECEIVED` / `RECEIVED` (automatique, par les réceptions) → `CLOSED` (CM, solde le reliquat) ; `CANCELLED`.
- **Contrôles.** Un bon au-delà du plafond paramétré passe par le GES. Prix convenus figés sur le bon.
- **Indicateurs.** Valeur commandée non reçue, délai réel fournisseur, taux de livraison complète, articles sous le point de commande.

### 6.2 Réception fournisseur

- **Étapes.** MAG crée la réception (depuis un bon de commande ou libre), saisit BL, quantités reçues et refusées (casse, non conforme) → `SUBMITTED`. CM (ou GES selon le paramétrage actuel) contrôle les prix FIFO et valide → `VALIDATED` : le moteur crée les lots de l'agence, met à jour la position, ré-alloue aux reliquats, écrit le ledger, enregistre la dépense (`SupplyExpensePort`) avec la référence de la réception et du fournisseur.
- **Contrôles.** Écart reçu / commandé signalé en orange ; prix hors tolérance par rapport au dernier prix bloquant sans commentaire ; aucune entrée sur un article gelé par un inventaire ; annulation d'une réception validée réservée à ADM et refusée si le disponible **de l'agence** ne suffit pas.
- **Indicateurs.** Réceptions en attente de validation (âge), écarts de réception, valeur entrée par période.

### 6.3 Stockage, positions et seuils

- Chaque position a un emplacement (facultatif), une classe ABC (calculée sur la valeur consommée), des seuils mini / max / sécurité réglables par CM.
- Vue « Stock magasin » : en stock, réservé, disponible, en transit, en quarantaine, couverture en jours, statut (rupture, sous le seuil, surstock, dormant).

### 6.4 Réservations

- Créées à la **validation** d'une demande de sortie, d'une vente comptant (type `CASH_SALE`, enfin utilisé) et d'un transfert.
- Reliquat `BACKORDERED` ré-alloué en FIFO (date de validation) à chaque entrée, comme aujourd'hui. CM peut **changer la priorité** d'une réservation (motif obligatoire).
- Expiration : une réservation non remise après N jours (paramètre) remonte en alerte, puis est libérée sur décision du CM.

### 6.5 Sorties vers les commerciaux (demandes de sortie)

- **Étapes.** COM crée (mobile, hors ligne) → `CREATED` ; CM ou MAG valide → `VALIDATED` (réservation) ; MAG **prépare** (bon de préparation, quantités réellement prélevées, lots proposés en FIFO) → `PREPARED` ; remise au commercial avec signature (code de remise ou case « reçu par ») → `DELIVERED`. Reliquat automatique comme aujourd'hui.
- **Unique chemin** : `commercialstock` (`/api/v2/commercial-stock-requests`). Les endpoints hérités deviennent des façades qui délèguent, puis disparaissent (§10).
- **Contrôles.** Plafond de stock par commercial (paramètre existant ou nouveau, à confirmer), gel d'inventaire respecté, refus motivé.
- **Indicateurs.** Demandes à servir et âge moyen, **taux de service** (quantité remise / quantité demandée), délai validation → remise, reliquats ouverts.

### 6.6 Retours des commerciaux

- **Étapes.** COM déclare (mobile) → `CREATED` ; MAG reçoit physiquement et **contrôle** chaque ligne (bon, abîmé, périmé, manquant) → `INSPECTED` ; CM valide → `VALIDATED` : bon → réintégré dans le **lot d'origine** si connu ; abîmé/périmé → quarantaine puis ajustement (rebut) ; manquant → imputation au commercial (dette) sur décision du CM.
- **Indicateurs.** Retours à contrôler (âge), taux de retour par commercial, valeur rebutée.

### 6.7 Ventes comptant et crédits démarrés depuis le magasin

- Vente comptant : réservation `CASH_SALE` à l'encaissement, sortie par le moteur à la remise magasin (règle actuelle « l'encaissement d'abord, la sortie à la remise » conservée).
- Crédit démarré depuis le magasin (`distribution = false`) : sortie par le moteur, document = le crédit.

### 6.8 Transferts entre agences

- **Étapes.** CM origine crée → `CREATED` ; GES ou CM habilité (`ROLE_INTER_AGENCY_STOCK_TRANSFER`) valide → `VALIDATED` (réservation à l'origine) ; MAG origine expédie (bon de transfert) → `SHIPPED` (sortie origine, **en transit** à destination) ; MAG destination compte et réceptionne → `RECEIVED` ou `RECEIVED_WITH_DISCREPANCY` (écart → ajustement à valider par CM destination, imputation possible au transporteur ou au magasin d'origine).
- **Indicateurs.** Transferts en transit (âge, valeur), écarts de transfert.

### 6.9 Inventaires

Trois types, un même cycle :

| Type | Usage | Fréquence conseillée |
|---|---|---|
| **Complet** | Tous les articles de l'agence | 1 à 2 fois par an, et avant la mise en production |
| **Tournant** | Un lot d'articles proposé automatiquement (classe A chaque mois, B chaque trimestre, C chaque semestre ; articles à écart récent) | Chaque semaine |
| **Ciblé** | Un article ou une liste, lancé depuis une alerte (stock négatif évité, écart de transfert, rupture suspecte) | À la demande |

- **Cycle.** `PLANNED` (CM fixe périmètre, date, compteurs) → `COUNTING` : la quantité système est figée et **seuls les articles du périmètre** sont gelés dans l'agence ; MAG saisit le 1er comptage (à l'aveugle par défaut : la quantité système n'est pas affichée) → `REVIEW` : les écarts au-delà de la tolérance (en quantité ou en valeur) passent en **second comptage** par une autre personne → CM décide par ligne (accepter, recompter, imputer au magasinier) → `APPROVED` (GES si la valeur nette d'écart dépasse le seuil) → `POSTED` : un ajustement est généré et passé par le moteur (position, lots de l'agence au coût FIFO, ledger), le gel est levé, le PDF « contrôle d'inventaire » est produit.
- **Mouvements pendant le comptage.** Les articles gelés refusent les sorties ; les autres vivent normalement. Option : autoriser les sorties et corriger la quantité système par les mouvements survenus entre l'instantané et le comptage (à trancher, §14).
- **Indicateurs.** Fiabilité d'inventaire (% de lignes sans écart), écart net en valeur, écart absolu en valeur, démarque (% de la valeur sortie), couverture du plan tournant (% des articles comptés sur 12 mois).

### 6.10 Ajustements

- MAG ou CM crée un ajustement avec un motif du référentiel (casse, péremption, vol, perte, échantillon, don, correction de saisie) → `SUBMITTED` ; CM approuve (GES au-delà du seuil en valeur) → `POSTED`. Les ajustements issus d'un inventaire ou d'un écart de transfert suivent le même circuit.
- **Indicateurs.** Valeur ajustée par motif et par période, ajustements en attente.

### 6.11 Valorisation

- **FIFO obligatoire** en cible (le mode prix catalogue est retiré après la reprise, §13). Coût des sorties = coût des lots consommés **de l'agence**.
- Valeur du stock = magasin + en transit + quarantaine (séparée) + stock chez les commerciaux (`commercialstock`, déjà au coût d'achat FIFO).
- Contrôle quotidien automatique : somme des lots ouverts = `on_hand` par position ; tout écart remonte en alerte au CM.

### 6.12 Clôture mensuelle

- **Étapes.** Le 1er du mois, la période précédente passe en `CLOSING` : liste de contrôle (réceptions en attente, retours non contrôlés, transferts en transit, ajustements non approuvés, inventaire tournant du mois). CM corrige ou justifie. GES clôture → `CLOSED` : instantané de valorisation, rapport mensuel du stock (PDF), plus aucun mouvement daté dans la période.
- Réouverture : ADM uniquement, motivée et tracée.
- **Indicateurs.** Valeur de clôture, variation, entrées / sorties / ajustements du mois, rotation.

---

## 7. Rôles et droits

| Action | MAG | CM | GES | ADM |
|---|:-:|:-:|:-:|:-:|
| Consulter stock, lots, journal de son agence | ✓ | ✓ | ✓ | ✓ |
| Consulter toutes les agences | | ✓ (si multi-agences) | ✓ | ✓ |
| Régler seuils, emplacements | | ✓ | ✓ | ✓ |
| Créer / envoyer un bon de commande | | ✓ | ✓ | ✓ |
| Saisir une réception | ✓ | ✓ | | |
| Valider une réception | | ✓ | ✓ | ✓ |
| Annuler une réception validée | | | | ✓ |
| Valider / préparer / remettre une demande de sortie | ✓ | ✓ | | |
| Contrôler un retour | ✓ | ✓ | | |
| Valider un retour, imputer un manquant | | ✓ | ✓ | |
| Créer / valider / expédier / réceptionner un transfert | expédier, réceptionner | créer, valider | valider | ✓ |
| Planifier un inventaire | | ✓ | ✓ | |
| Compter | ✓ | ✓ | | |
| Décider des écarts | | ✓ | ✓ | |
| Approuver au-delà du seuil | | | ✓ | ✓ |
| Créer un ajustement | ✓ | ✓ | | |
| Approuver un ajustement | | ✓ (sous le seuil) | ✓ | ✓ |
| Clôturer une période | | | ✓ | ✓ |
| Rouvrir une période | | | | ✓ |

Nouvelles permissions proposées (à ajouter aux profils dans `application.yml`, et contrôlées par `@PreAuthorize`, jamais par le nom du profil) : `ROLE_PURCHASE_ORDER`, `ROLE_VALIDATE_RECEPTION`, `ROLE_STOCK_ADJUSTMENT`, `ROLE_APPROVE_STOCK_ADJUSTMENT`, `ROLE_PLAN_STOCK_COUNT`, `ROLE_COUNT_STOCK`, `ROLE_APPROVE_STOCK_COUNT`, `ROLE_CLOSE_STOCK_PERIOD`, `ROLE_REOPEN_STOCK_PERIOD`, `ROLE_STOCK_SETTINGS`. Les permissions inventaire actuelles (`ROLE_CREATE_INVENTORY`, `ROLE_RECONCILE_INVENTORY`, `ROLE_FINALIZE_INVENTORY`, `ROLE_CONSULT_INVENTORY_HISTORY`) sont remplacées.

---

## 8. Pilotage : tableau de bord et indicateurs

Le tableau de bord du module Stock (maquette `01-tableau-de-bord.html`) s'adapte au profil (comme la maquette de navigation existante) et à l'agence choisie (sélecteur d'agence dans l'en-tête).

| Indicateur | Définition | Cible / alerte (à confirmer) |
|---|---|---|
| Valeur du stock | Σ lots ouverts (magasin) + transit + commerciaux, au coût FIFO | Tendance vs mois précédent |
| Couverture | Disponible ÷ consommation moyenne journalière (30 j), en jours | Alerte < délai fournisseur ; surstock > 90 j |
| Ruptures | Positions à disponible nul avec demande sur 30 j | 0 sur la classe A |
| Sous le point de commande | Disponible + commandé ≤ point de commande | — |
| Taux de service | Quantité remise ÷ quantité demandée (demandes validées de la période) | ≥ 95 % |
| Délai de service | Médiane validation → remise | ≤ 1 jour |
| Rotation | Coût des sorties (12 mois) ÷ valeur moyenne du stock | — |
| Stock dormant | Valeur des articles sans sortie depuis 90 j | — |
| Fiabilité d'inventaire | Lignes sans écart ÷ lignes comptées (90 j) | ≥ 97 % |
| Démarque | (Ajustements négatifs + écarts d'inventaire) ÷ valeur sortie | ≤ 0,5 % |
| Documents en attente | Réceptions à valider, retours à contrôler, transferts en transit, ajustements à approuver | Âge > 48 h en orange |
| Clôture | État de la période en cours et de la précédente | Période précédente non close après le 5 |

Points d'attention (`ely-attention-list`) : du plus urgent au moins urgent, chacun avec un lien vers l'écran qui permet d'agir.

---

## 9. Écrans et maquettes

Maquettes dans [`docs/maquettes/stock/`](../../docs/maquettes/stock/README.md). Elles reprennent la navigation en trois colonnes, la charte marine `#0a2472` et le langage « rapport v2 » des maquettes de navigation (Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle). Composants cibles : `ely-page-header`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel`, `ely-pill`, `ely-segmented`, `ely-empty-state`.

### 9.1 Menu du module Stock (colonne de droite)

| Section | Fonctionnalité | Route proposée | Profils |
|---|---|---|---|
| — | Vue d'ensemble | `/stock` | tous |
| Magasin | Stock magasin | `/stock/magasin` | MAG, CM, GES |
| | Journal des mouvements | `/stock/journal` | MAG, CM, GES |
| | Traçabilité des lots | `/stock/lots` | MAG, CM, GES |
| Entrées | Réapprovisionnement | `/stock/reappro` | CM, GES |
| | Réceptions | `/stock/receptions` | MAG, CM, GES |
| Sorties et retours | Demandes de sortie | `/stock/demandes` | MAG, CM, GES |
| | Retours | `/stock/retours` | MAG, CM, GES |
| | Stock des commerciaux | `/stock/commerciaux` | MAG, CM, GES |
| Entre agences | Transferts | `/stock/transferts` | MAG, CM, GES |
| Contrôle | Inventaires | `/stock/inventaires` | MAG, CM, GES |
| | Ajustements | `/stock/ajustements` | MAG, CM, GES |
| | Clôtures | `/stock/clotures` | CM, GES |
| Catalogue | Articles, Types d'article | `/article/list`, `/article-type` | GES (+ MAG en lecture) |
| Réglages | Paramètres du stock | `/stock/parametres` | CM, GES |

Les écrans hérités `/out`, `/history`, `/stock/my-stock/classic`, `/stock/return/historique` disparaissent ; les anciennes routes redirigent vers les nouvelles le temps d'une version.

### 9.2 Liste des maquettes

| Fichier | Écran |
|---|---|
| `index.html` | Sommaire |
| `01-tableau-de-bord.html` | Vue d'ensemble (pilotage), vues Magasinier / Chef magasinier / Gestionnaire |
| `02-stock-magasin.html` | Stock magasin par agence, filtres d'état, panneau article |
| `03-fiche-article.html` | Fiche stock d'un article : positions par agence, lots, réservations, journal |
| `04-reappro.html` | Suggestions de réapprovisionnement et bons de commande |
| `05-reception.html` | Réception fournisseur (depuis un bon de commande, écarts) |
| `06-demandes.html` | Demandes de sortie : file de travail (à valider, à préparer, prêtes, reliquats) |
| `07-preparation.html` | Préparation et remise d'une demande |
| `08-retours.html` | Contrôle d'un retour commercial |
| `09-transferts.html` | Transferts : liste et réception avec écart |
| `10-inventaires.html` | Inventaires : campagnes, plan tournant, lancement |
| `11-comptage.html` | Saisie du comptage (à l'aveugle) |
| `12-ecarts.html` | Revue des écarts et approbation |
| `13-ajustements.html` | Ajustements motivés |
| `14-journal.html` | Journal des mouvements |
| `15-cloture.html` | Clôture mensuelle |
| `16-parametres.html` | Paramètres du stock (seuils, motifs, tolérances) |

---

## 10. Écarts avec le backend actuel

### 10.1 API

| Aujourd'hui | Cible |
|---|---|
| `/api/stock-requests/**`, `/api/stock-returns/**`, `/api/v1/stock-tontine-request|return/**` | Façades qui **délèguent** à `commercialstock` (lot 1), puis supprimées (lot 7). Web et mobile migrent vers `/api/v2/commercial-stock-requests` (demandes) et `/api/v2/commercial-stock-requests/returns` (retours) |
| `/api/v2/warehouse-stocks/positions`, `/reservations`, `/ledger`, `/lots/**`, `/transfers/**`, `/restock-order` | Conservés et regroupés sous `/api/v2/stock/` : `positions`, `positions/{articleId}` (fiche), `reservations`, `ledger`, `lots`, `transfers`, `replenishment/suggestions` |
| `/api/v1/stock-receptions/**`, `ArticlesController.makeStockEntries` | `/api/v2/stock/receptions/**` (création avec fournisseur / bon) ; `makeStockEntries` supprimé |
| `/api/v1/inventories/**`, `/api/v1/inventory-reconciliation/**` | `/api/v2/stock/counts/**` (planifier, démarrer, comptage, recomptage, décisions, approuver, passer) |
| `ArticlesController` remise à zéro | Supprimé (remplacé par un ajustement ou un inventaire) |
| — | `/api/v2/stock/suppliers/**`, `/purchase-orders/**`, `/adjustments/**`, `/reason-codes/**`, `/periods/**`, `/settings/**` |
| `/api/v1/stock/dashboard` | Enrichi (§8), même contrat `ModuleDashboardAccess` |
| `/api/v1/stock/fifo/activate` | Supprimé après reprise (FIFO obligatoire) |

### 10.2 Services

- `WarehouseStockService` → **`StockMovementEngine`** (seul écrivain des positions, lots, ledger). `FifoStockValuationService` devient interne au moteur ; suppression du repli inter-agences et des lots de comblement.
- Suppression de `syncLegacyArticleCounters`, `ArticlesService.makeStockRelease` / `reserveWarehouseQuantity` / `releaseWarehouseReservation` / `resetAllStockQuantities` / `resetStockForArticle`, `LegacyStockValuationAdapter`, `LegacyStockShadowSync`.
- `CashSaleService`, `CreditSaleService`, `TontineDeliveryService` appellent un port `inventory` (`WarehouseStockPort` : réserver, libérer, sortir) au lieu d'`ArticlesService`.
- `InventoryWarehouseGuard` → contrôle du gel **par position** dans le moteur (donc appliqué partout, y compris `commercialstock` et transferts).
- Contrôles de droits par permission (`@PreAuthorize`), plus par nom de profil.

### 10.2 bis Décisions prises à la revue de la PR 310

- **`Articles.stock_quantity` / `reserved_quantity` deviennent une projection en lecture seule** jusqu'au Lot 7 : colonnes `updatable = false` côté JPA, recalculées par le seul moteur (`ArticlesRepository.refreshStockProjection`, somme des positions de toutes les agences) après chaque mouvement. Aucun service ne les lit pour décider ; elles ne servent qu'aux écrans et rapports hérités non encore migrés.
- **Agence d'un mouvement.** Agence du document, sinon agence de l'utilisateur, sinon l'unique agence. Avec plusieurs agences et aucune indiquée, l'opération est refusée (plus de repli sur l'agence par défaut).
- **Réservations consommées.** Une livraison sort la quantité réservée pour la demande (`reservedQuantityConsumed`), puis `fulfillReservations` clôt la réservation et ne relâche que l'excédent non livré. Une ancienne demande (crédit, tontine) peut mobiliser son disponible **plus** sa propre réservation.
- **Lots = position.** Avant chaque sortie, si les lots ouverts de l'agence diffèrent de la position, le moteur les réaligne (`alignLotsForAgencyPosition`) puis consomme ; plus de « complément » implicite dans `FifoStockValuationService`.
- **Gel d'inventaire.** Il bloque les sorties et les ajustements négatifs des articles comptés ; les réceptions restent possibles pendant un comptage.
- **Écart de transfert.** La réception enregistre toute la quantité expédiée, réserve l'écart en litige (`LITIGE-<réf>`) et crée un ajustement `TRANSFER_GAP` soumis à approbation. Approuvé : la réservation est levée sans réallocation et l'écart sort du stock. Refusé : la réservation est levée et l'écart redevient disponible.
- **Revue d'inventaire.** Pas de soumission ni de passage en stock tant qu'une ligne est à recompter ou qu'un écart hors tolérance n'a pas de décision motivée (accepter ou imputer, avec magasinier).
- **Documents imprimables.** Bons et rapports du stock v2 en PDF sur un gabarit unique, rapports d'inventaire et de clôture aussi en Excel, positions et journal exportés en Excel. Détail : `stock_pdf_documents.plan.md`.
- **Indicateurs des positions.** Sorties moyennes sur 30 jours, dernière sortie, couverture et état recalculés chaque nuit (00 h 30, verrou ShedLock) et au démarrage.

### 10.3 Migrations Flyway proposées (à partir de `V072`)

| Version | Contenu |
|---|---|
| `V072__stock_suppliers_purchase_orders.sql` | `supplier`, `purchase_order`, `purchase_order_line` ; `stock_reception` + `supplier_id`, `purchase_order_id`, `delivery_note_number`, `invoice_number` ; items + quantités commandée / reçue / acceptée / refusée |
| `V073__stock_position_settings_and_transit.sql` | `warehouse_stock_position` + `in_transit_quantity`, `quarantine_quantity`, `frozen_by_count_id`, `min_quantity`, `max_quantity`, `safety_stock`, `lead_time_days`, `bin_location`, `abc_class`, et colonnes calculées `avg_daily_out_30d`, `last_out_at`, `coverage_days`, `stock_state` (§10.5) ; index `(agency_id, stock_state)`, `(agency_id, bin_location)` ; transferts + quantité reçue / écart |
| `V074__stock_reason_codes_and_adjustments.sql` | `stock_reason_code` (+ jeu initial), `stock_adjustment`, `stock_adjustment_line` ; ledger + `lot_id`, `reason_code`, `document_type`, `document_id` |
| `V075__stock_counts.sql` | `stock_count`, `stock_count_line`, `stock_count_assignment` ; reprise des `inventory` / `inventory_item` historiques en lecture (vue ou copie) |
| `V076__stock_periods_and_valuation_snapshots.sql` | `stock_period`, `stock_valuation_snapshot` ; ledger + `period_id` |
| `V077__stock_fine_grained_permissions.sql` | Permissions fines du §7 (`ROLE_PURCHASE_ORDER`, `ROLE_VALIDATE_RECEPTION`, `ROLE_STOCK_ADJUSTMENT`, `ROLE_APPROVE_STOCK_ADJUSTMENT`, `ROLE_PLAN_STOCK_COUNT`, `ROLE_COUNT_STOCK`, `ROLE_APPROVE_STOCK_COUNT`, `ROLE_CLOSE_STOCK_PERIOD`, `ROLE_REOPEN_STOCK_PERIOD`, `ROLE_STOCK_SETTINGS`) et rattachement aux profils et comptes existants. Pas de DDL |
| `V079__stock_lots_agency_not_null.sql` | Rattachement des lots sans agence (après le script de contrôle §13), `agency_id NOT NULL`, statut `QUARANTINE`, `expiry_date` |
| `V080__drop_legacy_stock_counters.sql` | **Après** la mise en production et une période d'observation : suppression de `articles.stock_quantity`, `articles.reserved_quantity` ; `article_history` et `stock_movement` renommées `*_archive` |

Chaque migration met à jour `schema-catalog.json` (Elykia IA) et, si besoin, `sql-examples.json`. Le garde-fou `check-flyway-versions.py` est respecté (pas de numéro réservé, pas de doublon). Les numéros seront ajustés si une autre PR prend `V072` avant.

### 10.4 Contrat API écran par écran

Chaque fonctionnalité visible dans une maquette a son endpoint. Préfixe `/api/v2/stock` sauf mention contraire. Les demandes et retours restent dans le module `commercialstock` (`/api/v2/commercial-stock-requests`). Colonne **Auj.** : ✅ existe tel quel, ✏️ existe à modifier, 🆕 à créer. **P** : liste paginée côté serveur (§10.6).

#### 01 · Vue d'ensemble

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Indicateurs, points d'attention, répartition, flux 6 mois, selon le profil | `GET /dashboard?agencyId&period=DAY\|WEEK\|MONTH\|YEAR` → `StockDashboardDto { kpis[], attention[] (10 max, triés par urgence), distribution, flows[] }` | — | ✏️ (`GET /api/v1/stock/dashboard`) |
| Comparaison des agences (gestionnaire) | `GET /dashboard/agencies?period` → une ligne par agence | — | 🆕 |
| File « demandes à servir » du magasinier | `GET /api/v2/commercial-stock-requests?stage=TO_PREPARE,READY,BACKORDER&size=5` | ✔ | ✏️ |

#### 02 · Stock magasin

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Liste des positions avec filtres (recherche, état, type, rayon) et tri | `GET /positions?agencyId&q&state&articleTypeId&bin&page&size&sort` → `PageResponse<PositionRowDto>` (en stock, réservé, disponible, transit, quarantaine, couverture, valeur FIFO, état, classe, rayon) | ✔ | ✏️ (`/api/v2/warehouse-stocks/positions` : liste complète, calcul en mémoire) |
| Compteurs des onglets d'état et ligne de total | `GET /positions/summary?mêmes filtres` → `{ countsByState, totals }` | — | 🆕 |
| Indicateurs (en stock, ruptures, sous le point, dormants) | inclus dans `summary` | — | 🆕 |
| Panneau article | `GET /positions/{articleId}?agencyId` → position + commandé non reçu + lots ouverts (5 premiers) | — | 🆕 |
| Export | `GET /positions/export?mêmes filtres&format=xlsx\|csv` (flux serveur) | — | 🆕 |

#### 03 · Fiche article

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| En-tête et indicateurs | `GET /articles/{id}/stock?agencyId` | — | 🆕 |
| Onglet « Par agence » | `GET /articles/{id}/positions` (une ligne par agence, borné) | — | 🆕 |
| Onglet « Lots FIFO » + contrôle lots = en stock | `GET /articles/{id}/lots?agencyId&status=OPEN\|TRANSIT\|EXHAUSTED&page` + champ `lotConsistency` dans `/stock` | ✔ | ✏️ (`/api/v1/stock/fifo/articles/{id}/lots`, non paginé) |
| Onglet « Réservations », changer la priorité | `GET /reservations?agencyId&articleId&page` ; `PATCH /reservations/{id}/priority { rank, reason }` | ✔ | ✏️ / 🆕 |
| Onglet « Mouvements » | `GET /ledger?articleId&agencyId&page` (§14) | ✔ | ✏️ |

#### 04 · Réapprovisionnement

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Suggestions par fournisseur | `GET /replenishment/suggestions?agencyId&supplierId&reason&page&sort=supplier,article` | ✔ | ✏️ (`/restock-order` : demandes en attente seulement) |
| Totaux par fournisseur, indicateurs | `GET /replenishment/suggestions/summary?agencyId` | — | 🆕 |
| Alerte « surstock dans une autre agence » | champ `transferHint` par ligne de suggestion | — | 🆕 |
| Créer les bons depuis les lignes cochées | `POST /purchase-orders/from-suggestions { lines[] }` | — | 🆕 |
| Liste des bons, filtres statut / fournisseur / dates | `GET /purchase-orders?agencyId&status&supplierId&from&to&q&page` | ✔ | 🆕 |
| Cycle du bon | `POST /purchase-orders/{id}/submit\|approve\|send\|close\|cancel` ; `GET /purchase-orders/{id}/pdf` | — | 🆕 (PDF : ✏️) |
| Indicateurs (commandé non reçu, délai réel, livraisons complètes) | `GET /purchase-orders/kpis?agencyId&period` | — | 🆕 |

#### 05 · Réception fournisseur

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Liste des réceptions | `GET /receptions?agencyId&status&supplierId&purchaseOrderId&from&to&q&page` | ✔ | ✏️ (`/api/v1/stock-receptions`) |
| Créer depuis un bon (lignes préremplies) ou libre | `POST /receptions { purchaseOrderId?, supplierId, deliveryNoteNumber, … }` | — | ✏️ (`ArticlesController.makeStockEntries`) |
| Lignes (reçu, refusé, motif, prix facturé) | `GET /receptions/{id}/lines?page` ; `PUT /receptions/{id}/lines` | ✔ | ✏️ |
| Soumettre, valider, refuser, annuler | `POST /receptions/{id}/submit\|validate\|refuse\|cancel` | — | ✏️ |
| Aperçu « à la validation » (lots, reliquats servis, dépense) | `GET /receptions/{id}/validation-preview` | — | 🆕 |

#### 06–07 · Demandes de sortie, préparation, remise

| Fonctionnalité | Endpoint (`/api/v2/commercial-stock-requests`) | P | Auj. |
|---|---|:-:|:-:|
| Liste unique crédit + tontine, filtres étape / activité / commercial | `GET ?agencyId&stage=TO_VALIDATE\|TO_PREPARE\|READY\|BACKORDER\|DELIVERED\|CLOSED&activityType&commercial&from&to&q&page` → ligne avec `coverage` (complète / partielle / plafond dépassé) | ✔ | ✏️ (`search` existe, sans étape ni couverture) |
| Compteurs des onglets, indicateurs de service | `GET /counters?agencyId` ; `GET /kpis?agencyId&period` | — | 🆕 |
| Valider en lot | `POST /bulk-validate { ids[] }` → résultat par demande | — | 🆕 |
| Prioriser un reliquat | `PATCH /{id}/priority` | — | 🆕 |
| Bon de préparation (lignes triées par rayon, lots proposés) | `GET /{id}/preparation` ; `GET /{id}/picking-list.pdf` | — | 🆕 |
| Marquer préparée (prélevé, décision d'écart : reliquat ou comptage ciblé) | `POST /{id}/prepare { lines[] }` | — | 🆕 |
| Remise avec code ou « reçu par » | `POST /{id}/deliver { handoverCode \| receivedBy }` ; mobile : `POST /{id}/handover-confirm` | — | ✏️ (`/deliver`) |

#### 08 · Retours

| Fonctionnalité | Endpoint (`/api/v2/commercial-stock-requests/returns`) | P | Auj. |
|---|---|:-:|:-:|
| Liste par étape | `GET ?agencyId&stage=TO_INSPECT\|TO_VALIDATE\|VALIDATED\|REFUSED&commercial&from&to&page` | ✔ | ✏️ |
| Contrôle ligne par ligne (bon, abîmé, périmé, décision) | `POST /{id}/inspect { lines[] }` | — | 🆕 |
| Valider (réintégration lot d'origine, quarantaine, imputation) | `POST /{id}/validate` | — | ✏️ |
| Statistiques du commercial | `GET /commercials/{username}/return-stats?days=90` | — | 🆕 |

#### 09 · Transferts

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Liste entrants / sortants | `GET /transfers?agencyId&direction=IN\|OUT\|ALL&status&from&to&page` | ✔ | ✏️ (`/api/v2/warehouse-stocks/transfers`, paginé, sans sens) |
| Indicateurs transit / écarts | `GET /transfers/kpis?agencyId&period` | — | 🆕 |
| Réception comptée avec écart | `POST /transfers/{id}/receive { lines[{ itemId, quantityReceived, reason }] }` | — | ✏️ |

#### 10–12 · Inventaires, comptage, écarts

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Campagnes | `GET /counts?agencyId&status&type&from&to&page` | ✔ | ✏️ (`/api/v1/inventories`) |
| Indicateurs (fiabilité, écarts, plan tournant) | `GET /counts/kpis?agencyId&days=90` | — | 🆕 |
| Plan tournant | `GET /counts/rotation-plan?agencyId&page` | ✔ | 🆕 |
| Sélection proposée puis planification | `POST /counts/proposal { type, agencyId }` ; `POST /counts { type, scope, date, counters, blind, recount, freeze }` | — | 🆕 |
| Démarrer (instantané + gel ciblé), annuler | `POST /counts/{id}/start\|cancel` | — | ✏️ |
| Lignes à compter (filtre à compter / comptés, rayon, recherche) — **quantité système absente en aveugle** | `GET /counts/{id}/lines?status&bin&q&page&size=50` | ✔ | ✏️ |
| Saisie colis + unités, enregistrement par ligne | `PUT /counts/{id}/lines/{lineId}/count { round, packages, units, note }` | — | ✏️ |
| Fin du comptage | `POST /counts/{id}/finish-counting` | — | 🆕 |
| Revue des écarts, décisions, recomptage | `GET /counts/{id}/discrepancies?page` ; `GET /counts/{id}/summary` ; `PUT /counts/{id}/lines/{lineId}/decision` ; `POST /counts/{id}/request-recount { lineIds[] }` | ✔ | ✏️ |
| Soumettre, approuver (passage en stock), renvoyer, PDF | `POST /counts/{id}/submit\|approve\|reject` ; `GET /counts/{id}/pdf` | — | ✏️ |

#### 13 · Ajustements

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Liste par statut, motif, origine | `GET /adjustments?agencyId&status&reasonCode&origin&from&to&page` | ✔ | 🆕 |
| Indicateurs (à approuver, démarque, premier motif) | `GET /adjustments/kpis?agencyId&period` | — | 🆕 |
| Créer, soumettre, approuver, rejeter ; photo | `POST /adjustments` ; `POST /adjustments/{id}/submit\|approve\|reject` ; `POST /adjustments/{id}/attachments` (MinIO) | — | 🆕 |

#### 14 · Journal des mouvements

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Liste filtrée (recherche, dates, type, document, article) | `GET /ledger?agencyId&articleId&q&movementType&documentType&from&to&page&sort=occurredAt,desc` | ✔ | ✏️ (`/api/v2/warehouse-stocks/ledger`) |
| Indicateurs entrées / sorties / retours / ajustements | `GET /ledger/summary?mêmes filtres` | — | 🆕 |
| Export | `GET /ledger/export?mêmes filtres&format` (flux serveur) | — | 🆕 |

#### 15 · Clôture

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Périodes | `GET /periods?agencyId&page` | ✔ | 🆕 |
| Liste de contrôle, valorisation provisoire | `GET /periods/{id}/checklist` ; `GET /periods/{id}/valuation` | — | 🆕 |
| Ouvrir la clôture, clôturer, rouvrir, rapport | `POST /periods/{id}/start-closing\|close\|reopen` ; `GET /periods/{id}/report.pdf` | — | 🆕 |

#### 16 · Paramètres

| Fonctionnalité | Endpoint | P | Auj. |
|---|---|:-:|:-:|
| Seuils par article (édition en lot), seuils proposés | `GET /positions/thresholds?agencyId&q&page` ; `PUT /positions/thresholds { rows[] }` ; `POST /positions/thresholds/proposal` | ✔ | 🆕 |
| Contrôles et tolérances | `GET\|PUT /settings?agencyId` (valeurs entreprise + surcharge agence) | — | 🆕 |
| Motifs | `GET\|POST\|PUT /reason-codes` | — | 🆕 |
| Fournisseurs | `GET /suppliers?q&page` ; `POST\|PUT /suppliers` | ✔ | 🆕 |

### 10.5 Données calculées nécessaires aux écrans

Trier ou filtrer une liste paginée exige que la valeur soit **en base**, pas calculée en Java sur la page. D'où :

| Donnée | Où | Mise à jour |
|---|---|---|
| `stock_state` (rupture, à commander, réservé, surstock, dormant, gelé, normal) | `warehouse_stock_position` | par le moteur à chaque mouvement de la position |
| `avg_daily_out_30d`, `last_out_at`, `coverage_days` | `warehouse_stock_position` | `last_out_at` par le moteur ; moyenne et couverture par un job nocturne (`CronManager`), puis recalcul de `stock_state` |
| Valeur FIFO de la position | vue SQL `warehouse_position_value` (somme des lots ouverts de l'agence) | à la lecture, jointe à la requête paginée |
| Commandé non reçu | vue SQL sur `purchase_order_line` | à la lecture |
| Compteurs d'étape des demandes, retours, inventaires | requêtes `GROUP BY` dédiées (`/counters`, `/summary`) | à la lecture |

### 10.6 Pagination

**Listes paginées côté serveur (obligatoire).** Positions, lots d'un article, réservations, journal, suggestions de réapprovisionnement, bons de commande, réceptions et leurs lignes, fournisseurs, demandes de sortie, retours, transferts, campagnes d'inventaire, plan tournant, lignes de comptage, écarts, ajustements, périodes, seuils. Ce sont toutes les listes qui grossissent avec le temps ou avec le catalogue.

**Listes non paginées (bornées, donc volontairement complètes).** Agrégats du tableau de bord ; points d'attention (10 au plus, avec un lien « tout voir » vers la liste paginée) ; positions d'un article par agence ; comparaison des agences ; lignes d'un document de sortie, retour, transfert ou ajustement (plafond de 200 lignes contrôlé à la création) ; motifs ; liste de contrôle de clôture.

**Contrat backend.**
- Paramètres Spring `page` (base 0), `size`, `sort`. Taille par défaut 20, tailles proposées 20 / 50 / 100, maximum 100 imposé globalement (`spring.data.web.pageable.max-page-size: 100`) ; `@PageableDefault` donne le tri par défaut de chaque liste.
- Tri sur une **liste blanche** de propriétés par endpoint ; une propriété inconnue renvoie 400 (pas de tri libre sur des champs internes).
- Réponse : le mode `VIA_DTO` est déjà actif (`OptimizeElykiaCoreApplication`), une `Page` sort donc en `{ content, page: { size, number, totalElements, totalPages } }` dans `Response.data`. Les nouveaux endpoints renvoient explicitement ce format via un `PageResponse<T>` partagé (module `shared`, `web/`), pour ne pas dépendre de la sérialisation implicite.
- Filtres dans la requête SQL (JPQL avec paramètres facultatifs typés `CAST(:x AS String)`, cf. `systemPatterns.md`), jamais un `findAll()` filtré en Java. La requête de comptage (`countQuery`) est écrite à la main dès qu'il y a une jointure.
- Totaux, compteurs d'onglets et indicateurs viennent d'un endpoint `/summary` ou `/counters` qui reçoit **les mêmes filtres** : ils ne se calculent jamais en additionnant la page affichée.
- Export : endpoint dédié en flux (`StreamingResponseBody`), jamais en bouclant sur les pages côté navigateur.
- Index créés avec les migrations : ledger `(agency_id, occurred_at DESC)`, `(agency_id, article_id, occurred_at DESC)`, `(document_type, document_id)` ; positions `(agency_id, stock_state)` ; demandes et retours `(agency_id, status, created_at DESC)` ; lignes de comptage `(count_id, status, bin_location)`.
- Le journal peut dépasser le million de lignes : pagination par décalage limitée à 10 000 lignes (au-delà, l'écran demande de resserrer les dates) ; une pagination par curseur (`occurredAt`, `id`) est prévue pour l'export et le mobile.

**Contrat frontend.**
- Type `ElyPage<T>` dans `shared/models` aligné sur la forme `VIA_DTO`. Le type actuel `Page<T>` (`shared/models/page.model.ts`) attend l'ancienne forme `PageImpl` (`totalElements` à la racine) : **vérifier au lot 2** quels écrans lisent encore cette forme et les migrer.
- Nouveau composant `ely-paginator` dans `shared/ui` (« 1–20 sur 348 », taille 20 / 50 / 100, pages avec ellipse), posé dans le pied de `ely-data-table` via un emplacement `[elyTableFooter]`. Les maquettes en montrent le rendu.
- Page, taille, tri et filtres vivent dans les paramètres d'URL : le retour arrière garde la position, un lien se partage. Changer un filtre remet la page à 0 ; la recherche attend 300 ms après la frappe.
- Écran de comptage : 50 lignes par page, enregistrement à chaque ligne (changer de page ne perd rien), filtre « à compter » par défaut.

**Mobile.** Les listes du commercial lisent SQLite : pagination locale (`LIMIT` / `OFFSET`, défilement infini). La synchronisation descendante utilise un curseur `updatedSince` + page, pas un chargement complet.

---

## 11. Mobile

- **Commercial (existant).** Formulaires de demande et de retour unifiés (crédit / tontine dans un même écran, avec un sélecteur d'activité) branchés sur `/api/v2/commercial-stock-requests` (et `/returns`), toujours local-first. Le retour gagne l'état déclaré par ligne (bon / abîmé). Montée de schéma SQLite et des trois fichiers de version (règle `mobile-version-bump`).
- **Magasinier (nouveau, facultatif, lot 6).** Comptage d'inventaire sur téléphone (scan code-barres si les articles en portent, sinon recherche) et préparation des demandes. Local-first : comptage hors ligne, envoi à la synchronisation. À confirmer selon l'équipement du magasin (§14).

---

## 12. Plan de mise en œuvre par lots

| Lot | Contenu | Dépend de | Priorité |
|---|---|---|---|
| **1. Une seule vérité** | Les endpoints hérités de demandes / retours délèguent à `commercialstock` ; ventes comptant (`CASH_SALE`), crédit magasin, tontine passent par le moteur ; inventaire actuel scopé agence et branché sur positions + ledger ; suppression des écritures `Articles` ; lecteurs (`bi`, espace client, comptant) sur positions ; script de contrôle et de réalignement positions / lots / ledger. Tests d'intégration « aucun chemin n'écrit `Articles.stock_quantity` ». | — | **Avant janvier 2027** |
| **2. Moteur et journal** | `StockMovementEngine`, gel par position, suppression repli inter-agences et lots de comblement, ledger unique (`V074` partie ledger), socle de pagination (§10.6 : `PageResponse`, `ElyPage<T>`, `ely-paginator`, état d'URL), `GET /api/v2/stock/positions` paginé en SQL (remplace le `findAll()` en mémoire), écran Journal, écran Stock magasin, fiche article. | 1 | **Avant janvier 2027** |
| **3. Entrées** | Fournisseurs, bons de commande, réceptions avec écarts, suggestions de réapprovisionnement, seuils par agence (`V072`, `V073`). | 2 | Haute |
| **4. Inventaires et ajustements** | `StockCount` (complet, tournant, ciblé, aveugle, second comptage, tolérances), ajustements motivés, référentiel de motifs (`V074`, `V075`). | 2 | Haute |
| **5. Sorties, retours, transferts** | Préparation / remise, contrôle des retours avec quarantaine et lot d'origine, transferts avec transit et écarts. Mobile commercial unifié. | 2 | Moyenne |
| **6. Pilotage et clôture** | Tableau de bord enrichi, périodes et instantanés (`V076`), rapport mensuel du stock, BI rebranchée. Mobile magasinier (option). | 3, 4, 5 | Moyenne |
| **7. Nettoyage** | Suppression des services, endpoints et écrans hérités, `V079`, puis `V080` après observation en production. | 6 + observation | Après production |

Chaque lot : changelog par composant, guide utilisateur (pages magasinier, chef magasinier, gestionnaire) + index RAG, `schema-catalog.json`, memory-bank, tests (unitaires + intégration Testcontainers sur les chemins de mouvement).

---

## 13. Reprise des données et risques

**Avant la mise en production**, un script de contrôle (lecture seule, livré au lot 1) compare pour chaque agence et article : position `on_hand`, somme des lots ouverts, solde du ledger, `Articles.stock_quantity`. Il produit un rapport des écarts. Le réalignement se fait **par un inventaire complet de démarrage** par agence (recommandé), pas par un script qui choisirait arbitrairement une des sources.

| Risque | Parade |
|---|---|
| Positions déjà fausses en recette à cause de D1–D6 | Script de contrôle + inventaire complet de démarrage |
| Lots sans agence ou sans prix | Rattachement par réception d'origine ; à défaut agence par défaut, signalés dans le rapport ; prix manquants saisis par le GES avant `V079` |
| Mobile en circulation sur les anciens endpoints | Façades conservées jusqu'au lot 7 ; contrôle de version APK au login |
| Charge de travail magasin (second comptage, contrôle des retours) | Seuils de tolérance paramétrables ; aveugle et second comptage désactivables par agence |
| Clôture qui bloque une saisie légitime en retard | Réouverture ADM motivée ; ou mouvement daté du jour avec référence à la période |

---

## 14. Questions métier ouvertes

1. **Agences.** Combien d'agences avec un magasin physique au démarrage en janvier 2027 ? Une agence peut-elle n'avoir aucun magasin (servie par une autre) ?
2. **Fournisseurs.** Faut-il gérer un référentiel fournisseurs et des bons de commande envoyés, ou seulement tracer le fournisseur sur la réception ? Qui passe les commandes aujourd'hui (gestionnaire, direction) ?
3. **Validation des réceptions.** Garde-t-on la validation par le gestionnaire, ou la confie-t-on au chef magasinier avec un plafond au-delà duquel le gestionnaire valide ?
4. **Seuils.** Les seuils mini / max sont-ils connus par article ? Sinon, accepte-t-on un calcul automatique (consommation moyenne × délai + sécurité) avec un délai fournisseur par défaut (lequel ?) ?
5. **Inventaire pendant l'activité.** Pendant un comptage, bloque-t-on les sorties des articles comptés (proposition) ou laisse-t-on vivre le magasin en corrigeant par les mouvements survenus ?
6. **Comptage à l'aveugle et second comptage.** À activer par défaut ? Qui fait le second comptage s'il n'y a qu'un magasinier dans l'agence ?
7. **Tolérances.** Quel écart est acceptable sans second comptage (par exemple 1 unité ou 2 % de la ligne, et 5 000 F) ? À partir de quelle valeur nette le gestionnaire doit-il approuver ?
8. **Dette magasinier.** L'imputation d'un manquant au magasinier reste-t-elle la règle ? Avec un seuil ? Et pour un manquant de transfert : imputé au magasin d'origine, au transporteur, ou en perte ?
9. **Retours abîmés.** Un article retourné abîmé est-il imputé au commercial, passé en perte, ou revendu à prix réduit ?
10. **Dates limites.** Les produits alimentaires ont-ils des dates de péremption à suivre par lot (FEFO plutôt que FIFO) ?
11. **Emplacements.** Le magasin a-t-il des rayons ou zones nommés ? Utile pour l'inventaire tournant et la préparation.
12. **Codes-barres.** Les articles portent-ils un code-barres exploitable ? Le magasin a-t-il un téléphone ou une douchette ?
13. **Clôture.** Date limite de clôture mensuelle (le 5 ?) et qui clôture (gestionnaire, direction) ?
14. **Plafond par commercial.** Faut-il limiter la valeur de stock confiée à un commercial (crédit / tontine) ?
15. **Valorisation.** Confirme-t-on le FIFO obligatoire (retrait du mode prix catalogue) dès la mise en production ?
16. **Inventaire de démarrage.** Peut-on organiser un inventaire complet par agence juste avant la bascule de janvier 2027 ?
