---
name: Refonte du module Tontine
overview: Refonte métier du module Tontine d'ELYKIA (sessions annuelles et extraordinaires, adhésion des membres, collectes sur le terrain, part société, commandes et remises de marchandise, contrôle de carnet, clôture de session), dans la continuité des refontes Stock (PR 310), Ventes (PR 312) et Finance & Caisse (PR 316). Livrable 1 = ce plan, à valider avant les maquettes HTML de docs/maquettes/tontine/ (web uniquement ; alignement mobile reporté).
status: Proposition à valider. Aucun code applicatif, aucune maquette tant que le plan n'est pas validé. Les questions métier du §13 sont ouvertes.
branch: claude/tontine-redesign-maquettes-39825d
maquettes: docs/maquettes/tontine/
---

# Refonte du module Tontine

> **Statut : proposition à valider.** Plan seulement. Les maquettes (`docs/maquettes/tontine/`) ne sont produites qu'après validation, puis aucune implémentation avant leur validation à leur tour. Les constats du §3 sont tirés du code de la branche `migration-develop` au 2026-12-04 ; ce qui n'a pas été vérifié par un essai d'exécution est marqué **« à confirmer »**.
>
> **Règle de transition (identique à Ventes et Finance).** Tout ancien mécanisme remplacé (stock tontine propre `TontineStock*`, demandes et retours `StockTontine*`, contrôles par nom de profil, ancienne clôture manuelle de session, réouverture « E2E »…) est marqué **`@Deprecated(forRemoval = true)`** côté Java (et `/** @deprecated */` côté TypeScript) **dès que son remplaçant existe**, avec un renvoi vers le remplaçant. Il ne reçoit plus de fonctionnalité. Il est supprimé en bloc dans une **itération de nettoyage** (lot 8) après la mise en production sur le nouveau code.
>
> **Règle de rigueur (skill `elykia-operations-rigor`).** Aucun lot n'est fini sans sa **table des cas qui faussent l'opération** et un test par ligne. Le §12 donne la table de départ de ce chantier.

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
12. [Cas qui faussent l'opération, reprise des données et risques](#12-cas-qui-faussent-lopération-reprise-des-données-et-risques)
13. [Questions métier ouvertes](#13-questions-métier-ouvertes)

---

## 1. Résumé

La tontine d'ELYKIA est une **épargne collective convertie en marchandise** : pendant l'année, des membres cotisent chaque jour une mise ; à la clôture de la session, chacun commande des articles dans la limite de son solde, et la marchandise lui est remise. Une partie des cotisations (la **part société**) revient à l'entreprise. L'argent encaissé pendant l'année **appartient aux clients** tant qu'il n'est pas converti en marchandise : le module tient donc un **engagement envers eux**.

Le module est riche (≈ 270 fichiers Java, 11 contrôleurs et 47 services, trois politiques de répartition de la part société, doublons de livraison arbitrés par le serveur, contrôle de carnet, relais de commerciaux). Il a été construit par chantiers successifs (PR « commande tontine » 1 à 7, part société v2, fiabilité terrain). Quatre constats dominent :

1. **Les droits sont les plus faibles de l'application.** Clôture et réouverture de la session sans aucun contrôle de permission (la réouverture est un outil « E2E » exposé en production), création, validation et remise d'une livraison dont les `@PreAuthorize` sont **en commentaire**, qualité de « gestionnaire » lue par **nom de profil**. Un chantier qui touche l'argent des clients ne peut pas rester ainsi.
2. **Le stock tontine est encore l'ancien silo.** La remise écrit `TontineStock` (déprécié) puis un miroir vers le stock continu `commercialstock` après commit ; le coût de la ligne est le prix d'achat du catalogue, pas le coût de couche FIFO. C'est exactement le problème « deux vérités » que la refonte Ventes a traité pour le crédit.
3. **Les montants sont en `double`**, les états sont ambigus (`PENDING` désigne à la fois « session close, rien commandé » et « commande en attente de validation »), il y a **quatre dates** sur une collecte, ~70 lectures de l'horloge système, et **aucune clôture de session pilotée** : la session se ferme à sa date de fin par un job, sans liste de contrôle, et ne passe à « terminée » que si tous les membres sont livrés.
4. **Le module n'est pas piloté.** Le tableau de bord affiche trois nombres (sessions actives, membres actifs, doublons). Personne ne voit l'**épargne détenue pour les clients**, ce qui est commandé contre ce qui est en stock, les membres qui ne cotisent plus, ni les collectes refusées à la synchronisation (qui restent dans les `sync-errors` du téléphone).

La cible tient en une phrase : **une session = un contrat annuel de cotisation, piloté de la première collecte à la dernière remise ; l'argent des clients est tracé au franc près (collecte → registre « à verser » → versement), la marchandise sort d'un seul stock par un seul moteur, et la session se clôture par une liste de contrôle, comme la journée des ventes et la journée de caisse.**

---

## 2. Analyse de l'existant

### 2.1 Backend — module `tontine` (`com.optimize.elykia.tontine`)

| Brique | Classes principales | Ce qu'elle fait | État |
|---|---|---|---|
| Session | `TontineSession` (`kind` ANNUAL / EXTRA, `status` ACTIVE → CLOSED → ENDED, `agencyId`, `societyShareAdjustmentMode`), `TontineSessionService`, `TontineSessionScheduler` (01 h, ferme les sessions dont la date de fin est dépassée), `TontineService.closeCurrentSession / reopenCurrentSessionForE2e` | Une session annuelle par année (`uq_tontine_session_annual_year`), N sessions extraordinaires parallèles | Clôture manuelle limitée à « la session courante » ; réouverture E2E sans contrôle |
| Membre | `TontineMember` (client, session, fréquence, mise `amount`, `totalContribution`, `availableContribution`, `societyShare`, `societyShareOverride` / `Computed`, `deliveryStatus` SESSION_INPROGRESS / PENDING / VALIDATED / DELIVERED), `TontineMemberAmountHistory` (historique des mises), `TontineMemberCommercialAssignment` (INITIATOR / RELAY / CO_COLLECTOR) | Adhésion à une session, mise modifiable avec historique, relais de portefeuille | Montants `double` ; statut `PENDING` à double sens |
| Collecte | `TontineCollection` (montant, `collectionDate`, `operationDate`, `accountingDate`, `contributionMonth`, `commercialUsername`, `reference`, `isDeliveryCollection`, `balanceTopUp`, `advanceToNextMonth`), `TontineService.recordCollection / cancelCollection`, `TontineCollectionEvent` / `…CancelledEvent` | Enregistre la cotisation, rejoue le calcul du membre (`recalculateMemberFromCollections`), publie l'événement qui alimente le registre « à verser » (écouteur `reporting.CommercialCashLedgerRecorder`, catégorie `TONTINE`, même transaction) et le rapport journalier | Idempotente par `reference` ; rattrapage = date strictement passée ; annulation = `State.DELETED` |
| Part société | `TontineAllocationPolicy` (`V1`, `V2`, `V3`), `TontineAllocationPolicyResolver`, `TontineAllocationMigrationService` (+ run / failures), `TontineSocietyShareAdjustmentService`, `TontineSocietyShareOverride` | V3 : une mise société par mois entamé, puis une par bloc de 31 jours collectés ; réajustement par le chef de recouvrement ou l'éditeur ; migration de recalcul pour l'administrateur | Trois politiques vivantes ; la mobile recalcule en local (`tontine-calculation.service.ts`) |
| Commande et livraison | `TontineDelivery` (+ `TontineDeliveryItem`, `SaleLinePricing`), `TontineDeliveryService` (création, plafond = `TontineProjectedBalanceCalculator`, validation, remise, doublons), `TontineDeliveryConflictService` (+ `TontineDeliveryConflict`), `TontineDeliveryStockRequestService`, `TontineStockReservationService`, reçu PDF (code d'authenticité `ELY-XXXX-XXXX`), PDF des livraisons planifiées | Commande plafonnée au plus grand du solde prévisionnel et du solde net cotisé ; validation gestionnaire ou automatique (`TONTINE_ORDER_AUTO_VALIDATION`) ; remise seulement session close ; doublons de téléphones arbitrés (HTTP 409 + trace) | Solide côté doublons ; droits en commentaire |
| Vente tontine | `TontineCreditCreationService` → `TontineSaleService` (module Vente) | La remise crée un `Credit` `SaleChannel.TONTINE`, statut `SETTLED`, payé = total, coût = `articles.purchasePrice` | Coût du catalogue, pas de couche FIFO |
| Reliquat | `TontineDeliveryService.deliverDelivery`, `ClientAccountService`, `ClientAccountMovement` (`TONTINE_DELIVERY_DEPOSIT`) | Solde non commandé → crédité au compte du client | `double`, message de log obsolète, usage du solde non défini |
| Stock tontine | `TontineStock*`, `StockTontineRequest*`, `StockTontineReturn*` (**tous `@Deprecated(forRemoval = true)`**), contrôleurs `StockTontineRequestController`, `StockTontineReturnController` encore exposés | Silo propre (remplacé par `commercialstock`, activité `TONTINE`) | Encore le chemin de la remise |
| Contrôle de carnet | `TontineMemberFieldControl` (+ lignes), `TontineMemberFieldControlService`, `TontineMemberCarnetVerificationService`, `recordFieldControlCollection`, `reduceFieldControlExcess`, port `TontineCarnetRecontrolPort` → `carnet` | Le chef de recouvrement compare le carnet papier au système ; un écart crée ou retire des collectes de contrôle | Ne pas compter deux fois l'argent d'un contrôle (règle du skill) |
| Outils d'administration | `TontineCollectionReset*` (archive puis remise à zéro, par commercial ou globale), `TontineCommercialCollectionVoidService` (annulation de toutes les collectes d'un commercial), `TontineCommercialCollectionRestoreJob` | Régularisations lourdes | Réservés ADMIN ; à encadrer |
| Pilotage | `TontineModuleDashboardController` (`/api/v1/tontine/dashboard`), `TontineNavigationProvider`, `TontineMemberRespDto`, `TontineCollectionKpiDto`, `TontineDeliveryKpiDto`, `SessionStatsDto` | 3 indicateurs + doublons ; KPI de collecte et de livraison sur permission financière | Pas d'indicateur d'engagement, de couverture ni de régularité |
| Notifications | `TontineCatchupNotification*` | Alerte les rattrapages (collectes sur jour passé) | Garder |

### 2.2 Modules voisins

| Module | Lien avec la tontine |
|---|---|
| `sale` | Le `Credit` `TONTINE` créé à la remise (`TontineSalePolicy`). Le plan Ventes (§5.7, §13 q. 15) a décidé : les ventes tontine **n'apparaissent que dans le module Tontine** ; la clôture et le tableau de bord Ventes affichent le **chiffre d'affaires marchandises tous canaux**, tontine comprise, lu depuis ce module. |
| `commercialstock` | Stock continu à couches FIFO, activité `TONTINE`, demandes et retours unifiés. La remise tontine ne s'en sert pas encore comme source. |
| `inventory` | Stock magasin par agence (`En stock / Réservé / Disponible`) ; `TontineStockReservationService` réserve pour les commandes. |
| `finance` / `reporting` | Registre « à verser » (`commercial_cash_entry`, catégorie `TONTINE`) alimenté par `CommercialCashLedgerRecorder` ; catégories `TONTINE` du versement au guichet ; rattrapages ventilés **par jour de cotisation** ; le contrôle terrain apparaît au guichet sans second encaissement. |
| `carnet` | Plan de tournée, contrôles, écarts de carnet qui appellent `recordFieldControlCollection` / `reduceFieldControlExcess`. |
| `client` / `customer` | `Client.tontineStatus`, compte client (reliquat), adhésion ; l'espace client affiche `tontines` (lecture). |
| `reporting` | `DailyReportEventListener` (compteurs tontine du rapport journalier : collectes, rattrapages, livraisons, nouveaux membres), `DailyTontineReportReconciler`, Ancien portefeuille. |

### 2.3 Frontend admin

- Module **Tontine** (`app-modules.registry.ts`) : *Sessions & membres* (`/tontine`), *Collectes*, *Livraison*, *Doublons*, *Archives collectes* (`/tontine/reset-collectes`) ; routes complémentaires `member/:id`, `compare`, `magasinier`.
- `features/tontine/` est encore en **NgModule** (`tontine.module.ts`, `tontine-routing.module.ts`) ; `features/stock-tontine/` (ancien stock tontine) et `features/tontine-allocation-admin/` (migration de la part société) en sont séparés.
- Pas de pagination serveur partout (liste de membres avec stockage local des filtres, historique des mises complet).

### 2.4 Mobile (`mobile/`, Ionic 9, local-first SQLite) — lecture seule pour l'alignement futur

- `features/tontine/` : tableau de bord, enregistrement d'une collecte, adhésion, fiche membre, création et édition de commande (livraison). Types de synchronisation `tontine-member`, `tontine-collection`, `tontine-delivery`.
- Le téléphone **recalcule** la répartition (`tontine-calculation.service.ts`, `tontine-allocation.mapper.ts`), le plafond de commande (`tontine-order-ceiling.service.ts`) et la part société (`tontine-society-share.service.ts`) : copie locale des règles du serveur.
- Écriture d'abord en SQLite, API seulement à la synchronisation (règle `mobile-local-first-architecture`) ; un doublon de livraison refusé en 409 n'est pas rejoué hors ligne.

---

## 3. Problèmes relevés

### 3.1 Droits et sécurité

| # | Constat (vu dans le code) | Conséquence |
|---|---|---|
| T1 | `POST /api/v1/tontines/sessions/current/close` et `…/reopen` n'ont **aucun `@PreAuthorize`** ; `reopen` appelle `reopenCurrentSessionForE2e`, un outil de test | Tout utilisateur authentifié peut clôturer la session de l'année (les membres passent en attente de livraison) ou la rouvrir |
| T2 | `TontineDeliveryController` : `@PreAuthorize` **commentés** sur création, distribution, validation, remise (`deliver`), liste du magasinier | La permission n'est pas portée par le contrôleur ; qui peut valider ou remettre une commande dépend du seul service. **À confirmer** par un test d'intégration par endpoint |
| T3 | `TontineDeliveryService.isManager` lit le **nom de profil** (`user.is("GESTIONNAIRE")`, `user.is("ADMIN")`) pour décider qu'une commande est validée à la création | Contraire à la règle « permissions `ROLE_*` uniquement » ; un secrétaire avec le droit de valider n'est pas reconnu |
| T4 | `StockTontineRequestController` : validation, remise, annulation, refus, lecture par commercial sans `@PreAuthorize` visible (seules les créations « depuis les livraisons » en ont) | Chemin hérité encore ouvert. **À confirmer** |
| T5 | `recordCollection` ne vérifie que « le promoteur n'opère que sur ses membres » ; la saisie d'une collecte sur un membre d'un autre agent par un utilisateur non promoteur n'a pas de permission dédiée | Pas de droit « enregistrer une collecte » distinct du droit de modification de tontine |

### 3.2 Argent, dates et états

| # | Constat | Conséquence |
|---|---|---|
| T6 | Tous les montants tontine sont des **`double`** (collecte, membre, livraison, session, reliquat, compte client) ; la Finance est passée à `numeric(19,2)` / `BigDecimal` (V090) | Erreurs d'arrondi cumulées sur 365 jours × milliers de membres ; comparaisons à un `EPSILON` ; écarts avec le registre Finance exact |
| T7 | Une collecte porte **quatre dates** : `collectionDate`, `operationDate`, `accountingDate`, `contributionMonth`. Pour un rattrapage, `collectionDate` et `accountingDate` valent la **date rattrapée** (passée) alors que l'argent est reçu aujourd'hui ; l'événement vers le registre « à verser » utilise `collectionDate.toLocalDate()` | Confusion entre le **jour de cotisation** (quel jour d'épargne l'argent solde) et le **jour d'encaissement** (quand l'argent entre en caisse). Le registre Finance veut la date réelle d'encaissement et ventile les rattrapages par jour de cotisation ; **à confirmer** que les deux dates sont bien tenues séparées |
| T8 | `deliveryStatus = PENDING` signifie « session close, aucune commande » (`closeCurrentSession`, `TontineSessionScheduler`) **et** « commande créée, en attente de validation » (`persistNewDelivery`) | Impossible de compter les membres qui n'ont pas commandé ; la file « à valider » se mélange à la file « à relancer » |
| T9 | ~70 lectures de `LocalDate.now()` / `LocalDateTime.now()` dans le module (`TontineService` 26, `StockTontineRequestService` 9, …) ; le garde-fou ArchUnit (`SystemClockUsageTest`) les **gèle** mais ne les corrige pas | « Rattrapage = strictement avant aujourd'hui », session « pas encore commencée / terminée », clôture à 01 h : tous dépendent de l'horloge du serveur et d'un fuseau ; tests non déterministes |
| T10 | `cancelCollection` : passe la collecte en `DELETED` et rejoue le membre, sans motif obligatoire, sans contrôle de **journée close**, sans vérifier que la commande déjà validée reste couverte, sans demande / validation | Annuler une cotisation après versement au guichet ou après validation de la commande rend le solde inférieur à la commande ; le trou est détecté (au mieux) à la remise |
| T11 | `deliverDelivery` : crédite le **reliquat** au compte client (`accountBalance += reliquat`, `double`) ; aucune règle écrite sur ce que le client peut en faire (crédit d'une prochaine vente ? remboursement ?) ; message de log obsolète (« AccountService.update commented out ») | Argent du client sans sortie définie ; risque de dette envers lui invisible |
| T12 | **Part société** : trois politiques (`V1`, `V2`, `V3`) et une migration de recalcul ; la mobile en recopie les règles | Une règle changée côté serveur sans nouvelle version mobile donne deux soldes différents pour le même membre |
| T13 | Les cotisations **ne figurent dans aucune vue d'engagement** : l'épargne détenue pour les clients, la part société acquise, le disponible commandable ne sont pas agrégés | Le gestionnaire ne sait pas combien d'argent client la société détient, ni s'il est couvert en marchandise |

### 3.3 Stock et vente tontine

| # | Constat | Conséquence |
|---|---|---|
| T14 | La remise écrit **`TontineStock`** (déprécié) via `deductTontineStockForDelivery`, puis publie un événement miroir vers `commercialstock` traité après commit (`LegacyStockMovementEvent`) | Même risque que V1 du plan Ventes : si le miroir échoue, deux stocks divergent sans alerte |
| T15 | Coût de la vente tontine = `quantité × articles.purchasePrice` (catalogue) ; `Credit.newTontineSale(…, LocalDate.now())` | La marge tontine n'est pas calculée sur le coût de couche FIFO (principe 11 du plan Ventes) |
| T16 | Demandes et retours de stock tontine : deux chemins (`StockTontineRequest*` hérité et `CommercialStockRequest` unifié) | Dépréciés mais encore exposés |
| T17 | Le `Credit` `TONTINE` (`SETTLED`, payé = total) compte dans les indicateurs « ventes » **et** la livraison compte dans `tontineDeliveriesAmount` du rapport journalier | Risque de double comptage du chiffre d'affaires (plan Ventes R8) ; à verrouiller par une définition unique du « chiffre d'affaires marchandises » |

### 3.4 Pilotage et terrain

| # | Constat | Conséquence |
|---|---|---|
| T18 | **Clôture de session non pilotée** : job de 01 h à la date de fin ; `ENDED` seulement quand tous les membres sont `DELIVERED` ; pas de liste de contrôle (collectes non synchronisées, carnets non contrôlés, part société non validée, commandes non validées) | Une session ne se termine jamais s'il reste un membre qui ne commande pas ; rien ne dit au gestionnaire ce qui manque avant de clore |
| T19 | Collectes **refusées à la synchronisation** (session close, migration de part société en cours `assertWritesAllowed`, membre introuvable, doublon…) : aucune trace serveur (seuls les doublons de **livraison** ont une table) | Cotisation encaissée sur le terrain, absente du système ; client lésé (mêmes causes que S1 du plan Ventes) |
| T20 | Pas de **membre dormant** (plus de cotisation depuis N jours), pas de taux de collecte (perçu ÷ attendu), pas de relance | La session se termine avec des soldes faibles découverts trop tard |
| T21 | Outils d'administration (`TontineCollectionReset*`, annulation de toutes les collectes d'un commercial) sans circuit de validation | Régularisations de masse faites par un seul compte |
| T22 | Session par agence : `TontineSession.agencyId` existe, mais l'unicité annuelle (`uq_tontine_session_annual_year`) et `getActiveSession()` sont **par année**, pas par agence ; le job de clôture n'est pas par agence. **À confirmer** | Une agence ne peut pas avoir sa propre session annuelle ; clôture globale |
| T23 | `TontineModuleDashboardController` : 3 indicateurs, liens vers les seuls doublons | Voir T13, T20 |

### 3.5 Interface

- `features/tontine/` en NgModule (règle `frontend-lazy-loading-migration`) ; menu à 5 entrées sans notion d'agence, d'état de session, de file de travail.
- Parcours « commander » éclaté : saisie web, magasinier (`/tontine/magasinier`), demandes de stock, remise, reçu.
- Listes non paginées côté serveur (membres, historique des mises), état de filtre dans le `localStorage`, pas dans l'URL.

---

## 4. Principes de la cible

1. **Une session est un contrat.** Elle a un cycle de vie explicite (ouverte → collecte close → remises → soldée), des états de membre sans ambiguïté et une **clôture par liste de contrôle**, jamais par un simple job.
2. **L'argent des clients est tracé au franc.** `numeric(19,2)` / `BigDecimal` partout dans le module ; chaque collecte écrit **une ligne du registre « à verser »** dans la même transaction (déjà le cas) avec le **jour d'encaissement** réel ; le **jour de cotisation** est une autre donnée, jamais confondue avec lui.
3. **Un engagement visible.** L'épargne détenue, la part société acquise et le disponible commandable sont des indicateurs de premier rang (passif envers les clients), avec la couverture en marchandise.
4. **Un seul stock, un seul moteur.** La remise consomme le **stock continu du commercial** (activité `TONTINE`) par `CommercialStockFacade`, coût de couche FIFO sur la ligne, réservation au magasin à la date de remise ; plus de `TontineStock`.
5. **Une seule règle de part société.** Une politique (V3, sous réserve de la réponse q. 3), un seul calcul ; le téléphone reçoit le résultat du serveur et le vérifie, il ne l'invente pas.
6. **Contrôles avant, pas après.** Plafond de commande, couverture de la commande par le disponible, session ouverte, journée ouverte : vérifiés à la saisie et **rejoués au serveur** ; tout refus à la synchronisation est **journalisé** (code et message) et **corrigé par le commercial, qui renvoie** (pas de litige à arbitrer).
7. **Séparation des rôles.** Celui qui collecte n'annule pas sa collecte ; celui qui saisit une commande ne la valide pas (sauf paramètre explicite) ; celui qui clôture la session ne la rouvre pas.
8. **Droits par permission `ROLE_*`**, jamais par nom de profil ; chaque endpoint a son `@PreAuthorize` (test d'intégration par endpoint).
9. **Pas de lecture de l'horloge système.** Un `Clock` injecté ; une date métier est une donnée de la pièce.
10. **Paginé côté serveur** (`PageResponse`, `ely-paginator`, tri en liste blanche, état dans l'URL), `/summary` pour les totaux.
11. **Périmètre d'agence appliqué par le serveur**, pas par l'écran.
12. **L'ancien code est déprécié puis supprimé** (règle de transition, lot 8).
13. **Ne pas doubler Ventes ni Finance.** La tontine fournit ses collectes au registre Finance et son chiffre d'affaires marchandises à la clôture des ventes ; elle ne recopie ni la journée de caisse ni le point de vente.

---

## 5. Processus cibles

Abréviations : **COM** commercial, **CR** chef de recouvrement (`RECOVERY_MANAGER`), **SEC** secrétaire, **GES** gestionnaire, **MAG / CM** magasinier / chef magasinier, **ADM** administrateur.

### 5.1 Sessions

- **États.** `OUVERTE` (collecte) → `COLLECTE CLOSE` (remises en cours) → `SOLDÉE`. Correspondance avec le code : `ACTIVE` → `CLOSED` → `ENDED` (pas de renommage en base ; seuls les libellés et les règles changent).
- **Ouverture.** GES (ou ADM) crée une session annuelle (**une par année et par agence**, décision q. 11 : l'unicité devient `(agence, année)`) ou extraordinaire (nom, dates, mode de part société).
- **Clôture de la collecte : automatique, selon les paramètres de la session** (décision du propriétaire, q. 4). Chaque session porte sa **date de fin de collecte** et sa **règle de clôture** ; le job passe la session à `COLLECTE CLOSE` à cette date, **session par session et agence par agence** (aujourd'hui : un seul passage à 01 h, pour la session courante). La liste de contrôle (§5.7) devient une **vérification de préparation en lecture seule**, visible dès J-7 : elle ne bloque pas la clôture, elle montre ce qui ne sera pas réglé à la date (collectes non synchronisées, carnets non contrôlés, part société non validée) pour que GES et CR agissent avant. Une **prolongation** de la date de fin (motif, GES / ADM) est la seule intervention manuelle. Une session extraordinaire se clôture de la même façon.
- **Réouverture.** Exceptionnelle, par ADM avec **motif tracé** ; remplace l'outil E2E. Impossible si une remise a déjà eu lieu (sauf ADM, motif).
- **Soldée.** Quand chaque membre est dans un état final : **livré**, **soldé sans livraison** (§5.5) ou **reporté**. Plus de session « bloquée » par un membre qui ne commande pas.

### 5.2 Adhésion et vie du membre

- **Étapes.** SEC / CR / COM (mobile) inscrit un client dans une session : client, fréquence, mise, commercial initiateur → `TontineMember` ; contrôle : adhésion client valide, **un seul membre par client et par session** ; message si le client est déjà membre d'une autre session (autorisé, sessions distinctes).
- **Historique de mise.** Toute modification de mise garde l'historique (existant) ; elle est datée, motivée, et ne réécrit pas le passé.
- **Relais de portefeuille** (`RELAY`, `CO_COLLECTOR`) : conservé ; l'historique des collectes reste attribué au commercial de la ligne (règle actuelle : le commercial persisté sur la collecte, pas le collecteur courant).
- **États du membre (cible).**

  | État | Sens | Aujourd'hui |
  |---|---|---|
  | `EN COTISATION` | Session ouverte | `SESSION_INPROGRESS` |
  | `À COMMANDER` | Session close, aucune commande | `PENDING` (ambigu) |
  | `COMMANDE EN ATTENTE` | Commande saisie, à valider | `PENDING` (ambigu) |
  | `COMMANDE VALIDÉE` | Validée, à préparer et remettre | `VALIDATED` |
  | `LIVRÉ` | Marchandise remise | `DELIVERED` |
  | `SOLDÉ SANS LIVRAISON` | Solde restitué ou reporté (§5.5) | absent |

  Implémentation : deux valeurs d'enum ajoutées (`ORDER_AWAITING`, `SETTLED_NO_DELIVERY`), `PENDING` migré vers `ORDER_AWAITING` (commande présente) ou conservé pour « à commander » ; migration de données au lot 4.

### 5.3 Collecte de cotisation

- **Qui.** COM sur le terrain (mobile, hors ligne), CR et SEC sur le web (`ROLE_TONTINE_COLLECT`, nouveau).
- **Étapes.** Choix du membre → montant (un multiple de la mise, ou libre avec avance au mois suivant) → code de consentement / confirmation du montant (existant) → collecte `reference` générée sur le poste → écriture locale → synchronisation. Le serveur enregistre (idempotent par référence) et écrit **la ligne du registre « à verser »** (catégorie `TONTINE`) dans la même transaction.
- **Deux dates, deux sens.** **Jour d'encaissement** = jour réel où l'argent entre (aujourd'hui, ou la date de saisie hors ligne signée par le téléphone) : porte le registre Finance. **Jour de cotisation** = jour d'épargne que le montant solde (aujourd'hui, ou un jour passé pour un **rattrapage**) : porte le calcul du membre et la part société. Les deux colonnes `accounting_date` et `collection_date` actuelles sont renommées / documentées en ce sens (lot 5), `operation_date` devient la date de saisie, `contribution_month` reste dérivé.
- **Rattrapage.** Jour de cotisation strictement antérieur au jour d'encaissement, dans la session et après le début de participation du membre, au plus N jours en arrière (paramètre, q. 10) ; aperçu avant validation (`catchup-preview`, existant) ; notification (existant). Le guichet Finance ventile l'argent au jour de cotisation concerné.
- **Contrôles.** Session ouverte et dans ses dates ; journée de caisse : une collecte sur une période close reste inscrite (règle Finance, première journée ouverte, date réelle) ; plafond d'une collecte exceptionnelle (paramètre) ; membre pas `LIVRÉ`.
- **Complément de solde à la remise** (`balanceTopUp`, session close) : conservé, strictement limité à ce qui manque pour couvrir la commande validée.

### 5.4 Annulation d'une collecte (décision du propriétaire, q. 5)

**Le commercial demande, seul l'administrateur valide.** Le gestionnaire et la secrétaire **voient** qu'une demande existe (lecture seule, avec le motif, le montant et l'état du versement) ; ils ne la décident pas.

| Cas | Qui demande | Qui valide | Effet |
|---|---|---|---|
| Erreur de saisie, **avant** ou **après** versement au guichet (permis dans les deux cas) | COM seul, depuis son téléphone (ses collectes) ; CR, SEC et GES voient la demande | **ADM seul** (`ROLE_TONTINE_COLLECTION_CANCEL`) | Collecte `DELETED`, membre rejoué, ligne négative au registre « à verser » |
| Collecte **déjà versée** | COM | ADM | Même chose + **écart de versement** décidé par Finance (le versé reste, l'à-verser baisse : surplus → avoir du commercial) ; le motif et la référence du versement sont affichés à l'administrateur |
| Collecte dont l'annulation **découvre une commande validée** | — | — | **Refusée** tant que la commande n'est pas ramenée au solde ; message : « commande de X F, solde après annulation Y F » |
| Annulation en masse (outil existant, §5.9) | ADM | ADM | Régularisation de fin de session, tracée |

La demande est un objet à part (motif obligatoire, pièce jointe facultative, état `DEMANDÉE → APPROUVÉE / REFUSÉE`, décideur, date) ; elle publie l'événement de contre-passation **seulement à l'approbation**. Le commercial est notifié de la décision. Le délai de 3 j / 7 j des versements ne s'applique plus : un seul décideur, tracé.

### 5.5 Commande, validation, préparation et remise

- **Commande.** À partir de la **clôture de la collecte**, SEC / CR / COM saisissent la commande du membre (catalogue tontine, conditionnements, prix gros) dans la limite du **plafond** = le plus grand du solde prévisionnel et du solde net cotisé (règle actuelle, q. 6 pour la confirmer). Un membre = une commande ; une seconde commande est fusionnée si le plafond la couvre, sinon refusée (règle actuelle des doublons, conservée).
- **Validation.** GES (ou `ROLE_TONTINE_ORDER_VALIDATE`) valide, à l'unité ou par lot. Le paramètre `TONTINE_ORDER_AUTO_VALIDATION` reste (désactivé par défaut). À la validation : la remise est planifiée ; la **réservation du stock** au magasin de l'agence (`WAREHOUSE`) se fait **à la date de remise** (décision du 2026-12-04), avec création des demandes de sortie vers le stock du commercial concerné (existant : « demande de stock depuis les commandes »).
- **Préparation.** MAG prépare, remet au commercial (demande de sortie v2 « reçu par »), la commande passe à **prête**.
- **Remise au client.** COM (ou MAG sur place) remet la marchandise ; le reçu PDF porte le code d'authenticité ; la remise : (1) consomme le stock **du commercial** par `CommercialStockFacade` (coût de couche), (2) crée le `Credit` `TONTINE` (`SETTLED`), (3) écrit le **reliquat** (§ ci-dessous), (4) passe le membre à `LIVRÉ` — le tout **dans une transaction** ; échec = pas de remise.
- **Reliquat (solde non commandé).** Règle **décidée par le propriétaire (q. 1) : le reliquat est ajouté au compte du client**, utilisable pour un achat (comportement actuel conservé). Cible technique : **un mouvement `ClientAccountMovement` + une pièce**, `numeric`, jamais une écriture directe sur `accountBalance` (aujourd'hui `clientAccount.setAccountBalance`). Ni report sur la session suivante, ni restitution en espèces dans cette refonte.
- **Membre qui ne commande pas / quitte** : « solde sans livraison » : le solde est **ajouté au compte du client** (même règle que le reliquat), décidé par GES, tracé, sans livraison ; la session peut alors se solder.
- **Indicateurs.** Commandes à valider (âge), validées non préparées, prêtes non remises, délai commande → remise, taux de membres servis.

### 5.6 Contrôle de carnet et part société

- **Contrôle de carnet (CR).** Existant : comparaison carnet / système par mois et par commercial ; les écarts créent ou retirent des collectes de contrôle (`recordFieldControlCollection`, `reduceFieldControlExcess`). Cible : chaque contrôle **pointe vers ses pièces** ; une collecte de contrôle **n'est pas un second encaissement** du même argent (le registre Finance l'affiche « contrôle terrain » et ne le compte qu'une fois) ; contrôle impossible sur une journée close sans régularisation.
- **Part société.** Une politique unique (V3 si confirmée) ; réajustement par CR (prime sur le commercial, règle du 2026-11-27 conservée) ; `ROLE_RESET_TONTINE_SOCIETY_SHARE` pour revenir au calcul automatique ; **validation avant clôture** : une part non validée bloque la clôture de session (§5.7). La migration de recalcul (`TontineAllocationMigration*`) devient un outil d'administration daté et en lecture seule une fois les politiques V1 / V2 retirées.

### 5.7 Préparation de la clôture de session (lecture seule, la clôture est automatique)

La clôture se fait seule à la date de fin (§5.1). Cet écran liste, par session et par agence, ce qui **n'est pas encore en ordre** ; chaque ligne est `OK`, `À régler` (avertissement) ou `Bloquant pour la bonne tenue des comptes` et renvoie à l'écran qui la règle. Rien n'empêche la clôture automatique ; ce qui reste ouvert à la date est **tracé dans la fiche de clôture**.

1. Toutes les collectes de la session sont **synchronisées** (aucun téléphone avec collectes en attente de la session, signalement par commercial).
2. **Synchronisations rejetées** (journal §5.8) : combien de pièces rejetées restent à corriger et renvoyer par leur commercial (information).
3. Toutes les **journées** des collectes sont versées ou en écart décidé (lecture du registre Finance par le port `finance.api`).
4. **Carnets contrôlés** : membres sans contrôle du dernier mois listés (avertissement, pas blocage — q. 10).
5. **Part société validée** pour tous les membres (blocage).
6. **Demandes d'annulation de collecte** en attente chez l'administrateur (§5.4).
7. **Soldes** recalculés (hash de contrôle : somme des collectes = somme des soldes + part société), écart = blocage.

Effet à la date de fin : `COLLECTE CLOSE` ; membres `EN COTISATION` → `À COMMANDER` ; **fiche de clôture** PDF (style rapport v2 : membres, épargne totale, part société, soldes, engagement par commerçant) ; notification aux membres de l'espace client (hors périmètre de ce livrable).

### 5.8 Journal des synchronisations rejetées (pas de litiges)

**Décision du propriétaire : on ne gère pas de litiges de synchronisation**, ni pour les collectes, ni pour les adhésions, ni pour les remises. Quand le serveur rejette une pièce (erreur 400 ou 500), **le commercial corrige selon l'erreur et renvoie sa synchronisation** : il n'y a ni décision de la gestion, ni « accepter avec régularisation ».

Le serveur se contente de **journaliser** chaque rejet : date, commercial, type de pièce (collecte, adhésion, commande, remise), référence mobile, code HTTP, **message d'erreur**, et plus tard la mention « renvoyée avec succès » quand la même référence passe. Ce journal est un **historique en lecture seule** (GES, CR, ADM) pour voir ce qui a échoué ; il n'a pas d'état à traiter, pas de file, pas de délai. Il remplace l'idée de « litige » du plan initial ; les doublons de livraison (`tontine_delivery_conflict`) y sont journalisés comme les autres rejets (409). Côté téléphone, la pièce rejetée reste « Refusée » avec le message, et le commercial la corrige.

### 5.9 Outils d'administration

Archive des collectes puis remise à zéro (par commercial ou globale), annulation de toutes les collectes d'un commercial : conservés, **plus encadrés** : permission dédiée par outil, **double validation GES + ADM** pour une opération globale, aperçu obligatoire, PDF et archive CSV, motif. Q. 12 : confirmer qu'ils sont encore nécessaires après la clôture guidée.

---

## 6. Rôles et droits

| Action | COM | CR | SEC | GES | MAG | ADM |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Créer / modifier une session | | | | ✓ | | ✓ |
| Prolonger la date de fin de collecte (clôture automatique) | | | | ✓ | | ✓ |
| Rouvrir une session (motif) | | | | | | ✓ |
| Inscrire un membre, modifier sa mise | ✓ | ✓ | ✓ | ✓ | | ✓ |
| Enregistrer une collecte, un rattrapage | ✓ (ses membres) | ✓ | ✓ (perm.) | ✓ | | ✓ |
| Demander l'annulation d'une collecte (depuis le téléphone) | ✓ | | | | | |
| Voir les demandes d'annulation | | ✓ | ✓ | ✓ | | ✓ |
| Approuver ou refuser l'annulation d'une collecte | | | | | | ✓ |
| Contrôler un carnet, réajuster la part société | | ✓ | | ✓ (perm.) | | ✓ |
| Saisir une commande | ✓ | ✓ | ✓ | ✓ | | ✓ |
| Valider une commande | | | ✓ (perm.) | ✓ | | ✓ |
| Préparer, remettre au commercial | | | | | ✓ | |
| Remettre au client | ✓ | | | | ✓ | |
| Solder un membre sans livraison | | | | ✓ | | ✓ |
| Consulter le journal des synchronisations rejetées | | ✓ (lecture) | | ✓ | | ✓ |
| Outils d'administration (reset, annulation en masse) | | | | demande | | ✓ |
| Paramètres tontine | | | | ✓ | | ✓ |

« perm. » : seulement si la permission est accordée ; le droit suit la permission, jamais le nom du profil.

**Permissions proposées** (contrôlées par `@PreAuthorize` sur chaque endpoint) : `ROLE_TONTINE_SESSION_MANAGE`, `ROLE_TONTINE_SESSION_CLOSE`, `ROLE_TONTINE_SESSION_REOPEN`, `ROLE_TONTINE_COLLECT`, `ROLE_TONTINE_COLLECTION_CANCEL_REQUEST`, `ROLE_TONTINE_ORDER_CREATE`, `ROLE_TONTINE_ORDER_VALIDATE`, `ROLE_TONTINE_DELIVER`, `ROLE_TONTINE_SETTLE_MEMBER`, `ROLE_TONTINE_SETTINGS`. **Existantes conservées** : `ROLE_TONTINE`, `ROLE_CONSULT_TONTINE`, `ROLE_EDIT_TONTINE`, `ROLE_DEL_TONTINE` (doublons), `ROLE_CANCEL_TONTINE_COLLECTION`, `ROLE_RESET_TONTINE_COLLECTIONS`, `ROLE_RESET_TONTINE_SOCIETY_SHARE`, `ROLE_TONTINE_CARNET_VERIFY`, `ROLE_TONTINE_MEMBER_PDF`, `ROLE_KPI_FINANCIER_TONTINE_*`. Les profils par défaut reçoivent les nouvelles permissions par migration (aucun droit ne disparaît pour un profil existant). Les contrôles par nom de profil (`user.is("GESTIONNAIRE")`…) sont dépréciés.

---

## 7. Pilotage : tableau de bord et indicateurs

Tableau de bord du module (maquette `01`), adapté au profil (GES, CR, SEC) et à l'agence.

| Indicateur | Définition | Cible / alerte (à confirmer) |
|---|---|---|
| **Épargne détenue** | Σ disponible des membres de la session (argent des clients) | Visible GES / ADM |
| **Part société acquise** | Σ part société validée ou calculée | — |
| **Couverture marchandise** | Valeur des commandes validées ÷ épargne détenue ; stock tontine disponible ÷ commandes à servir | < 100 % en orange |
| Collectes de la période | Montant et nombre ; rattrapages à part | Tendance |
| Taux de collecte | Perçu ÷ attendu (mise × jours écoulés) par commercial / session | ≥ 90 % |
| Membres dormants | Sans cotisation depuis N jours | Liste cliquable |
| Collectes non synchronisées | Téléphones avec collectes en attente > 24 h | Orange |
| Synchronisations rejetées | Rejets de la période (400 / 500), dont non renvoyés | Information |
| Annulations en attente | Demandées non décidées par l'administrateur, âge | Âge > 48 h orange |
| Carnets contrôlés | Membres dont le dernier mois est contrôlé ÷ membres | — |
| Commandes | À valider (âge), validées non préparées, prêtes non remises | Âge > 48 h orange |
| Remises | Livrées, solde sans livraison, reliquat total | — |
| Clôture de session | Étapes de la liste de contrôle satisfaites | Date de fin dépassée sans clôture : rouge |
| Chiffre d'affaires marchandises (tontine) | Valeur remise sur la période, fournie à Ventes | Lu par la clôture des ventes |

Points d'attention (`ely-attention-list`), du plus urgent au moins urgent, chacun avec son lien d'action.

---

## 8. Écrans et maquettes

Maquettes dans `docs/maquettes/tontine/` (après validation), sur le modèle de `docs/maquettes/vente/` et `finance/` : pages HTML autonomes, navigation 3 colonnes construite par un `assets/shell.js`, feuille `assets/tontine.css` aux noms des tokens `--ely-*`, charte marine `#0a2472`, langage « rapport v2 », composants `shared/ui` (`ely-page-header`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel`, `ely-pill`, `ely-segmented`, `ely-empty-state`, `ely-paginator`), bandeau « Maquette — simuler le profil » (`?profil=GES|CR|SEC|MAG`), tableaux paginés `data-paged="<total>"`. Jamais « domaine » : « module » et « fonctionnalités ». Chiffres fictifs. Web uniquement.

### 8.1 Menu du module Tontine (colonne de droite)

| Section | Fonctionnalité | Route proposée | Profils |
|---|---|---|---|
| — | Vue d'ensemble | `/tontine` | GES, CR, SEC |
| Sessions & membres | Sessions | `/tontine/sessions` | GES, ADM (lecture : CR, SEC) |
| | Membres | `/tontine/membres` | GES, CR, SEC |
| | Nouvelle adhésion | `/tontine/adhesion` | GES, CR, SEC |
| Cotisations | Collectes | `/tontine/collectes` | GES, CR, SEC |
| | Saisir une collecte | `/tontine/collectes/nouvelle` | CR, SEC, GES |
| | Contrôle de carnet | `/tontine/carnets` | CR, GES |
| | Part société | `/tontine/part-societe` | CR, GES |
| Commandes & remises | Commandes | `/tontine/commandes` | SEC, GES |
| | Remises | `/tontine/remises` | MAG, GES, SEC |
| | Stock tontine | `/tontine/stock` | MAG, GES |
| À traiter | Demandes et rejets | `/tontine/a-traiter` | GES, CR, SEC (lecture) ; ADM (décision) |
| Contrôle | Clôture de session | `/tontine/cloture` | GES, CR, ADM |
| Réglages | Paramètres | `/tontine/parametres` | GES, ADM |
| | Outils d'administration | `/tontine/outils` | ADM |

Les routes actuelles (`/tontine`, `/tontine/collectes`, `/tontine/livraisons`, `/tontine/doublons`, `/tontine/reset-collectes`, `member/:id`, `compare`, `magasinier`) sont **redirigées**, pas supprimées d'un coup. `features/tontine` et `features/stock-tontine` passent en composants standalone chargés à la demande (règle `frontend-lazy-loading-migration`).

### 8.2 Maquettes web

| Fichier | Écran | Objectif et contenu |
|---|---|---|
| `index.html` | Sommaire | Liens, légende des profils |
| `01-tableau-de-bord.html` | Vue d'ensemble | Indicateurs §7 par profil, engagement (épargne détenue, couverture), points d'attention, état de la session |
| `02-sessions.html` | Sessions | Liste annuelle / extraordinaire, état, dates, membres, épargne, part société ; création d'une session extraordinaire ; comparaison de sessions (reprend `compare`) |
| `03-membres.html` | Membres | Liste paginée, filtres (session, commercial, état du membre, dormants), totaux `/summary`, panneau latéral du membre |
| `04-fiche-membre.html` | Fiche membre | Onglets : cotisations (chronologie avec jour de cotisation et jour d'encaissement), historique des mises, part société, commande, contrôle de carnet, relais ; actions selon l'état |
| `05-adhesion.html` | Nouvelle adhésion | Client (avec ses autres adhésions), session, fréquence, mise, commercial initiateur, contrôles en direct |
| `06-collectes.html` | Collectes | Registre paginé (état, rattrapage, annulée), filtres, totaux, panneau de détail, demande d'annulation avec motif |
| `07-saisie-collecte.html` | Saisir une collecte | Membre, montant, jour de cotisation, aperçu de rattrapage, effet sur le solde et la part société, consentement |
| `08-carnets.html` | Contrôle de carnet | Contrôles par commercial et mois, écarts, pièces liées, décisions, PDF de vérification |
| `09-part-societe.html` | Part société | Politique en vigueur, membres à valider, réajustements, historique, effet sur le solde et le plafond |
| `10-commandes.html` | Commandes | Pipeline `À commander → En attente → Validée → Prête → Remise`, plafond, validation par lot, demande de stock liée |
| `11-remises.html` | Remises | Calendrier des remises, bon de remise, reçu avec code d'authenticité, reliquat, solde sans livraison, doublons rejetés |
| `12-stock-tontine.html` | Stock tontine | Par commercial : stock sorti, commandes à servir, couverture, demandes et retours de stock (circuit unifié) |
| `13-a-traiter.html` | Demandes et rejets | Onglets : demandes d'annulation de collecte (ADM décide, GES / SEC / CR voient), réajustements de part société en attente, journal des synchronisations rejetées (historique 400 / 500, lecture seule) |
| `14-cloture-session.html` | Clôture de session | Clôture automatique à la date de fin : préparation en lecture seule (§5.7), prolongation motivée, fiche de clôture PDF, réouverture motivée (ADM) |
| `15-parametres.html` | Paramètres de la tontine | Paramètres de la session (date de fin de collecte, règle de clôture automatique), validation automatique des commandes, plafond de collecte, ancienneté maximale d'un rattrapage, dormant (N jours) ; la part société V3 est fixe |
| `16-outils.html` | Outils d'administration | Archive et remise à zéro, annulation en masse d'un commercial, recalcul de la part société, double validation, historique des exécutions |

### 8.3 Mobile : pas de maquette dans ce livrable

Voir §10. Les écrans mobiles (collecte, adhésion, fiche membre, commande, remise, collectes refusées, fin de journée) sont une étape ultérieure, après validation des écrans web.

---

## 9. Écarts avec le backend

### 9.1 API (préfixe `/api/v2/tontine`)

| Besoin | Existant | Écart |
|---|---|---|
| Sessions, clôture, réouverture | `/api/v1/tontines/sessions/*`, `/sessions/current/{close,reopen}` | `GET /sessions` paginé, `POST /sessions/{id}/close-checks` (liste de contrôle), `POST /sessions/{id}/close`, `POST /sessions/{id}/reopen` (motif), `@PreAuthorize` sur chacun ; ancien `current/reopen` (E2E) supprimé de la production |
| Membres | `/members` (non paginé), `/members/history` | `GET /members` paginé + `/summary`, filtres session / commercial / état / dormants ; états du §5.2 |
| Collectes | `POST /collections`, `DELETE /collections/{id}`, `/api/v1/tontine-collections/web/list` | Deux dates explicites (`cotisationDate`, `receivedOn`), `POST /collections/{id}/cancel-requests` (COM) + `POST …/decision` (ADM seul) |
| Synchronisations rejetées | seulement `tontine_delivery_conflict` | Table `tontine_sync_rejection` + `GET /sync-rejections` paginé (lecture seule) alimentée par le gestionnaire d'erreurs des endpoints de synchronisation (400 / 409 / 500) ; aucune décision |
| Commandes / remises | `/api/v1/tontines/deliveries/*` | `/api/v2/tontine/orders` (états, validation par lot, `READY`), `/api/v2/tontine/handovers` (remise transactionnelle, reliquat), `@PreAuthorize` rétablis ; `deliver` ne dépend plus du nom de profil |
| Solde sans livraison | — | `POST /members/{id}/settle-without-delivery` (motif, restitution ou report) |
| Stock tontine | `StockTontine*Controller`, `TontineStock*` | Demandes et retours **uniquement** via `commercialstock` (activité `TONTINE`) ; contrôleurs hérités dépréciés |
| Part société | `/members/{id}/society-share-adjustments`, migration admin | Une politique ; `POST /members/{id}/society-share/validate` ; validation de masse |
| Tableau de bord | `/api/v1/tontine/dashboard` (3 indicateurs) | Indicateurs §7, par agence, avec engagement et couverture |
| Chiffre d'affaires marchandises | — | Port `tontine.api` lu par la clôture des ventes (valeur remise par jour) |
| Outils d'administration | `TontineCollectionReset*`, void commercial | Double validation, aperçu obligatoire |

### 9.2 Services et modèle

- **Dépréciation systématique** (`@Deprecated(forRemoval = true)`, renvoi vers le remplaçant) : `TontineStockService` et le reste du silo `TontineStock*`, `StockTontineRequest*` / `StockTontineReturn*` et leurs contrôleurs, `TontineService.closeCurrentSession / reopenCurrentSessionForE2e`, `TontineDeliveryService.isManager`, politiques `V1` et `V2` de part société après migration des données (q. 3), `deliveryStatus.PENDING` à double sens, `TontineSessionScheduler` en tant que moteur de clôture.
- **Montants exacts.** `BigDecimal` / `numeric(19,2)` pour : `TontineCollection.amount / confirmedAmount / societyShareAmount`, `TontineMember.totalContribution / availableContribution / societyShare* / amount`, `TontineDelivery.*Amount / remainingBalance / projectedBalance / availableAtOrder`, `TontineDeliveryItem`, `TontineSession.totalRevenue`, `ClientAccountMovement`, solde du compte client ; les politiques de répartition et le calculateur de plafond sont réécrits en `BigDecimal` avec un **test de parité** (rejeu de toutes les collectes de production : mêmes soldes au franc près, sinon rapport des écarts).
- **Horloge.** `Clock` injecté dans `TontineService`, `TontineDeliveryService`, `TontineSessionService`, `TontineSessionScheduler`, `TontineCreditCreationService` ; les entrées ArchUnit gelées du module sont retirées du magasin à chaque lot.
- **Remise.** `TontineDeliveryService.deliverDelivery` : une transaction (stock par `CommercialStockFacade`, vente `TONTINE`, reliquat, état, événement) ; coût de la ligne = coût de couche ; `TontineCreditCreationService` ne lit plus `articles.purchasePrice`.
- **Registre Finance.** Écrit par la collecte avec le **jour d'encaissement** ; les rattrapages portent le jour de cotisation pour la ventilation du guichet ; le contrôle terrain pointe vers sa pièce.
- **Périmètre.** `agency_id` filtré côté serveur sur toutes les listes ; unicité de la session annuelle par `(agency_id, year)` (q. 11).

### 9.3 Migrations Flyway proposées

Dernière migration sur `migration-develop` : **`V101`** (Finance, PR 316) ; `V052`–`V061` restent réservées à `main` ; `V079`–`V080` au stock (lot 7) ; les numéros de Ventes (`V081`–`V089`) et Finance (`V090`–`V101`) sont pris. La refonte Tontine commence à **`V102`** (si un autre chantier prend ce numéro avant, prendre le suivant libre ; vérifier `git ls-tree origin/migration-develop` à chaque lot) :

| Migration | Contenu |
|---|---|
| `V102__tontine_amounts_to_numeric.sql` | Passage en `numeric(19,2)` des colonnes du §9.2 (collectes, membres, livraisons, lignes, session, mouvements de compte client) ; `numeric(19,4)` pour la part société intermédiaire si le calcul le demande |
| `V103__tontine_permissions_and_states.sql` | Permissions `ROLE_TONTINE_*` rattachées aux profils par défaut ; valeurs d'état `ORDER_AWAITING`, `SETTLED_NO_DELIVERY` ; migration des `PENDING` ; paramètres `TONTINE_*` |
| `V104__tontine_session_closure.sql` | `tontine_session_closure` (session, contrôles, résultat, auteur, motif de réouverture), `agency_id` obligatoire et unicité `(agency_id, year)` pour l'annuelle |
| `V105__tontine_collection_dates_and_cancel.sql` | Colonnes `cotisation_date`, `received_on` (reprise depuis `accounting_date` / `operation_date`), `tontine_collection_cancel_request` (collecte, demandeur, motif, décision, décideur) |
| `V106__tontine_sync_disputes.sql` | `tontine_sync_dispute` (référence mobile, commercial, type de pièce, charge utile, motif, décision) |
| `V107__tontine_settlement.sql` | `tontine_member_settlement` (membre, nature : restitution / report, montant, pièce de trésorerie, auteur), lien `ClientAccountMovement` |

Chaque DDL met à jour `backend/src/main/resources/ai/schema-catalog.json`.

---

## 10. Mobile

> Hors du livrable de maquettes actuel (web uniquement). À reprendre après la validation des écrans web. L'**API de synchronisation reste compatible** pendant les lots 1 à 7 : aucun contrat mobile n'est cassé avant le lot 9.

- **Règles à ne plus recopier.** Le téléphone reçoit du serveur, à chaque synchronisation, un **instantané daté** par membre (solde, part société, plafond, état, session, politique) et **vérifie** ; il ne porte plus `tontine-calculation.service.ts`, `tontine-society-share.service.ts`, `tontine-order-ceiling.service.ts` comme sources de vérité. Calcul local conservé uniquement comme **aperçu hors ligne**, marqué « estimation ».
- **Collecte.** Référence générée sur le poste (idempotence), deux dates (jour d'encaissement, jour de cotisation), état local `PENDING_SYNC`, état **« Refusée »** avec le motif reçu du serveur (litige ouvert) ; un refus **ne bloque pas** les autres pièces du lot.
- **Adhésion et commande.** Mêmes états ; commande refusée en doublon : comportement actuel (409, pas de repli hors ligne).
- **Fin de journée.** La journée locale signée (Finance, SQLite v45) inclut les collectes ; une collecte annulée ou refusée après signature apparaît dans le récapitulatif du lendemain.
- **Local-first conservé** : écriture SQLite d'abord, API à la synchronisation seulement (règle `mobile-local-first-architecture`), filtre `commercialUsername`.
- **Bascule.** Avant la mise en production, tous les téléphones **synchronisent** leurs collectes en attente (contrôle par commercial dans la clôture de session) ; la bascule ne détruit aucune cotisation saisie hors ligne ; montée de schéma SQLite et version (`package.json`, `environment.ts`, `environment.prod.ts`, règle `mobile-version-bump`).
- **Collectes de rattrapage et listes** : pagination et délai de rattrapage lus dans l'instantané.

---

## 11. Mise en œuvre par lots

| Lot | Contenu | Dépend de | Priorité |
|---|---|---|---|
| **1. Droits, horloge et états** | `@PreAuthorize` sur chaque endpoint (sessions, collectes, livraisons, stock tontine) et test d'intégration par endpoint ; fin de l'outil `reopen` E2E ; permissions `ROLE_TONTINE_*` ; `Clock` injecté ; état de membre sans ambiguïté ; **`@Deprecated(forRemoval = true)`** sur les contrôles par nom de profil | — | **Avant janvier 2027** |
| **2. Un seul stock tontine** | Remise sur `CommercialStockFacade` (coût de couche, transaction unique), demandes et retours par `commercialstock` uniquement, contrôle stock `TontineStock` ↔ stock continu, anciens contrôleurs dépréciés | Stock v2 et Ventes lot 1 (faits) | **Avant janvier 2027** |
| **3. Montants exacts** | `V102`, `BigDecimal` dans les politiques, le calculateur de plafond, les DTO ; test de parité sur les données de production | 1 | Haute |
| **4. Clôture de session et soldes** | Liste de contrôle, clôture manuelle de toute session, réouverture motivée, état `SETTLED_NO_DELIVERY`, règle du reliquat, session soldée sans blocage (`V103`, `V104`, `V107`) | 1, 3 | Haute |
| **5. Collectes et rejets** | Deux dates, annulation par demande (COM) / décision (ADM), journal des synchronisations rejetées (`V105`, `V106`) | 1, 3 | Haute |
| **6. Listes, fiches et pilotage** | API v2 paginée, tableau de bord §7 (engagement, couverture, dormants), migration de `features/tontine` en standalone, navigation §8.1 | 1 | Haute |
| **7. Commandes et remises** | Pipeline `READY`, validation par lot, plan de remise, reçu et bon de remise, fiche de clôture PDF | 2, 4 | Moyenne |
| **8. Nettoyage (itération de suppression)** | Suppression de tout ce qui est `@Deprecated(forRemoval = true)` : silo `TontineStock*`, `StockTontine*`, politiques V1 / V2 de part société, ancien contrat | Production stable | Après production |
| **9. Alignement mobile** | Maquettes puis écrans mobiles (§10) | 4, 5 | Après les écrans web |

Chaque lot : changelog par composant, guide utilisateur + index RAG, `schema-catalog.json`, memory-bank, **table des cas du §12 avec un test par ligne** (unitaires + intégration Testcontainers sur collecte, annulation, remise, clôture).

---

## 12. Cas qui faussent l'opération, reprise des données et risques

### 12.1 Table de départ (à compléter et à tester à chaque lot)

| # | Cas | Ce qui doit rester vrai |
|---|---|---|
| K1 | Même collecte rejouée (double clic, synchro répétée, deux téléphones) | Une seule collecte, un seul effet sur le solde et sur le registre « à verser » (clé = référence de la pièce, pas empreinte du montant) |
| K2 | Deux collectes légitimes de même montant le même jour pour le même membre | Les deux existent |
| K3 | Collecte saisie hors ligne avant la clôture de session, synchronisée après | Enregistrée à sa date réelle et tracée ; jamais détruite ; si une règle la refuse, rejet journalisé et le commercial corrige et renvoie |
| K4 | Rattrapage sur un jour passé, journée de caisse close | Inscrit sur la première journée ouverte, avec sa date réelle ; jour de cotisation inchangé |
| K5 | Annulation d'une collecte déjà versée au guichet | À-verser corrigé par ligne négative ; écart de versement décidé par Finance ; jamais de disparition d'argent |
| K6 | Annulation d'une collecte qui laisse une commande validée sans solde | Refusée avec le chiffre de l'écart |
| K7 | Part société réajustée puis nouvelle collecte | Le réajustement prime (règle du 2026-11-27) ; pas de recalcul silencieux |
| K8 | Deux commandes pour le même membre (deux téléphones) | Fusion si le plafond couvre, sinon refus 409 + trace (règle actuelle) |
| K9 | Remise : le stock du commercial est insuffisant ou le plafond a baissé | Refus **avant** toute écriture ; aucune vente `TONTINE`, aucun reliquat, aucun mouvement de stock |
| K10 | Remise : l'écriture suivante de la chaîne échoue (stock, vente, reliquat) | Tout est annulé (une transaction) ; le membre reste `COMMANDE VALIDÉE` |
| K11 | Remise rejouée ou deux remises simultanées | Une seule ; la seconde est tracée comme conflit |
| K12 | Clôture de session avec des collectes non synchronisées | Bloquée ou avertie selon la liste de contrôle, jamais silencieuse |
| K13 | Collecte ou adhésion sur session close | Rejetée (400) et journalisée ; le commercial corrige (sauf complément de solde à la remise) |
| K14 | Réouverture d'une session après une remise | Refusée sauf ADM avec motif |
| K15 | Utilisateur sans permission appelle un endpoint | 403 (test par endpoint) ; aucun contrôle par nom de profil |
| K16 | Utilisateur d'une autre agence | Ne voit ni ne modifie rien hors de son périmètre (filtre serveur) |
| K17 | Contrôle de carnet qui crée une collecte de contrôle | Ne double pas l'argent déjà compté ; pointe vers sa pièce |
| K18 | Membre jamais commandé | Session pouvant se solder par « solde sans livraison » (restitution ou report), tracée |
| K19 | Reliquat de remise | Un mouvement de compte client avec pièce, `numeric`, jamais une écriture directe |
| K20 | Changement de commercial (relais) en cours d'année | L'historique des collectes reste attribué au commercial de la ligne |
| K21 | Rejeu de toutes les collectes en `BigDecimal` | Mêmes soldes que les `double` au franc près, ou rapport d'écart exploitable |
| K22 | Heure du serveur ≠ heure locale (fuseau) | Une date métier vient de la pièce ou du `Clock`, jamais de l'horloge système |
| K23 | Chiffre d'affaires marchandises | Une remise est comptée une fois (crédit `TONTINE` ou compteur du rapport, pas les deux) |

### 12.2 Reprise des données et risques

| Risque | Parade |
|---|---|
| Conversion `double` → `numeric(19,2)` : arrondis déjà présents en base | Test de parité sur une copie de production ; rapport des écarts avant bascule ; arrondi au franc documenté |
| Session 2026 en cours de clôture pendant la migration | Calendrier convenu avec le propriétaire (q. 4) : lot 1 et 2 avant la clôture ; clôture de 2026 avec la liste de contrôle seulement si les lots 3 à 5 sont en place, sinon avec l'ancien mécanisme et vérification manuelle |
| Deux stocks tontine divergents déjà en production | Script de contrôle (lecture seule) par commercial et article avant bascule ; réalignement par inventaire plutôt que par script |
| `PENDING` à double sens : migration de données | Règle : `PENDING` avec commande présente → `ORDER_AWAITING` ; sans commande → `À COMMANDER` ; rapport des cas ambigus |
| Téléphones avec collectes hors ligne à la bascule | Synchronisation obligatoire avant mise à jour ; clôture de session qui les liste ; aucune ancienne version après le contrôle de version au login |
| Part société : politique V1 / V2 encore sur des sessions anciennes | Politique figée par session (existant) ; V1 / V2 conservées en lecture jusqu'à la clôture des sessions concernées, puis lot 8 |
| Ancien code laissé trop longtemps | Tout est marqué `@Deprecated(forRemoval = true)` dès son remplacement ; lot 8 planifié dès la mise en production |
| Charge de validation (annulations, commandes) | Paramètres, validation par lot dans « À traiter » |
| Coût du lot « montants exacts » | Isolé (lot 3), derrière le test de parité, sans changer l'API de synchronisation mobile |

---

## 13. Questions métier ouvertes

| # | Question | Pourquoi elle compte | Ma proposition |
|---|---|---|---|
| 1 | **Reliquat** : à la remise, le solde non commandé va sur le compte du client. Que peut-il en faire : report sur la session suivante, achat, **remboursement en espèces** ? | Un argent client sans sortie définie est un passif | **Décidé le 2026-12-04 : ajouté au compte du client.** Réponse du propriétaire. |
| 2 | **Membre qui ne veut plus de marchandise** (ou quitte) : remboursement ? quand, par qui, avec quelle retenue (part société due) ? | Détermine l'état « solde sans livraison » | Décision GES, motif, part société retenue selon la règle, pièce de trésorerie |
| 3 | **Part société** : la règle V3 (une mise par mois entamé, puis par bloc de 31 jours) est-elle **la seule** pour 2027 ? Peut-on retirer V1 et V2 ? Quand est-elle un produit de l'entreprise (à la collecte, à la clôture, à la remise) ? | Une politique unique simplifie téléphone et serveur ; la date de reconnaissance sert à la clôture d'exercice | **Décidé :** V3 est la seule règle pour l'instant. Précision du 2026-12-04 : la part société est **prélevée sur la première collecte de chaque palier de 31 jours** (ex. : début en février, 100 F versés le 1er février = part société) ; les collectes suivantes du palier alimentent le **solde disponible**. Elle est donc acquise à l'entreprise **au moment de la collecte**. |
| 4 | **Clôture de la collecte** : manuelle guidée (GES / ADM) ou automatique à la date de fin ? Et le calendrier pour la **session 2026** (à quelle date, quel lot sera prêt) ? | Le job de 01 h n'a pas de liste de contrôle | **Décidé :** clôture **automatique** selon les paramètres de la session. Reste : calendrier de la session 2026. |
| 5 | **Annulation d'une collecte** : qui demande, qui approuve, fenêtre de temps (3 j / 7 j comme les versements) ? Autorisée après versement au guichet ? | Risque d'argent disparu | **Décidé :** le commercial demande, **seul l'administrateur valide**, GES et SEC voient la demande ; permis après versement. |
| 6 | **Plafond de commande** : « le plus grand du solde prévisionnel et du solde net cotisé » est-il toujours voulu ? Un plafond par membre / commercial en plus ? | Règle clé du risque de crédit tontine | Conserver |
| 7 | **Qui remet la marchandise au client** : le commercial sur le terrain, le magasinier sur place, ou les deux ? Un reçu signé est-il obligatoire ? | Détermine le droit `ROLE_TONTINE_DELIVER` et le contrôle de la remise | **Décidé le 2026-12-04 : le commercial livre le client** ; le magasinier ne remet la marchandise qu'au commercial (sortie de stock). Reçu avec code d'authenticité, signature du client (proposition conservée) |
| 8 | **Stock** : la marchandise des commandes validées est-elle **réservée au magasin dès la validation** ou à la date de remise planifiée ? Le stock tontine du commercial reste-t-il séparé du stock crédit (activité) ? | Couverture et réservations | **Décidé le 2026-12-04 : réservation à la date de remise** (pas à la validation). Activités `CREDIT` et `TONTINE` séparées (proposition conservée) |
| 9 | **Prix** : les articles tontine ont-ils un prix distinct du crédit (grille, conditionnements) ? Comment se calcule la marge d'une vente tontine (prix − coût de couche, part société en plus) ? | Indicateur de marge et rapport v2 | Marge = prix de remise − coût de couche ; part société séparée |
| 10 | **Seuils** : ancienneté maximale d'un rattrapage (jours), « dormant » (jours sans cotisation), plafond d'une collecte, contrôle de carnet bloquant ou seulement averti avant clôture | Paramètres et listes de contrôle | 7 jours, 15 jours, 5 × la mise, avertissement |
| 11 | **Agences** : une session annuelle **par agence** et par année, ou une session globale ? Le job de clôture et les rapports sont-ils par agence ? | Aujourd'hui l'unicité est par année | **Décidé :** une session annuelle **par agence**. |
| 12 | **Outils d'administration** (remise à zéro des collectes, annulation en masse) : sont-ils encore nécessaires après la clôture guidée ? Double validation GES + ADM ? | Réduire la surface d'erreur | **Décidé le 2026-12-04 : maintenus** (double validation GES + ADM conservée) |
| 13 | **Reçu de cotisation** remis au membre à chaque collecte (code `ELY-XXXX-XXXX`) ? Relevé de compte du membre dans l'espace client ? | Règle `receipt-authenticity` ; confiance du client | Relevé dans l'espace client, reçu papier à la demande |
| 14 | **Clôture des ventes du jour** : la tontine ajoute-t-elle des contrôles (collectes non synchronisées, annulations en attente) à la liste du plan Ventes §5.7 ? | Cohérence des clôtures | Oui, trois lignes supplémentaires |
| 15 | **Espace client** : quelles données tontine exposer (solde, historique, commande) dans la refonte ? | Hors du livrable, mais l'API le sert | Lecture seule, après le lot 6 |

Questions 1, 3, 4, 5, 7, 8, 11 et 12 tranchées le 2026-12-04 (voir la colonne « Ma proposition »). Autres décisions du même jour : **pas de litiges de synchronisation** (journal des rejets 400 / 500 en lecture seule, le commercial corrige et renvoie), valable aussi pour les remises. Les autres questions restent ouvertes ; les maquettes montrent la proposition par défaut.
