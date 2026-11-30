---
name: Refonte du module Vente
overview: Refonte métier du module Vente d'ELYKIA (ventes à crédit des commerciaux, distribution mobile hors ligne, vente comptant à la caisse, commandes, retours et annulations, recouvrement, clôture journalière), dans la continuité de la refonte du stock (PR 309/310). Livrable 1 = ce plan, à valider avant les maquettes HTML de docs/maquettes/vente/ (web uniquement ; alignement mobile reporté).
status: Lots 1 à 6 implémentés. Lot 7 non exécuté : le stock mensuel est encore lu par les écrans stock, les dettes et la clôture mensuelle. Lot 9 spécifié. Flyway vente jusqu'à V086.
branch: migration/sale-redesign-maquettes
maquettes: docs/maquettes/vente/
---

# Refonte du module Vente

> **Statut : lots 1 à 6 implémentés** (stock continu, point de vente, registre, demandes, balance âgée, clôture du jour `V086`). Le lot 7 ne supprime pas encore le stock mensuel : la fiche stock, les dettes, l'export tontine et la clôture mensuelle le lisent. Le lot 9 (§11) remplace le « litige de synchronisation » par un historique des échecs. Les maquettes mobiles sont reportées (§10, lot 8).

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
| Vente (agrégat) | `Credit` (table `credit`), `CreditArticles`, `SaleType {CREDIT, CASH, TONTINE}`, `SaleLifecyclePolicy` (`CreditSalePolicy`, `CashSalePolicy`, `TontineSalePolicy`) | Une seule entité porte crédits, ventes comptant et ventes tontine. Statuts `CREATED → VALIDATED → INPROGRESS → (DELIVERED) → ENDED / SETTLED`, + `MERGED`, `CANCELLED` | ~60 colonnes dont des indicateurs dénormalisés (`riskLevel`, `paymentRegularityScore`, `customerSegment`…) jamais pilotés |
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
| Pilotage | `SaleModuleDashboardController` (`/api/v1/sale/dashboard`), `SaleNavigationProvider`, `CreditListSummaryService` | 4 indicateurs (ventes, retards, en cours, part en retard), points d'attention retards | Mélange les types de vente ; aucun indicateur de recouvrement ni de caisse |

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
| C1 | Une vente comptant **exige un commercial rattaché au client** et passe par une demande de sortie à son nom | Impossible de vendre à un client de passage ; la vente gonfle le stock « pris » du commercial (`quantityTaken` + `quantitySold`) alors qu'il n'a rien pris |
| C2 | **Double comptage de l'encaissement** : `CashSalesRegisterService.recordCashSaleReceipt` (caisse) **et** `recordInitialSaleRecovery` → `CreditCollectionEvent` → `DailyReportEventListener` ajoute le montant au « à verser » du commercial | Le commercial doit verser un argent encaissé par la caisse ; le total encaissé de l'agence est surévalué (à confirmer sur les données de recette) |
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
4. **Contrôles avant, pas après.** Plafonds (client, commercial), prix et remises vérifiés à la vente — y compris hors ligne, sur un instantané daté — et rejoués au serveur. Un refus 400 à la synchronisation d'une vente est un **échec** : le téléphone garde le message, le commercial corrige et resynchronise. Le serveur en garde l'historique (lot 9). Personne n'accepte ni ne refuse cet échec.
5. **Séparation des rôles.** Celui qui vend ne valide pas sa remise, son annulation ni sa clôture de caisse.
6. **Clôture journalière par agence.** Chaque jour : journées des commerciaux, sessions de caisse, échecs de synchronisation du jour (lecture), demandes en attente. Une journée close interdit les saisies antidatées sans régularisation motivée (règle déjà posée pour le stock commercial).
7. **Pilotable.** Indicateurs de vente, de risque (balance âgée, PAR30), de recouvrement et de caisse ; points d'attention avec lien vers l'écran qui permet d'agir.
8. **Paginé côté serveur** (`PageResponse`, `ely-paginator`, état dans l'URL), comme le stock v2.

---

## 5. Processus cibles

Abréviations : **COM** commercial, **CR** chef de recouvrement (`RECOVERY_MANAGER`), **CAI** caissier (`CASHIER`), **SEC** secrétaire, **GES** gestionnaire, **MAG / CM** magasinier / chef magasinier, **ADM** administrateur.

### 5.1 Vente à crédit depuis le magasin (web)

- **Étapes.** SEC ou GES saisit (client, articles, mise, acompte, objet) → `CREATED` ; contrôle automatique (plafond client, unicité par objet, remise) ; GES valide → `VALIDATED` (réservation magasin, nouveau) ; MAG remet (demande de sortie v2 « reçu par ») → `INPROGRESS` (sortie moteur, comme aujourd'hui).
- **Contrôles.** Plafond d'encours client ; remise au-delà du seuil → approbation ; disponible de l'agence ; le saisisseur ne valide pas.
- **Indicateurs.** Crédits en attente de validation (âge), délai saisie → remise, montant moyen, marge.

### 5.2 Distribution par le commercial (mobile, hors ligne)

- **Étapes (téléphone).** COM choisit le client (portefeuille actif) → panier depuis **Mon stock** (activité CREDIT) → conditions (mise, acompte, durée) → récapitulatif avec plafonds → signature / code de consentement → reçu → vente `PENDING_SYNC` en local, stock local décrémenté.
- **Étapes (serveur, à la synchronisation).** Rejeu idempotent (référence générée sur le téléphone) → consommation FIFO du stock continu → crédit `INPROGRESS`. En cas de refus (HTTP 400) : la réponse et son message restent ceux du téléphone. Le commercial corrige la vente selon cette erreur et resynchronise. Le serveur ajoute une ligne à l'historique des échecs (lot 9). La vente locale n'est pas comptée tant qu'elle n'est pas acceptée.
- **Contrôles hors ligne (instantané daté, rejoués au serveur).** Stock du commercial (version de l'instantané), prix selon `CREDIT_SALE_PRICE_SOURCE` (le prix vient de la couche ; le commercial ne le saisit pas), remise dans la limite autorisée hors ligne, plafond d'encours client (instantané) et du commercial, unicité du crédit en cours.
- **Indicateurs.** Ventes du jour (nombre, montant), échecs de synchronisation du jour, ventes non synchronisées depuis plus de 24 h, stock du commercial restant (valeur, jours de couverture).

### 5.3 Vente comptant à la caisse

- **Étapes.** CAI ouvre **sa** session (agence, fond de caisse compté) → point de vente : client (fiche ou **client comptoir** sans fiche), articles du **stock magasin de l'agence** (prix magasin, conditionnements, prix gros), remise éventuelle, mode(s) de paiement (espèces, Mobile Money, mixte) → encaissement → ticket numéroté → `PAID_AWAITING_DELIVERY` (réservation `CASH_SALE`) → MAG remet au client (bon de remise) → `SETTLED` (sortie moteur). Plus de demande de sortie au nom d'un commercial ni de passage par son stock.
- **Clôture de session.** Billetage, Mobile Money rapproché, écart motivé, remise au coffre ou versement → **Z de caisse** (PDF) ; validation par GES si écart > seuil.
- **Contrôles.** Session ouverte obligatoire (plus d'ouverture automatique) ; une session par caissier et par agence ; `@PreAuthorize(ROLE_CASH_REGISTER_SALE)` ; aucune écriture dans la journée d'un commercial (correction C2) ; échec d'écriture caisse = échec de la vente (correction C5) ; commission commerciale éventuelle (si le client appartient à un portefeuille) calculée à part, sans encaissement.
- **Indicateurs.** Chiffre du jour par mode de paiement, panier moyen, ventes payées non remises (âge), écarts de caisse, remises accordées.

### 5.4 Commandes clients

- **Étapes.** Client (espace client) ou COM crée → `PENDING` ; GES accepte → `ACCEPTED` + **réservation** (magasin ou demande de sortie au commercial, au choix) ; marchandise disponible chez le commercial → `READY` (nouveau) ; vente → `SOLD` (distribution) ; refus / annulation motivés.
- **Indicateurs.** Taux de transformation, délai acceptation → vente, commandes acceptées non servies (âge).

### 5.5 Annulations, retours et remises

| Cas | Qui demande | Qui valide | Effet |
|---|---|---|---|
| **Annulation** d'une vente sans encaissement (erreur de saisie, client absent) | COM (mobile) ou SEC | GES | Vente `CANCELLED`, stock restauré dans la **couche d'origine** (`CommercialStockFacade` restauration idempotente) ou au magasin |
| **Retour client** après encaissement (article défectueux, échange) | COM ou CAI | GES | Avoir sur le crédit (réduction du reste dû) ou remboursement caisse ; article en quarantaine via le retour contrôlé v2 |
| **Remise** au-delà du seuil hors ligne | COM / CAI | GES (CR pour les remises de recouvrement) | Prix ligne figé, motif tracé, indicateur « remises » |
| **Annulation en masse** (outil existant) | GES / ADM | ADM | Conservée, réservée aux régularisations de fin de mois |
| **Fusion de crédits** (existant, `MERGED`) | GES | GES | Conservée, tracée dans la fiche |

### 5.6 Recouvrement et retards

- **Balance âgée** (SQL, paginée) : à jour, 1–7 j, 8–30 j, 31–90 j, > 90 j, par commercial, localité, chef de recouvrement ; **PAR30** (encours en retard > 30 j ÷ encours total).
- **Actions.** Relance (appel, visite) avec **promesse de paiement** datée (nouveau), réaffectation (relais de portefeuille existant), restructuration de mise (`change-daily-stake`, avec validation GES et historique), passage en contentieux / dette (`DebtService`), contrôle terrain (`carnet`).
- **Rôles.** CR pilote son plan terrain ; GES décide restructuration et passage en perte.
- **Indicateurs.** Taux de recouvrement du jour (encaissé ÷ mises attendues), PAR30, promesses tenues, retards entrants / sortants de la semaine, écarts de carnet.

### 5.7 Clôture journalière des ventes

- **Par agence, chaque soir** (GES) : liste de contrôle — journées des commerciaux versées, sessions de caisse closes, ventes payées non remises, échecs de synchronisation du jour (information), demandes d'annulation / remise en attente, ventes non synchronisées.
- **Effet.** Journée `CLOSED` : ventes et encaissements de la date figés ; une saisie tardive devient une **régularisation** datée du jour avec référence (permission dédiée), comme les ventes oubliées du stock continu.
- **Rapport.** PDF « Clôture des ventes du jour » (ventes par type, encaissements par canal, écarts).

---

## 6. Rôles et droits

| Action | COM | CR | CAI | SEC | GES | ADM |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Distribuer (mobile) sur son stock | ✓ | | | | | |
| Saisir un crédit magasin | | | | ✓ | ✓ | ✓ |
| Valider un crédit magasin | | | | | ✓ | ✓ |
| Vendre en caisse | | | ✓ | ✓ | ✓ | ✓ |
| Ouvrir / clôturer sa session de caisse | | | ✓ | | ✓ | ✓ |
| Valider un écart de caisse | | | | | ✓ | ✓ |
| Accorder une remise sous le seuil | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Approuver une remise au-delà du seuil | | | | | ✓ | ✓ |
| Demander une annulation / un retour client | ✓ | | ✓ | ✓ | ✓ | |
| Approuver une annulation / un retour client | | | | | ✓ | ✓ |
| Consulter l'historique des échecs de synchronisation | | | | | ✓ | ✓ |
| Restructurer une mise | | ✓ (demande) | | | ✓ | ✓ |
| Enregistrer relance / promesse | ✓ | ✓ | | | ✓ | |
| Clôturer la journée des ventes | | | | | ✓ | ✓ |
| Rouvrir une journée | | | | | | ✓ |

Permissions proposées (contrôlées par `@PreAuthorize`, jamais par nom de profil) : `ROLE_SALE_DISCOUNT_APPROVE`, `ROLE_SALE_CANCEL_REQUEST`, `ROLE_SALE_CANCEL_APPROVE`, `ROLE_SALE_DAY_CLOSE`, `ROLE_SALE_DAY_REOPEN`, `ROLE_SALE_SETTINGS`, `ROLE_RECOVERY_PROMISE`. `ROLE_SALE_SYNC_DISPUTE` a été posée avec le lot 4 pour décider un litige : le lot 9 la retire de l'écran. La lecture de l'historique passe par `ROLE_CONSULT_CREDIT`. Existantes conservées : `ROLE_CASH_REGISTER_SALE`, `ROLE_CASH_REGISTER_MANAGE`, `ROLE_VALIDATE_CREDIT`, `ROLE_CANCEL_RECOVERY`, `ROLE_ASSIGN_CREDIT_COLLECTOR`, `ROLE_KPI_FINANCIER_*`. `CashSalesRegisterService.canSellAtCashRegister / canManageCashRegister` sont remplacés par des `@PreAuthorize`.

---

## 7. Pilotage : tableau de bord et indicateurs

Tableau de bord du module (maquette `01`), adapté au profil (GES, CR, CAI) et à l'agence.

| Indicateur | Définition | Cible / alerte (à confirmer) |
|---|---|---|
| Ventes de la période | Montant et nombre par type (crédit, distribution, comptant, tontine) | Tendance vs période précédente |
| Marge brute | Σ (prix − coût de couche FIFO) | — |
| Encours | Σ reste dû des crédits en cours | — |
| PAR30 | Encours en retard > 30 j ÷ encours | ≤ 5 % |
| Balance âgée | Encours par tranche de retard | Tranche > 90 j en rouge |
| Taux de recouvrement du jour | Encaissé ÷ mises attendues | ≥ 90 % |
| Promesses tenues | Promesses honorées ÷ promesses échues | — |
| Caisse | Chiffre du jour par mode, sessions ouvertes, écarts | Écart ≠ 0 en orange |
| Ventes payées non remises | Ventes comptant `PAID_AWAITING_DELIVERY` | Âge > 24 h en orange |
| Litiges de synchronisation | Ouverts, âge, montant | Âge > 48 h en rouge |
| Remises | Montant des remises ÷ ventes | ≤ seuil paramétré |
| Commandes | Taux de transformation, acceptées non servies | — |
| Clôture | Journée précédente close ? | Non close à 10 h en orange |

Points d'attention (`ely-attention-list`) du plus urgent au moins urgent, chacun avec un lien d'action.

---

## 8. Écrans et maquettes

Maquettes dans `docs/maquettes/vente/` (après validation), sur le modèle de `docs/maquettes/stock/` : pages HTML autonomes, navigation 3 colonnes construite par un `assets/shell.js`, feuille `assets/vente.css` aux noms des tokens `--ely-*`, charte marine `#0a2472` (skill PDF Elykia), langage « rapport v2 » (Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle), composants `shared/ui` (`ely-page-header`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel`, `ely-pill`, `ely-segmented`, `ely-empty-state`, `ely-paginator`), bandeau « Maquette — simuler le profil » (`?profil=GES|CR|CAI|SEC`). Jamais « domaine » : « module » et « fonctionnalités ». Chiffres fictifs.

### 8.1 Menu du module Ventes & Recouvrement (colonne de droite)

| Section | Fonctionnalité | Route proposée | Profils |
|---|---|---|---|
| — | Vue d'ensemble | `/sales` | tous |
| Ventes | Liste des ventes (tous types) | `/sales/list` (l'ancien `/credit/list` reste) | SEC, GES, CR |
| | Nouvelle vente à crédit | `/sales/new` | SEC, GES |
| | Commandes | `/sales/orders` (déplacé depuis Clients, lien conservé) | SEC, GES |
| | Articles vendus | `/credit/articles-vendus` | GES |
| Caisse | Point de vente | `/sales/pos` | CAI, SEC, GES |
| | Sessions de caisse | `/sales/pos/sessions` | CAI, GES |
| À traiter | File de travail (remises, annulations, retours) et historique des échecs de synchronisation (lecture) | `/sales/inbox` | GES |
| Recouvrement | Portefeuille et balance âgée | `/sales/portfolio` | GES, CR |
| | Retards | `/credit/late` (refondu) | GES, CR |
| | Recouvrements | `/credit/recouvrements` | GES, CR |
| | Écarts de carnet, Dettes, Transfert ventes, Ancien portefeuille | routes actuelles | inchangés |
| Contrôle | Clôture du jour | `/sales/day-close` | GES |
| Réglages | Paramètres des ventes | `/sales/settings` | GES, ADM |

« Rattrapages » rejoint la régularisation du stock commercial (module Stock, déjà refondu). « Annulation ventes » (en masse) passe dans « À traiter » comme outil d'administration.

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
| `08-a-traiter.html` | File de travail | Onglets : remises à approuver, annulations / retours clients. L'onglet « litiges » de la maquette est abandonné (lot 9) : à la place, un historique des échecs de synchronisation, sans accepter ni refuser. |
| `09-portefeuille.html` | Portefeuille et balance âgée | Balance par tranche × commercial / localité / chef de recouvrement, PAR30, tendance, détail cliquable |
| `10-retards.html` | Retards et relances | Liste paginée par tranche, dernière relance, promesse en cours, actions (relancer, promesse, restructurer, contentieux, contrôle terrain) |
| `11-cloture.html` | Clôture du jour | Liste de contrôle par agence (§5.7), écarts, bouton clôturer, PDF |
| `12-parametres.html` | Paramètres des ventes | Prix des distributions (`CREDIT_SALE_PRICE_SOURCE`), seuils de remise (hors ligne / approbation), plafonds d'encours, reçus (`SHOW_RECEIPT_UNIT_PRICE`, prix comptant), seuils d'écart de caisse, heure de clôture |

| `13-distribution.html` | Suivi de la distribution (côté gestionnaire) | Par commercial : stock sorti restant (valeur, couverture), ventes du jour et de la période, prix appliqués (source `CREDIT_SALE_PRICE_SOURCE`, écarts au catalogue), remises, ventes non synchronisées depuis plus de 24 h, échecs de synchronisation du jour ; panneau du commercial avec ses dernières distributions et l'écart stock mensuel ↔ stock continu pendant la transition |

### 8.3 Mobile : pas de maquette dans ce livrable

Les maquettes de ce livrable sont **uniquement web**. La distribution mobile reste dans l'analyse (§2.4, §3.4, §5.2) et dans les écarts backend (§9) : le contrat de synchronisation (`PATCH /api/v1/credits/distribute-articles`, référence idempotente, motifs de refus) doit rester compatible avec l'application actuelle. L'alignement des écrans mobiles (accueil ventes, nouvelle distribution, récapitulatif et reçu, ventes refusées, fin de journée) est une **étape ultérieure** (§10, lot 8), à traiter après la validation des écrans web.

---

## 9. Écarts avec le backend

### 9.1 API

| Besoin | Existant | Écart |
|---|---|---|
| Liste des ventes typée, paginée | `POST /api/v1/credits/fetch` (Pageable), `list-summary` | `GET /api/v2/sales?type=&status=&…` + `/summary` (`PageResponse`, tri en liste blanche) |
| Distribution sur stock continu | `PATCH /api/v1/credits/distribute-articles` | Même contrat, implémentation sur `CommercialStockFacade.consume` ; réponse enrichie (motif de refus typé) |
| Échecs de synchronisation | `sync-errors` sur le téléphone seulement | Lot 4 a livré `GET/POST /api/v2/sales/sync-disputes` et une décision. Le lot 9 le remplace par `GET /api/v2/sales/sync-failures` (lecture) et un intercepteur qui enregistre les HTTP 400 des ventes synchronisées. |
| Point de vente | `POST /api/v1/credits` (type `CASH`) | `POST /api/v2/cash-sales` (`@PreAuthorize`), client comptoir, paiements multiples |
| Sessions de caisse | `/api/v1/cash-sales-register/{current,open,close,report}` | Par caissier et agence ; billetage ; validation d'écart ; Z PDF |
| Remises, annulations, retours clients | `cancel-cash`, annulation en masse | `/api/v2/sales/{id}/discount-requests`, `/cancel-requests`, `/customer-returns` + décisions |
| Balance âgée, retards | `/api/v1/credits/late*` (mémoire) | `GET /api/v2/sales/portfolio/aging` (SQL), `/late` paginé |
| Promesses de paiement | — | `/api/v2/sales/{id}/promises` |
| Clôture du jour | — | `GET /api/v2/sales/day-closures/{agency}/{date}` (contrôles) + `POST …/close` |
| Tableau de bord | `/api/v1/sale/dashboard` | Indicateurs §7, ventilation par type |

### 9.2 Services

- `CreditSaleService.distributeArticlesV2`, `CashSaleService`, `SaleCancellationService`, `StockReturnService`, `RattrapageCreditService` : remplacer les écritures `CommercialMonthlyStock*` par `CommercialStockFacade` ; `CommercialMonthlyStock` devient une projection en lecture (puis disparaît, comme `Articles.stockQuantity` pour le magasin).
- `CashSaleService` : supprimer `createValidatedCashSaleRequest` et `handleStockCommercialForCashSale` ; sortie par demande de remise magasin v2 liée à la vente ; `recordInitialSaleRecovery` ne publie plus d'événement vers le rapport du commercial (C2) ; caisse obligatoire et transactionnelle (C5).
- `CashSalesRegisterService` : session par `(agency_id, cashier_username)`, plus d'ouverture automatique, modes de paiement.
- `CreditLateService` : requêtes SQL paginées ; balance âgée calculée en base.
- `CreditEnrichmentService` : brancher `riskLevel` sur la balance âgée ou retirer les colonnes non utilisées (décision §13).
- Mobile : voir §10.

### 9.3 Migrations Flyway proposées

Dernière migration avant la refonte Vente : `V078` ; `V079`–`V080` sont réservées au Lot 7 du stock ; `V052`–`V061` à `main`.

| Migration | Contenu | État |
|---|---|---|
| `V081__cash_register_one_open_session_per_cashier.sql` | Une seule session ouverte par `(agency_id, cashier_username)` | Livrée (lot 1) |
| `V082__cash_desk_channel_and_payments.sql` | `credit.sale_channel`, client comptoir, code de reçu, remise, table `cash_register_payment` | Livrée (lot 2) |
| `V083__sale_requests.sql` | `sale_discount_request`, `sale_cancel_request`, `sale_customer_return` (+ lignes) | Livré (lot 4) |
| `V084__sale_sync_disputes.sql` | `sale_sync_dispute` | Livré (lot 4), retiré de l'écran par le lot 9 |
| `V085__recovery_promises_and_aging.sql` | `recovery_promise`, index de la balance âgée | Livré (lot 5) |
| `V086__sale_day_closure.sql` | `sale_day_closure`, `sale_day_regularization` | Livré (lot 6) |
| `V087__sale_sync_failures.sql` | `sale_sync_failure`, historique append-only | À faire (lot 9) |

Chaque DDL met à jour `backend/src/main/resources/ai/schema-catalog.json`.

---

## 10. Mobile (étape ultérieure)

> Hors du livrable de maquettes actuel (web uniquement). À reprendre après la validation des écrans web. D'ici là, toute évolution backend garde le contrat de synchronisation actuel compatible ; les nouveaux champs (motif de refus typé, version d'instantané) sont facultatifs pour les téléphones déjà en circulation.

- **Distribution.** Prix lu sur la couche (plus de recalcul au prix catalogue en modification) ; modification et suppression ajustent le **stock du commercial** (pas `article.stockQuantity`) ; référence d'opération générée sur le téléphone (idempotence) ; instantané de stock et de plafonds **versionné et daté** ; état `Refusée` avec motif reçu du serveur.
- **Fin de journée.** Récapitulatif signé avant versement (m5).
- **Local-first conservé** : toute vente s'écrit d'abord en SQLite ; l'API n'est utilisée qu'à la synchronisation (règle `mobile-local-first-architecture`), filtre `commercialUsername`.
- Montée de schéma SQLite + version dans `package.json`, `environment.ts`, `environment.prod.ts` (règle `mobile-version-bump`).

---

## 11. Mise en œuvre par lots

| Lot | Contenu | Dépend de | Priorité |
|---|---|---|---|
| **1. Un seul stock, une seule caisse** | Vente / annulation / retour / rattrapage sur `CommercialStockFacade` ; `CREDIT_SALE_PRICE_SOURCE` appliqué ; caisse : correction du double comptage (C2), sessions par caissier et agence, `@PreAuthorize`, écriture caisse transactionnelle ; script de contrôle stock mensuel ↔ stock continu | Stock v2 (fait) | **Avant janvier 2027** |
| **2. Point de vente** | Vente comptant sans commercial, client comptoir, paiements multiples, remise magasin directe, Z de caisse (`V082`) | 1 | **Livré** |
| **3. Liste, fiche et pilotage** | `/api/v2/sales` paginé, fiche vente, tableau de bord, écrans `/sales` (l'ancien `/credit` reste) | 1 | **Livré** |
| **4. Demandes** | Remises, annulations, retours clients (`V083`). `V084` et l'onglet Litiges sont un détour : le lot 9 les remplace par un historique. | 1 | **Livré** (décision de litige à retirer au lot 9) |
| **5. Recouvrement** | Balance âgée SQL, PAR30, relances, promesses (`V085`) | 3 | **Livré** |
| **6. Clôture** | Clôture du jour, régularisations (`V086`) ; fin de journée mobile au lot 8 | 2, 4 | **Livré** |
| **7. Nettoyage** | Suppression des écritures et tables du stock mensuel, colonnes `credit` non utilisées, écrans hérités. Non exécuté : `CommercialMonthlyStock` est encore lu par la fiche stock, les retours historiques, `DebtService`, l'export tontine et la clôture mensuelle. À faire après cette observation. | 6 + observation | Après production |
| **8. Alignement mobile** | Maquettes puis écrans mobiles (§10) : prix de couche, ajustement du stock du commercial, état « Refusée » avec motif, fin de journée ; montée SQLite et version | 1, 4 | Après les écrans web |
| **9. Historique des échecs de synchronisation** | Voir le détail ci-dessous. Pas de dossier à accepter ou à refuser. | 4 | À faire |

### Lot 9 — Historique des échecs de synchronisation

Décision du 2026-11-30. Une vente refusée à la synchronisation se corrige sur le téléphone, selon le message d'erreur, puis se resynchronise. Le web ne décide pas.

**Écran.** Dans **À traiter**, l'onglet s'appelle **Échecs de synchronisation**. Il liste la date, la référence, le commercial et le message renvoyé au téléphone. Aucun bouton Approuver, Accepter ou Refuser. Libellés en français ; identifiants en anglais (`sale.sync-failures`, `/api/v2/sales/sync-failures`).

**Intercepteur.** Un `HandlerInterceptor` (ou filtre équivalent) ne vise que les écritures de synchronisation des ventes. Périmètre minimum : `PATCH /api/v1/credits/distribute-articles`. Les autres 400 (caisse, saisie web, remises) ne sont pas enregistrés. Quand la réponse est 400 :

1. La réponse du téléphone ne change pas (même statut, même message).
2. Après cette réponse, une ligne `sale_sync_failure` est ajoutée : agence, identifiant du commercial authentifié, référence lue dans le corps s'il y en a une, chemin, message d'erreur, horodatage.
3. Un échec d'écriture de l'historique ne transforme pas la 400 et ne la fait pas réussir.

**API.** `GET /api/v2/sales/sync-failures`, paginé, filtre commercial et période, `ROLE_CONSULT_CREDIT`. On retire `POST /api/v2/sales/sync-disputes` et `POST /api/v2/sales/sync-disputes/{id}/decision`.

**Données.** `V087__sale_sync_failures.sql` crée `sale_sync_failure` (append-only). `sale_sync_dispute` (`V084`) sort du catalogue IA et de l'écran. `ROLE_SALE_SYNC_DISPUTE` n'ouvre plus d'action.

**Guide.** Décrire l'historique. Le geste du commercial (corriger, resynchroniser) reste celui du téléphone, écran des erreurs de synchronisation déjà en place.

Chaque lot : changelog par composant, guide utilisateur + index RAG, `schema-catalog.json`, memory-bank, tests (unitaires + intégration Testcontainers sur vente, annulation, caisse).

---

## 12. Reprise des données et risques

| Risque | Parade |
|---|---|
| Stock mensuel et stock continu déjà divergents | Script de contrôle (lecture seule) par commercial et article avant bascule ; réalignement par inventaire du stock commercial (retour / recomptage) plutôt que par script |
| « À verser » des commerciaux gonflé par les ventes comptant passées (C2) | Requête de mesure sur l'historique ; correction prospective seulement, sauf décision du GES |
| Téléphones en circulation sur l'ancien contrat | Contrat `distribute-articles` conservé ; contrôle de version APK au login |
| Ventes antérieures sans coût de couche | Coût = PMP du mois d'origine, marqué « estimé » |
| Charge de validation (remises, annulations) | Seuils paramétrables ; approbation groupée dans « À traiter » |

---

## 13. Questions métier ouvertes

1. **Caisse et commercial.** Une vente comptant à un client d'un portefeuille doit-elle rapporter une **commission** ou compter dans les objectifs du commercial ? Aujourd'hui elle passe par son stock et son « à verser ».
2. **Client comptoir.** Accepte-t-on des ventes comptant sans fiche client (nom et téléphone facultatifs) ?
3. **Modes de paiement.** Mobile Money au comptoir : quels opérateurs ? Paiement mixte autorisé ?
4. **Caisse dans le menu.** Le point de vente et les sessions de caisse vont-ils dans **Ventes** (proposé) ou restent-ils dans **Finance & Caisse** ?
5. **Plafonds.** Plafond d'encours par client : montant fixe, selon l'historique (nombre de crédits soldés à temps), ou selon l'adhésion ? Plafond par commercial (stock + créances) : quelle valeur ?
6. **Remises.** Seuil autorisé hors ligne au commercial (par exemple 5 % ou 2 000 F) ? Au-delà, qui approuve : GES seul ?
7. **Prix des distributions.** Confirme-t-on `LAYER_FIFO` (prix figé à la sortie magasin) comme règle, ou le prix catalogue du jour ?
8. **Échéancier.** Faut-il un vrai échéancier (mise due par jour / semaine) visible du client et du commercial, ou garder la mise journalière avec retard d'échéance calculé ?
9. **Retour client après encaissement.** Avoir sur le crédit, remboursement, échange seulement ?
10. **Litiges de synchronisation.** Qui les traite (chef d'agence, GES) ? Délai attendu ?
11. **Clôture journalière.** Heure limite ? Qui clôture ? Bloque-t-on les saisies sur une journée close ?
12. **Balance âgée.** Les tranches 1–7 / 8–30 / 31–90 / > 90 jours conviennent-elles ? Seuil PAR30 cible ?
13. **Promesses de paiement.** Les chefs de recouvrement les notent-ils déjà (carnet, papier) ?
14. **Commandes.** La commande acceptée doit-elle réserver le stock (magasin ou commercial) ? Les déplace-t-on du module Clients vers Ventes ?
15. **Ventes tontine.** Restent-elles affichées dans la liste des ventes (type « Tontine ») ou seulement dans le module Tontine ?
16. **Indicateurs dénormalisés de `credit`** (`riskLevel`, `customerSegment`, `seasonPeriod`…) : à exploiter ou à supprimer ?
17. **Vente comptant sur mobile.** Un commercial peut-il vendre comptant sur le terrain depuis son stock (cas réel) ? Si oui, elle devient une distribution soldée immédiatement (proposition) plutôt qu'une vente caisse.
