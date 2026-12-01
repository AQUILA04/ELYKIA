---
name: Refonte du module Finance & Caisse
overview: Refonte métier du module Finance & Caisse d'ELYKIA (journée de chaque commercial et « à verser », versements, caisse des versements, coffre, banque et Mobile Money, dépenses, mouvements de trésorerie, écarts et dettes de caisse, surplus, remises au gestionnaire, arrêté de caisse du jour et clôture du mois, rapport journalier), dans la continuité des refontes Stock (PR 310) et Ventes (PR 312). Livrable 1 = ce plan et les maquettes web de docs/maquettes/finance/, à valider avant toute implémentation.
status: Proposition à valider (2026-12-01). Aucun code applicatif. Questions métier ouvertes au §13.
branch: claude/finance-redesign-maquettes-94ff48
maquettes: docs/maquettes/finance/
---

# Refonte du module Finance & Caisse

> **Statut : proposition à valider (2026-12-01).** Plan et maquettes seulement, aucun code applicatif. Les questions métier du §13 doivent être tranchées avant le lot 1.
>
> **Règle de transition (s'applique à tout le chantier).** Tout ancien mécanisme remplacé (journée comptable globale, « caisse » ouverte par commercial, TFJ, opérations et dépôts d'agence saisis à la main, remise de période mensuelle, contrôles par nom de profil…) est marqué **`@Deprecated(forRemoval = true)`** côté Java (et `/** @deprecated */` côté TypeScript) **dès que son remplaçant existe**, avec un renvoi vers le remplaçant. Il ne reçoit plus de nouvelle fonctionnalité. Il est conservé le temps de la mise en production et de la vérification sur le nouveau code, puis supprimé en bloc dans une **itération de nettoyage** (lot 9).
>
> **Frontière avec le module Ventes (déjà fusionné).** La caisse « ventes comptant » (point de vente, sessions par caissier et par agence, Flooz et Mixx by Yas, Z de caisse) reste dans **Ventes**. Une vente caisse n'alimente jamais la journée ni le « à verser » d'un commercial. La clôture des ventes du jour (`/sales/day-close`, 21 h, SEC / GES / ADM) exige que les journées des commerciaux soient versées : la Finance lui **fournit** ce contrôle, sans dupliquer la clôture. La Finance ne reçoit de la caisse ventes que l'argent remis après le Z (§5.4).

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

La refonte des ventes a fixé une règle : **un encaissement appartient à une seule caisse** (journée du commercial pour le terrain, session de caisse pour le comptoir). La Finance est l'aval de cette règle : elle reçoit l'argent du terrain (versements), l'argent du comptoir (remise après le Z), paie les dépenses et suit l'argent jusqu'au coffre et à la banque. Aujourd'hui, elle le fait mal sur quatre points :

1. **Pas de multi-agence réel.** La journée comptable est **une seule ligne par date** pour toutes les agences (`accounting_day.accounting_date` unique), ouverte et basculée automatiquement sous un verrou Java. La remise de période (`cash_period_remittance`) est unique par mois, toutes agences confondues. Les versements (`cash_deposit`) n'ont pas d'agence.
2. **Le « à verser » est un compteur, pas un registre.** `DailyCommercialReport.totalAmountToDeposit` est incrémenté par une dizaine d'écouteurs d'événements, certains dans la transaction, d'autres après le commit. Un écouteur qui échoue fausse le « à verser » sans trace, et rien ne permet de le recalculer.
3. **L'argent n'est pas suivi après le versement.** Il n'y a ni caisse des versements, ni coffre, ni banque : les « opérations agence » et « dépôts agence » sont des totaux **saisis à la main** (encaissement, dépense, solde), sans lien avec les versements réels. Les dépenses sont « déduites » de la remise mensuelle au lieu d'être payées depuis une caisse.
4. **Les contrôles reposent sur le nom du profil** (`user.is(SECRETARY)`, `user.is(GESTIONNAIRE)`) et sur des permissions d'indicateurs détournées (`ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` autorise une réallocation de surplus). Deux mécanismes concurrents traitent le surplus (réallocation et imputation sur dette), et la clôture des ventes n'a **pas encore** le contrôle « journées versées » que son plan annonce.

La cible tient en une phrase : **chaque franc encaissé par un commercial est une ligne de son registre « à verser » ; chaque versement, remise, dépense ou dépôt en banque est un mouvement entre deux comptes de trésorerie de l'agence ; chaque soir, la journée de chaque commercial est soldée (versée, ou son écart décidé), puis l'agence arrête sa caisse ; chaque mois, l'agence clôture.**

Le module **Finance & Caisse** gagne : un tableau de bord par profil, les **journées des commerciaux** (à verser, versé, écart), un **guichet de versement** avec billetage et reçu, la **trésorerie de l'agence** (caisse des versements, coffre, banque, Flooz, Mixx by Yas) avec journal et comptages, un circuit de **dépenses** (demande, approbation, paiement, justificatif), une file **écarts et dettes de caisse**, la gestion des **surplus**, les **remises au gestionnaire**, l'**arrêté de caisse du jour** et la **clôture du mois**.

---

## 2. Analyse de l'existant

### 2.1 Backend — module `finance` (`com.optimize.elykia.finance`, ~130 classes, 13 contrôleurs)

| Brique | Classes | Ce qu'elle fait | État |
|---|---|---|---|
| Journée comptable | `AccountingDay` (`agency_id` + `accounting_date` **unique**), `AccountingDayService`, `AccountingDayStepExecutor`, `DailyAccounting` (`CURRENT` / `OLD`) | Une journée `OPENED` ; `ensureAccountingReadyForOperations` bascule la veille et ouvre le jour sous `synchronized` ; à l'ouverture, ferme en masse toutes les « caisses » restées ouvertes | Globale de fait (date unique), verrou Java (ne tient pas à plusieurs instances), bascule automatique au premier appel |
| « Caisse » du commercial | `DailyAccountancy` (`systemBalance`, `realBalance`, `status` `MISSING` / `SURPLUS` / `COMPLIANT`, `ticketingJson`, `isOpened`), `DailyAccountancyService`, `/api/v1/cash-desks/{open,close,is-opened,ticketing}` | Une ligne par commercial et par jour ; ouverte **par le mobile à chaque synchronisation** (`checkAndOpenCashDesk`) ; billetage en JSON libre ; statut calculé seulement si `realBalance ≠ 0` | Doublon du rapport journalier ; écart jamais exploité |
| TFJ (web) | `features/cash-desk/tfj`, `POST /api/v1/credits/recoveries/batch`, `default-daily-stake`, `special-daily-stake` | Saisie des recouvrements d'un commercial au guichet, par multiplicateur de mise, puis billetage | Relève du recouvrement (module Ventes, `/sales/recoveries`) |
| Rapport journalier | `DailyCommercialReport` (≈35 compteurs : ventes, recouvrements, tontine, nouveaux comptes, avances, chef de recouvrement, reliquats, rattrapages, **à verser**, **versé** par catégorie, couverture par surplus), `DailyCommercialReportPersistence`, `DailyReportController` (`/api/daily-commercial-reports`, cockpit, fiche commercial, synthèse annuelle, PDF) | Une ligne par commercial et par jour, alimentée par `reporting.DailyReportEventListener` (11 écouteurs, `@EventListener` et `@TransactionalEventListener(AFTER_COMMIT)` mélangés) | Compteurs non recalculables ; sert à la fois au pilotage et à l'argent |
| Journal des opérations | `DailyOperationLog` (`OperationType` : `CREDIT_COLLECTION`, `TONTINE_COLLECTION`, `CASH_DEPOSIT`, `CASH_DEPOSIT_CANCEL`, `NEW_ACCOUNT`, `ADHESION_*`, `SURPLUS_REALLOCATION`…), `DailyOperationService`, `/api/daily-operations` (+ totaux, PDF) | Trace descriptive de chaque opération d'argent d'un commercial | Proche d'un registre, mais sans clé d'idempotence, sans lien typé vers la source ni catégorie de versement |
| Versements | `CashDeposit` (montant, ventilation crédit / tontine / nouveaux comptes / surplus, billetage JSON, `receivedBy`, `depositGroupId`, lignes filles de rattrapage tontine, lien remise), `CashDepositService` (595 lignes), `CashDepositCatchupAllocator` / `CashDepositCatchupService`, `CashDepositCategoryCalculator`, `/api/cash-deposits` | Saisie au guichet, idempotence par référence, ventilation, rattrapages tontine répartis par jour de cotisation, imputation des contrôles terrain (`FieldControlDebtPort`), annulation par contre-écriture | Pas d'agence ; annulation réservée au GES / ADM **par nom de profil**, délai de 3 jours codé en dur ; pas de reçu numéroté ; espèces seulement |
| Surplus | `CashSurplusReallocation` (+ lignes), `CashSurplusReallocationService` (629 lignes), `/api/cash-deposits/reallocate-surplus` (+ `preview`) | Réaffecte le surplus d'un commercial sur ses manquants d'une période | Protégé par `ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` (permission d'indicateur) ; concurrent de l'imputation `CASH_SURPLUS` du module dettes |
| Remise de période | `CashPeriodRemittance` (année, mois, totaux par catégorie, dépenses liées, net, `PENDING` → `RECEIVED`, `RemittanceInitiator` `SECRETARY` / `MANAGER`), `CashPeriodRemittanceService` (520 lignes), `/api/cash-period-remittances` | Le SEC remet au GES les versements du mois, moins les dépenses choisies ; le GES accuse réception | **Une remise par mois pour toute l'entreprise** ; droits par nom de profil ; dépenses « déduites » au lieu d'être payées |
| Dépenses | `Expense` (`agency_id`, type, montant `BigDecimal`, date, description, référence), `ExpenseType`, `ExpenseService`, `SupplyExpensePortAdapter` (dépense créée par une réception fournisseur), `/api/v1/expenses`, `/api/v1/expense-types` | Saisie directe, liste, KPI par période, suppression (`ROLE_CANCEL_EXPENSE`) sauf si incluse dans une remise reçue | Pas de demande ni d'approbation, pas de justificatif, pas de caisse de paiement ; suppression physique |
| Opérations et dépôts d'agence | `AgencyDailyReport` (encaissement, dépense, solde **saisis**), `AgencyWeeklyReport`, `AgencyWeeklyDeposit` (`NORMAL` / `SURPLUS` / `MANQUE`), `/api/v1/agency-daily-reports`, `/api/v1/agency-weekly-reports`, `/api/v1/agency-weekly-deposits` | Déclaration manuelle quotidienne puis hebdomadaire de l'agence | Sans lien avec les versements, les dépenses ni la banque |
| Rapports | `CommercialCockpitService`, `CommercialReportMonthly`, `MonthlyReportStorageService`, `AgencyDailyReportService`, `DailyReportPdfService` | Cockpit équipe, fiche commercial, rapport mensuel stocké | Le cockpit est un outil de pilotage ; il porte aussi la saisie des versements et la remise |
| Caisse ventes comptant | `CashSalesRegisterSession` / `Entry`, `CashRegisterPayment`, `CashSalesRegisterService`, `/api/v1/cash-sales-register` | Sessions du point de vente (refonte Ventes, `V081`, `V082`, `V088`) | Code physiquement dans `finance`, fonctionnellement dans **Ventes** ; reste tel quel, la Finance ne lit que le Z (§5.4) |
| Ports SPI | `CreditAccountingPort`, `FieldControlDebtPort` (→ `sale`), `TontineCatchupQueryPort` (→ `tontine`), `CashDeskDailyOperationPdfPort`, `CommercialYearlyPortfolioPort`, `CashSalesRegisterPort` | Dépendances inversées vers Ventes et Tontine | Base saine pour la suite (pas de cycle Modulith) |
| Tableau de bord | `FinanceModuleDashboardController` (`/api/v1/finance/dashboard`) | 4 indicateurs : versements de la période, nombre, journée comptable ouverte, dépôts d'agence en manque | Toutes agences confondues ; aucun écart, aucune trésorerie, aucune dépense |

### 2.2 Modules voisins

| Module | Lien avec la Finance |
|---|---|
| `sale` | Émet les encaissements du terrain (`CreditCollectionEvent` : recouvrements, avances, comptant terrain). Porte les **dettes** (`DebtService`, `DebtDocument`, `DebtType.CASH_SHORTAGE` / `CASH_SURPLUS`, constitution journalière ou mensuelle à partir de `computeCashGapForDay/Month`, lignes « Avances », « Recouvrements », « Tontine », « Nouveaux comptes », **« Ventes au comptant »**, « Déclaré », « Versé »). Porte la **clôture des ventes** (`SaleDayClosureService`, `V086`) : contrôles sessions de caisse, annulations, échanges, ventes payées non remises — **pas de contrôle des versements**. |
| `reporting` | `DailyReportEventListener` : met à jour les compteurs du rapport journalier (à verser compris). |
| `tontine` | Collectes et rattrapages (`TontineCatchupQueryPort`) : alimentent le « à verser ». |
| `client` | Adhésions (`ADHESION_PERSONAL / BUSINESS / EVENT / TOP_UP`) et soldes des nouveaux comptes : alimentent le « à verser ». |
| `carnet` | Contrôles terrain : imputation sur versement (`FieldControlDebtPort.imputeFieldControlFromDeposit`). |
| `inventory` | Réception fournisseur → dépense d'approvisionnement (`SupplyExpensePort`). |

### 2.3 Frontend admin

- Module **Finance & Caisse** (`app-modules.registry.ts`) : « Ouverture / Fermeture » (`/cash-desk/open`), « Opération journalière » (`/cash-desk/daily-operation`), « Journée comptable » (masqué), « Dépenses », « Types de dépense », « Opérations agence » (`/operation/list`), « Dépôts agence » (`/deposit/list`), « Frais de retrait » (`/configuration/mobile-money/frais-retrait`).
- **Tous en NgModule** : `features/cash-desk` (ouverture, opération journalière, billetage, TFJ), `features/accounting-day`, `features/deposit`, `features/expense`, `features/operation`.
- Le **rapport journalier** est dans le module **Pilotage** (`/report/daily` : cockpit, `daily/classic` 1 065 lignes, `deposits`, `journal`, `remittance`, `recovery`, fiche commercial) en NgModule (`report.module.ts`) ; la saisie d'un versement (`cash-deposit-modal`), la réallocation de surplus et la remise de période y vivent.
- Les **dettes** (`features/debt`, `/debts`) sont dans le menu **Ventes & Recouvrement**.
- Le tableau de bord générique du module vient de `features/module-home` (indicateurs du §2.1).

### 2.4 Mobile (`mobile/`, Ionic 9, local-first SQLite)

- `features/rapport-journalier` : rapport du jour **calculé localement** (recouvrements, distributions, tontine, comptes) et PDF.
- `core/services/cash-desk.service.ts` et `synchronization.service.ts` : appellent `/api/v1/cash-desks/is-opened` puis `/open` **à chaque synchronisation** pour ouvrir la « caisse » du commercial.
- `core/services/cash-deposit.service.ts` : lit `/api/cash-deposits` **en ligne** (pas de copie locale : contraire à la règle local-first).
- Pas de vue des écarts ni des dettes de caisse ; pas de récapitulatif signé de fin de journée (prévu par le plan Ventes, lot 8).

---

## 3. Problèmes relevés

### 3.1 Journée, agences et verrous

| # | Constat | Où | Conséquence |
|---|---|---|---|
| J1 | `accounting_day.accounting_date` est **unique** alors que la table porte `agency_id` | `AccountingDay` | Une seule journée par date pour toutes les agences : impossible de clôturer Kara sans Lomé |
| J2 | Bascule automatique sous `synchronized` Java | `AccountingDayService.ensureAccountingReadyForOperations` | Ne protège pas plusieurs instances du backend ; une journée oubliée se ferme toute seule, sans contrôle |
| J3 | La « caisse » du commercial (`DailyAccountancy`) est ouverte par le mobile et fermée en masse à l'ouverture du jour suivant | `DailyAccountancyService`, mobile `checkAndOpenCashDesk` | Ouvrir/fermer n'a aucun sens métier ; `realBalance = 0` laisse le statut « conforme » |
| J4 | Aucune journée close au sens Finance : un versement, une dépense ou une annulation peut être daté de n'importe quel jour passé | `CashDepositService`, `ExpenseService` | Les chiffres d'un jour déjà « remis » peuvent changer |

### 3.2 « À verser » et versements

| # | Constat | Conséquence |
|---|---|---|
| V1 | « À verser » = compteur incrémenté par 11 écouteurs (synchrones et après commit), sans clé d'idempotence ni lien vers la pièce source | Un écouteur en échec ou rejoué fausse le montant ; impossible de dire de quoi se compose un « à verser » ni de le recalculer |
| V2 | `cash_deposit` n'a pas d'`agency_id` ; reçu non numéroté ; espèces seulement ; billetage en JSON libre | Pas de caisse des versements par agence ; pas de preuve remise au commercial ; versement Mobile Money impossible à tracer |
| V3 | Annulation : GES / ADM **par nom de profil**, délai de 3 jours en dur, ADM sans limite | Contraire à la règle « permissions `ROLE_*` » ; pas de demande / validation séparées |
| V4 | Le contrôle terrain est imputé sur le versement en aval (`FieldControlDebtPort`) sans visibilité au guichet | Le SEC ne voit pas pourquoi le montant attendu diffère |
| V5 | Rattrapages tontine découpés en lignes filles par jour de cotisation (`CashDepositCatchupAllocator`) | Règle juste mais invisible à l'écran ; à afficher sur le reçu |

### 3.3 Trésorerie, remises et dépenses

| # | Constat | Conséquence |
|---|---|---|
| T1 | Aucun compte de trésorerie : ni caisse des versements, ni coffre, ni banque, ni Flooz / Mixx by Yas | Personne ne sait combien d'espèces il y a dans l'agence, ni où |
| T2 | « Opérations agence » et « Dépôts agence » = totaux **saisis à la main** | Double saisie, aucune réconciliation possible avec les versements et les dépenses |
| T3 | Remise de période unique par mois **pour toute l'entreprise** ; dépenses « déduites » de la remise | Pas de remise par agence ; une dépense payée en espèces le 3 n'apparaît dans la caisse que le 30 |
| T4 | Le Z de la caisse ventes (refonte Ventes) n'a pas de destination : « remise au coffre ou versement » n'est écrit nulle part | L'argent du comptoir sort du suivi à la clôture de session |
| T5 | Dépenses sans demande, sans approbation, sans justificatif, sans caisse de paiement ; suppression physique | Celui qui saisit valide ; une dépense supprimée disparaît de l'historique |
| T6 | Dépenses d'approvisionnement créées par les réceptions fournisseur dans la même liste que les charges | L'indicateur « dépenses » mélange achats de marchandises et charges de fonctionnement |

### 3.4 Écarts, surplus et dettes

| # | Constat | Conséquence |
|---|---|---|
| E1 | L'écart du jour (à verser − versé) n'est **décidé** par personne : il reste dans le rapport jusqu'à ce qu'un GES constitue (ou non) une dette | Manquants qui vieillissent sans responsable |
| E2 | Deux mécanismes pour le surplus : réallocation (`CashSurplusReallocationService`) et imputation `CASH_SURPLUS` → `CASH_SHORTAGE` (`DebtService`) | Résultats différents selon le chemin ; surplus compté deux fois possible |
| E3 | La dette de caisse ajoute une ligne **« Ventes au comptant »** au déclaré | Après la refonte Ventes, la caisse ne passe plus par un commercial : cette ligne est obsolète (le comptant terrain est déjà dans le « à verser ») |
| E4 | Réallocation protégée par `ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` | Une permission de lecture d'indicateur autorise un mouvement d'argent |

### 3.5 Articulation avec les Ventes

| # | Constat | Conséquence |
|---|---|---|
| A1 | `SaleDayClosureService` ne contrôle pas les versements (contrôles : sessions de caisse, annulations, échanges, remises magasin) | La clôture des ventes du jour passe alors que des commerciaux n'ont pas versé |
| A2 | La caisse ventes comptant est codée dans `finance` mais pilotée dans Ventes | Frontière floue ; risque de dupliquer la session de caisse côté Finance |

### 3.6 Interface et mobile

- Cinq dossiers NgModule (`cash-desk`, `accounting-day`, `deposit`, `expense`, `operation`) + `report` et `debt` ; listes non paginées côté serveur pour les opérations et dépôts d'agence.
- L'argent (saisie d'un versement, remise, surplus) vit dans le module **Pilotage**, le pilotage des dettes de caisse dans **Ventes** : le parcours « encaisser, verser, remettre » est éclaté sur trois modules.
- Mobile : ouverture de « caisse » à chaque synchronisation ; versements lus en ligne.

---

## 4. Principes de la cible

1. **Un registre « à verser » par commercial.** Chaque encaissement terrain écrit **une ligne** (`commercial_cash_entry`) dans la même transaction que la pièce source, avec catégorie, montant signé, référence source et clé d'idempotence. « À verser » = somme des lignes. Le rapport journalier devient une **projection recalculable**.
2. **Une journée par commercial, soldée chaque soir.** La journée est **ouverte** dès la première ligne, **versée** quand le versé couvre le « à verser » (à la tolérance près), sinon son **écart est décidé** (report motivé, dette, perte). Plus d'ouverture ni de fermeture manuelle de « caisse ».
3. **L'argent se déplace entre comptes, jamais ne disparaît.** Comptes de trésorerie par agence : caisse des versements, coffre, banque(s), Flooz, Mixx by Yas. Versement, remise de session de caisse, paiement de dépense, remise au gestionnaire, dépôt en banque, ajustement : chacun est **un mouvement** d'un compte vers un autre, avec pièce et auteur. Le solde d'un compte se calcule, il ne se saisit pas.
4. **Compter, c'est contrôler.** Tout comptage (billetage au guichet, coffre, arrêté du soir) produit un écart motivé ; l'écart de caisse d'agence est distinct de l'écart d'un commercial.
5. **Séparation des rôles.** Celui qui reçoit un versement ne l'annule pas ; celui qui demande une dépense ne l'approuve pas ; celui qui remet ne réceptionne pas ; celui qui arrête la caisse ne rouvre pas la journée.
6. **Une journée par agence, puis un mois par agence.** Arrêté de caisse quotidien (après la clôture des ventes), clôture mensuelle ; une date close refuse toute écriture sauf **régularisation** datée du jour, motivée et tracée (même règle que les ventes).
7. **Pas de duplication avec Ventes.** La Finance lit le Z de la caisse ventes et reçoit sa remise ; elle fournit à la clôture des ventes le contrôle « journées versées » par un port `finance.api`.
8. **Droits par permission `ROLE_*`**, jamais par nom de profil ; plus de permission d'indicateur pour autoriser une action.
9. **Paginé côté serveur** (`PageResponse`, `ely-paginator`, tri en liste blanche, état dans l'URL), avec `/summary` pour les totaux.
10. **L'ancien code est déprécié puis supprimé** (règle de transition en tête, lot 9).

---

## 5. Processus cibles

Abréviations : **COM** commercial, **CR** chef de recouvrement, **CAI** caissier (point de vente, module Ventes), **SEC** secrétaire (guichet des versements), **GES** gestionnaire, **ADM** administrateur.

### 5.1 Journée du commercial et « à verser »

- **Alimentation.** Chaque encaissement terrain écrit une ligne du registre, dans la transaction de la pièce source (plus d'écouteur après commit) :

  | Catégorie de versement | Sources (`OperationType` actuels) |
  |---|---|
  | Crédit | Recouvrements (`CREDIT_COLLECTION`, annulations en négatif), avances / acomptes de distribution, **comptant terrain** (distribution soldée, plan Ventes §5.3), recouvrements du chef de recouvrement |
  | Tontine | Collectes (`TONTINE_COLLECTION`), rattrapages (répartis par jour de cotisation) |
  | Nouveaux comptes | Soldes initiaux (`NEW_ACCOUNT`) |
  | Adhésions | `ADHESION_PERSONAL`, `ADHESION_BUSINESS`, `ADHESION_EVENT`, `ADHESION_TOP_UP` (rangées aujourd'hui avec les nouveaux comptes — §13 q. 14) |
  | Contrôle terrain | Montants retenus par un contrôle (`carnet`), affichés au guichet |

  Une vente **caisse** n'écrit jamais dans ce registre (règle Ventes).
- **États de la journée** : `OUVERTE` (au moins une ligne) → `VERSÉE` (versé ≥ à verser − tolérance) **ou** `ÉCART À DÉCIDER` (à l'arrêté du soir) → `SOLDÉE` (écart décidé : reporté, mis en dette, accordé). Une journée sans aucune ligne n'existe pas.
- **Fin de journée (mobile, lot 8 Ventes).** Le commercial signe son récapitulatif (à verser par catégorie) avant de passer au guichet ; le SEC voit la signature.
- **Indicateurs.** À verser du jour, taux de versement (versé ÷ à verser), journées non versées à 21 h, écart cumulé par commercial.

### 5.2 Versement au guichet

- **Qui.** SEC (ou toute personne avec `ROLE_FINANCE_DEPOSIT_RECEIVE`).
- **Étapes.** Choix du commercial → l'écran montre le **à verser** par catégorie (jours non soldés compris, du plus ancien au plus récent), les rattrapages tontine et le contrôle terrain → saisie du **billetage** (coupures et pièces) et, si autorisé, des paiements **Flooz / Mixx by Yas** (référence de transaction) → **ventilation automatique** sur les catégories et les jours les plus anciens (règle actuelle conservée), modifiable avant validation → le surplus éventuel est affiché comme tel → validation → **reçu numéroté** (PDF, impression, envoi au mobile) → mouvement « versement » vers la **caisse des versements** de l'agence (espèces) ou le compte Flooz / Mixx.
- **Contrôles.** Idempotence par référence ; journée d'agence ouverte ; total billetage = montant ; une seule ventilation possible par jour soldé ; contrôle terrain imputé visiblement.
- **Annulation.** **Demande** motivée par le SEC → **validation** par une autre personne (`ROLE_FINANCE_DEPOSIT_CANCEL_APPROVE`) dans un délai paramétrable (`FINANCE_DEPOSIT_CANCEL_DAYS`, 3 jours par défaut) ; impossible si le versement est déjà remis au gestionnaire ou si la journée d'agence est close (régularisation seulement). Contre-écriture, jamais de suppression.
- **Indicateurs.** Versements du jour (nombre, montant, espèces / Mobile Money), délai moyen encaissement → versement, annulations demandées.

### 5.3 Écarts et dettes de caisse

- **Écart d'une journée** = à verser − versé, calculé à l'arrêté de caisse du soir. Sous la tolérance (`FINANCE_GAP_TOLERANCE`, à fixer), l'écart est soldé automatiquement et tracé.
- **File « Écarts à décider »** (GES, `ROLE_FINANCE_GAP_DECIDE`), une ligne par commercial et par jour :

  | Décision | Effet |
  |---|---|
  | **Reporter** (versement promis) | Date limite (≤ `FINANCE_GAP_MAX_DEFER_DAYS`) ; l'écart reste ouvert ; passé la date, il revient dans la file en rouge |
  | **Imputer un surplus** | Consomme l'avoir du commercial (§5.4) |
  | **Constituer une dette de caisse** | Crée un `DebtDocument` `CASH_SHORTAGE` par le port `CashDebtPort` (implémenté par `sale.DebtService`), avec le détail du registre au lieu des lignes recalculées ; règlement en espèces au guichet, par surplus, ou passage en perte (ADM) |
  | **Accorder** (perte acceptée) | Réservé à ADM, motif obligatoire ; apparaît dans les indicateurs |

- **Clôture du mois** : aucun écart du mois ne peut rester « à décider » ; ceux qui restent sont constitués en dette (proposition automatique à valider).
- **Correction de l'existant.** La ligne « Ventes au comptant » du calcul de dette disparaît (E3) ; la dette mensuelle devient la somme des écarts décidés « dette » du mois, plus un recalcul global.

### 5.4 Surplus du commercial

- Un versement au-delà du « à verser » crée un **avoir** du commercial (`commercial_credit_balance`), visible au guichet et sur son reçu.
- **Imputation** : sur décision du GES dans la file des écarts, ou **automatique** sur les écarts les plus anciens si le paramètre `FINANCE_SURPLUS_AUTO_IMPUTE` est activé (§13 q. 5). Chaque imputation est un mouvement daté, annulable par contre-écriture.
- **Un seul mécanisme** : `CashSurplusReallocationService` et l'imputation `CASH_SURPLUS` de `DebtService` sont remplacés par l'avoir ; les deux sont dépréciés.
- Restitution au commercial (espèces) : seulement si la question 5 l'autorise, avec mouvement de sortie de la caisse des versements.

### 5.5 Trésorerie de l'agence : caisse des versements, coffre, banque, Mobile Money

- **Comptes par agence** (`treasury_account`) : `GUICHET` (caisse des versements tenue par le SEC), `COFFRE`, `BANQUE` (un ou plusieurs comptes), `FLOOZ`, `MIXX_BY_YAS`. Option `PETITE_CAISSE` pour les menues dépenses (§13 q. 18).
- **Mouvements** (`treasury_movement`, un compte source, un compte destination, montant, nature, pièce, auteur) :

  | Nature | De → vers | Déclencheur |
  |---|---|---|
  | Versement commercial | (extérieur) → GUICHET / FLOOZ / MIXX | §5.2 |
  | **Remise de session de caisse ventes** | (session du point de vente) → COFFRE (espèces), FLOOZ, MIXX | Clôture de session et Z dans Ventes ; le receveur (SEC ou GES) **recompte** et confirme ; écart motivé |
  | Paiement de dépense | GUICHET / COFFRE / BANQUE / Mobile Money → (extérieur) | §5.6 |
  | **Remise au gestionnaire** | GUICHET → COFFRE | §5.7 |
  | Dépôt en banque | COFFRE → BANQUE | Bordereau (numéro, scan) — remplace « Dépôts agence » |
  | Retrait banque, apport, virement entre agences | BANQUE → COFFRE, (extérieur) → COFFRE, COFFRE(A) → COFFRE(B) | GES, pièce obligatoire |
  | Ajustement de comptage | compte ↔ « écart de trésorerie » | Comptage avec écart, motif, validation GES |

- **Comptage** (`cash_count`, lignes par coupure) : au guichet à chaque versement, au coffre à chaque remise et à l'arrêté du soir ; écart = compté − calculé.
- **Plafond d'espèces** au guichet (`FINANCE_GUICHET_CASH_LIMIT`) : au-delà, point d'attention « faire une remise au coffre ».
- **Remplacement de l'existant.** « Opérations agence » (`AgencyDailyReport`) et « Dépôts agence » (`AgencyWeeklyDeposit`) deviennent des **vues calculées** du journal de trésorerie (plus de saisie de totaux).

### 5.6 Dépenses

- **Étapes.** Demande (SEC, GES ; type, montant, bénéficiaire, motif, **justificatif** photo ou PDF) → `DEMANDÉE` → approbation par une autre personne (`ROLE_FINANCE_EXPENSE_APPROVE`) au-delà du **seuil du type** (en dessous : approuvée d'office) → `APPROUVÉE` → **paiement** depuis un compte (GUICHET, COFFRE, BANQUE, Flooz, Mixx) → `PAYÉE` (mouvement de trésorerie) ; `REFUSÉE`, `ANNULÉE` (contre-mouvement si payée ; jamais de suppression).
- **Types** : libellé, catégorie (`FONCTIONNEMENT`, `PERSONNEL`, `TRANSPORT`, `ACHAT_MARCHANDISES`…), seuil d'approbation, **budget mensuel** facultatif par agence, justificatif obligatoire au-delà d'un montant.
- **Achats de marchandises.** Les dépenses créées par une réception fournisseur (`SupplyExpensePort`) passent dans la catégorie `ACHAT_MARCHANDISES`, **hors indicateur des charges** (§13 q. 8).
- **Indicateurs.** Dépenses du mois par type et vs budget, en attente d'approbation (âge), payées sans justificatif.

### 5.7 Remise au gestionnaire

- Remplace la remise de période mensuelle. **Qui** : SEC remet, GES (ou ADM) réceptionne ; **fréquence** paramétrable (`FINANCE_REMITTANCE_FREQUENCY` : quotidienne par défaut proposée, §13 q. 6).
- **Étapes.** Le SEC compte le GUICHET (billetage) → crée la remise (montant compté, versements et dépenses de la période **en information**, plus en déduction) → `EN ATTENTE` → le GES recompte et **accuse réception** → `REÇUE` (mouvement GUICHET → COFFRE) ; écart de recomptage motivé.
- **Par agence.** Une remise en attente au plus par agence.
- **Versements remis** : un versement inclus dans une remise reçue ne peut plus être annulé (règle actuelle conservée).

### 5.8 Arrêté de caisse du jour (Finance) et articulation avec la clôture des ventes

Ordre du soir dans une agence :

1. Les commerciaux versent (avant 21 h par défaut).
2. Les caissiers clôturent leur session (Z, Ventes) et **remettent** au coffre ; la Finance confirme la réception (§5.5).
3. La **clôture des ventes du jour** (`/sales/day-close`, 21 h, SEC / GES / ADM) appelle le nouveau port `finance.api.CommercialCashDayPort` : contrôle **bloquant** « journées des commerciaux versées ou écart décidé ». Ce contrôle manque aujourd'hui (A1) ; il est ajouté par le lot 1.
4. L'**arrêté de caisse Finance** (`ROLE_FINANCE_DAY_CLOSE` : SEC avec permission, GES, ADM), après la clôture des ventes, avant l'heure limite `FINANCE_DAY_CLOSE_TIME` (à fixer, §13 q. 10). Liste de contrôle :
   - clôture des ventes du jour faite ;
   - toutes les journées des commerciaux versées ou leur écart décidé ;
   - remises de sessions de caisse ventes reçues et recomptées ;
   - dépenses du jour approuvées et payées (ou reportées) ;
   - demandes d'annulation de versement décidées ;
   - comptage du GUICHET et du COFFRE saisi, écarts motivés ;
   - remise au gestionnaire du jour faite (si fréquence quotidienne).
   Un point bloquant peut être levé avec un motif (comme pour les ventes).
- **Effet.** Journée Finance de l'agence `CLOSE` : versements, dépenses et mouvements de la date figés ; saisie tardive = **régularisation** du jour avec référence (`ROLE_FINANCE_DAY_REGULARIZE`). Réouverture : ADM (`ROLE_FINANCE_DAY_REOPEN`), motif.
- **Rapport.** PDF « Arrêté de caisse du jour » : à verser / versé / écarts par commercial, mouvements par compte, soldes comptés, dépenses.
- **Remplace** la journée comptable globale (`AccountingDay`, `DailyAccounting`) et sa bascule automatique.

### 5.9 Clôture du mois

- **Par agence**, à partir du 1er du mois suivant (délai `FINANCE_MONTH_CLOSE_DAYS`), par GES (`ROLE_FINANCE_MONTH_CLOSE`).
- **Liste de contrôle** : tous les arrêtés du mois faits ; aucun écart « à décider » (sinon constitution en dette proposée) ; avoirs (surplus) imputés ou reportés explicitement ; remises au gestionnaire reçues ; dépôts en banque rapprochés du relevé (saisie du solde de relevé, écart motivé) ; dépenses du mois payées ou annulées ; rapport mensuel des commerciaux généré (`CommercialReportMonthly`) et figé.
- **Effet.** Mois `CLOS` : plus aucune écriture du mois, même en régularisation journalière ; réouverture ADM motivée.
- **Rapport.** PDF et Excel « Clôture du mois » : trésorerie (soldes d'ouverture, mouvements, soldes de clôture par compte), versements, dépenses par type vs budget, écarts et dettes, surplus.

### 5.10 Rapport journalier

- Le **cockpit** de pilotage (`/report/daily` : performance, fiche commercial, synthèse annuelle) reste dans **Pilotage & Rapports** et lit la projection du registre.
- La **partie argent** (saisie d'un versement, liste des versements, journal des opérations, remise, réallocation de surplus) passe dans **Finance** : écrans « Journées des commerciaux », « Versements », « Journal de trésorerie », « Remises ». Les pages `report/daily/deposits`, `daily/journal`, `daily/remittance` et `daily/classic` sont remplacées et redirigées.

---

## 6. Rôles et droits

| Action | COM | CR | CAI | SEC | GES | ADM |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Consulter sa journée, son à verser, ses versements, son avoir | ✓ (mobile) | ✓ | | | | |
| Recevoir un versement (guichet) | | | | ✓ | ✓ (perm.) | |
| Demander l'annulation d'un versement | | | | ✓ | ✓ | |
| Valider l'annulation d'un versement | | | | | ✓ | ✓ |
| Remettre sa session de caisse ventes au coffre (Ventes) | | | ✓ | ✓ (perm.) | | |
| Réceptionner une remise de session de caisse | | | | ✓ (perm.) | ✓ | |
| Demander une dépense | | | | ✓ | ✓ | |
| Approuver une dépense (au-delà du seuil) | | | | | ✓ | ✓ |
| Payer une dépense | | | | ✓ (perm.) | ✓ | |
| Créer une remise au gestionnaire | | | | ✓ | | |
| Réceptionner une remise | | | | | ✓ | ✓ |
| Dépôt / retrait en banque, apport, virement entre agences | | | | | ✓ | ✓ |
| Saisir un comptage (guichet, coffre) | | | | ✓ | ✓ | |
| Décider un écart (reporter, imputer, dette) | | | | | ✓ | ✓ |
| Accorder un écart (perte) | | | | | | ✓ |
| Arrêter la caisse du jour | | | | ✓ (perm.) | ✓ | ✓ |
| Régulariser sur une journée close | | | | | ✓ (perm.) | ✓ |
| Rouvrir une journée, un mois | | | | | | ✓ |
| Clôturer le mois | | | | | ✓ | ✓ |
| Paramètres Finance, types de dépense | | | | | ✓ (types) | ✓ |

« perm. » : seulement si la permission est accordée à l'utilisateur ; le droit suit toujours la permission, jamais le nom du profil.

**Permissions proposées** (`@PreAuthorize`) : `ROLE_FINANCE_DEPOSIT_RECEIVE`, `ROLE_FINANCE_DEPOSIT_CANCEL_REQUEST`, `ROLE_FINANCE_DEPOSIT_CANCEL_APPROVE`, `ROLE_FINANCE_SESSION_REMITTANCE_RECEIVE`, `ROLE_FINANCE_EXPENSE_REQUEST`, `ROLE_FINANCE_EXPENSE_APPROVE`, `ROLE_FINANCE_EXPENSE_PAY`, `ROLE_FINANCE_REMITTANCE_SUBMIT`, `ROLE_FINANCE_REMITTANCE_RECEIVE`, `ROLE_FINANCE_TREASURY_MOVE`, `ROLE_FINANCE_CASH_COUNT`, `ROLE_FINANCE_GAP_DECIDE`, `ROLE_FINANCE_GAP_WRITE_OFF`, `ROLE_FINANCE_DAY_CLOSE`, `ROLE_FINANCE_DAY_REGULARIZE`, `ROLE_FINANCE_DAY_REOPEN`, `ROLE_FINANCE_MONTH_CLOSE`, `ROLE_FINANCE_SETTINGS`, `ROLE_FINANCE_VIEW` (lecture du module).

**Dépréciées puis supprimées (lot 9)** : `ROLE_OPEN_CASH_DESK`, `ROLE_CLOSE_CASH_DESK`, `ROLE_OPEN_ACCOUNTING_DAY`, `ROLE_CLOSE_ACCOUNTING_DAY`, `ROLE_CONSULT_OPEN_ACCOUNTING_DAY`, `ROLE_CONSULT_AGENCY_REPORT`, `ROLE_EDIT_AGENCY_REPORT`, `ROLE_DEL_AGENCY_REPORT`, `ROLE_CONSULT_AGENCY_DEPOSIT`, `ROLE_EDIT_AGENCY_DEPOSIT`, `ROLE_DEL_AGENCY_DEPOSIT`, `ROLE_CANCEL_EXPENSE` (remplacée par l'annulation tracée). Les contrôles `user.is(SECRETARY / GESTIONNAIRE / ADMIN / SU)` de `CashDepositService` et `CashPeriodRemittanceService` sont remplacés par des `@PreAuthorize`. `ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` reste une permission **de lecture** seulement. Conservées : `ROLE_KPI_FINANCIER_DEPENSE`, `ROLE_DEBT_MANAGEMENT`, `ROLE_CASH_REGISTER_*` (Ventes).

---

## 7. Pilotage : tableau de bord et indicateurs

Tableau de bord du module (maquette `01`), adapté au profil (GES, SEC, CAI, ADM) et à l'agence.

| Indicateur | Définition | Cible / alerte (à confirmer) |
|---|---|---|
| À verser du jour | Σ registre du jour, par catégorie (crédit, tontine, nouveaux comptes, adhésions) | — |
| Taux de versement | Versé ÷ à verser (jour, mois) | < 100 % à 21 h en orange |
| Journées non versées | Commerciaux dont la journée n'est ni versée ni décidée | > 0 à 21 h en orange, veille en rouge |
| Écarts à décider | Nombre, montant, âge | Âge > 2 j en rouge |
| Manquants / surplus du mois | Σ écarts négatifs / avoirs créés | — |
| Dettes de caisse en cours | Montant restant, nombre de commerciaux | Tendance |
| Trésorerie | Solde calculé par compte (guichet, coffre, banque, Flooz, Mixx) et dernier comptage | Écart de comptage ≠ 0 en orange ; guichet > plafond en orange |
| Remises | Remises de sessions de caisse non reçues ; remise au gestionnaire en attente | Âge > 24 h en orange |
| Dépenses | Payées du mois vs budget, par type ; en attente d'approbation | Budget dépassé en orange |
| Clôtures | Arrêté du jour fait ? veille ? mois précédent clos ? | Veille non arrêtée en rouge |

Points d'attention (`ely-attention-list`) du plus urgent au moins urgent, chacun avec un lien vers l'écran d'action.

---

## 8. Écrans et maquettes

Maquettes dans `docs/maquettes/finance/`, sur le modèle de `docs/maquettes/vente/` : pages HTML autonomes, navigation 3 colonnes construite par `assets/shell.js`, feuille `assets/finance.css` aux noms des tokens `--ely-*`, charte marine `#0a2472`, langage « rapport v2 » (Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle), composants `shared/ui` (`ely-page-header`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel`, `ely-pill`, `ely-segmented`, `ely-empty-state`, `ely-paginator`), bandeau « Maquette — simuler le profil » (`?profil=GES|SEC|CAI|ADM`). Toujours « module » et « fonctionnalités », jamais « domaine ». Chiffres fictifs.

### 8.1 Menu du module Finance & Caisse (colonne de droite)

Code dans `features/finance` (standalone, chargé à la demande), routes en anglais comme `/sales`.

| Section | Fonctionnalité | Route proposée | Remplace | Profils |
|---|---|---|---|---|
| — | Vue d'ensemble | `/finance` | `/modules/finance` | tous |
| Versements | Journées des commerciaux | `/finance/days` | `/report/daily/classic` (onglet caisse), `/cash-desk/open` | SEC, GES |
| | Fiche d'une journée | `/finance/days/:username/:date` | fiche commercial (partie argent) | SEC, GES |
| | Guichet : nouveau versement | `/finance/deposits/new` | `cash-deposit-modal`, `/cash-desk/daily-operation`, TFJ (billetage) | SEC |
| | Versements | `/finance/deposits` | `/report/daily/deposits` | SEC, GES |
| Trésorerie | Caisse, coffre et banque | `/finance/treasury` | `/operation/list`, `/deposit/list` | SEC, GES, ADM |
| | Journal de trésorerie | `/finance/treasury/journal` | `/report/daily/journal` | SEC, GES, ADM |
| | Remises | `/finance/remittances` | `/report/daily/remittance` | SEC, GES, CAI (ses remises) |
| Dépenses | Dépenses | `/finance/expenses` | `/expense`, `/expense/list` | SEC, GES |
| Contrôle | Écarts et dettes de caisse | `/finance/gaps` | dettes de caisse de `/debts`, `surplus-reallocation-dialog` | GES, ADM |
| | Arrêté de caisse du jour | `/finance/day-close` | `/accounting-day`, `/cash-desk/open` (fermeture) | SEC (perm.), GES, ADM |
| | Clôture du mois | `/finance/month-close` | remise de période mensuelle | GES, ADM |
| Réglages | Paramètres Finance | `/finance/settings` | `/expense/types`, `/configuration/mobile-money/frais-retrait` (lien) | GES, ADM |

Les écrans hérités sont **remplacés**, pas migrés : `features/cash-desk`, `accounting-day`, `deposit`, `expense`, `operation` et les pages argent de `features/report` sont marqués `@deprecated`, leurs routes redirigent vers `/finance/*` (`features/finance/legacy-redirects.routes.ts`), et ils sont supprimés au lot 9. Le cockpit `/report/daily` reste dans Pilotage.

### 8.2 Maquettes web

| Fichier | Écran | Objectif et contenu |
|---|---|---|
| `index.html` | Sommaire | Liens, légende des profils, principes |
| `01-tableau-de-bord.html` | Vue d'ensemble | Indicateurs §7 par profil (GES / SEC / CAI / ADM), points d'attention, trésorerie par compte, versements de la semaine |
| `02-journees.html` | Journées des commerciaux | Date et agence en URL, `ely-segmented` par état (toutes, non versées, écart, versées), à verser / versé / écart par commercial, signature mobile, action « Recevoir le versement », totaux `/summary`, paginée |
| `03-fiche-journee.html` | Fiche d'une journée | À verser par catégorie et ligne du registre (pièce source), versements et ventilation, contrôle terrain, avoir, jours non soldés, historique 7 jours |
| `04-guichet.html` | Nouveau versement | Commercial, à verser par jour et catégorie, billetage, Flooz / Mixx by Yas, ventilation proposée, surplus, reçu |
| `05-versements.html` | Versements | Liste paginée (période, commercial, mode, état), reçu, demande d'annulation, file des annulations à valider |
| `06-tresorerie.html` | Caisse, coffre et banque | Comptes de l'agence (solde calculé, dernier comptage), mouvements du jour, actions : comptage, dépôt en banque, apport, virement ; remises de sessions de caisse à recevoir |
| `07-journal.html` | Journal de trésorerie | Tous les mouvements, filtres (compte, nature, période), paginé, export |
| `08-remises.html` | Remises | Remise au gestionnaire (création, accusé, recomptage) et remises des sessions de caisse ventes (Z, recomptage) |
| `09-depenses.html` | Dépenses | Liste paginée par état (demandées, approuvées, payées), formulaire de demande avec justificatif, panneau d'approbation et de paiement, budget par type |
| `10-ecarts.html` | Écarts et dettes de caisse | File des écarts à décider (reporter, imputer avoir, dette, accorder), dettes de caisse en cours, avoirs des commerciaux |
| `11-arrete-jour.html` | Arrêté de caisse du jour | Liste de contrôle (§5.8) avec lien vers la clôture des ventes, comptages, bilan, historique des arrêtés |
| `12-cloture-mois.html` | Clôture du mois | Liste de contrôle (§5.9), trésorerie d'ouverture / clôture, rapprochement bancaire, rapport |
| `13-parametres.html` | Paramètres Finance | Tolérance d'écart, report maximal, imputation automatique des surplus, plafond du guichet, fréquence des remises, délai d'annulation, heure de l'arrêté, modes de versement, coupures du billetage, comptes de trésorerie, types de dépense (seuil, budget, catégorie, justificatif) |

### 8.3 Mobile : pas de maquette dans ce livrable

Les maquettes sont web. Le mobile (journée du commercial, reçus de versement, écarts) est traité au §10 et au lot 8, après validation des écrans web, en même temps que la fin de journée prévue par la refonte Ventes.

---

## 9. Écarts avec le backend

### 9.1 API (nouveau préfixe `/api/v2/finance`)

| Besoin | Existant | Écart |
|---|---|---|
| Journées des commerciaux | `/api/daily-commercial-reports` (compteurs) | `GET /api/v2/finance/commercial-days?date=&agencyId=&state=` (`PageResponse`) + `/summary` ; `GET …/commercial-days/{username}/{date}` (registre, versements, avoir) |
| Contrôle pour la clôture des ventes | — | Port `finance.api.CommercialCashDayPort.unsettled(agencyId, date)` consommé par `SaleDayClosureService` (contrôle bloquant `COMMERCIAL_DEPOSITS`) |
| Registre « à verser » | Écouteurs `reporting.DailyReportEventListener` | Port `finance.api.CommercialCashLedgerPort.record(...)` appelé dans la transaction de la pièce source (sale, tontine, client, carnet) ; idempotent |
| Versements | `POST /api/cash-deposits`, `/{id}/cancel`, `/catchup-allocation` | `POST /api/v2/finance/deposits` (billetage structuré, paiements Mobile Money, ventilation, reçu), `GET …/deposits` paginé, `POST …/deposits/{id}/cancel-requests` + décision, `GET …/deposits/{id}/receipt.pdf` |
| Trésorerie | `/api/v1/agency-daily-reports`, `/api/v1/agency-weekly-*` | `GET /api/v2/finance/treasury/accounts`, `GET …/treasury/movements` (paginé, `/summary`), `POST …/treasury/transfers`, `POST …/treasury/counts` |
| Remises de sessions de caisse | `CashSalesRegisterService.close` (Z) | Événement `CashSessionClosedEvent` (Ventes) → remise `EN ATTENTE` ; `POST /api/v2/finance/session-remittances/{id}/receive` (recomptage) |
| Remise au gestionnaire | `/api/cash-period-remittances/{summary,submit,acknowledge,initiate}` | `POST /api/v2/finance/remittances`, `POST …/{id}/receive` ; par agence |
| Dépenses | `/api/v1/expenses` (CRUD), `/api/v1/expense-types` | `/api/v2/finance/expenses` : demande, `approve`, `reject`, `pay`, `cancel`, justificatif ; types enrichis |
| Écarts, avoirs, dettes | `/api/cash-deposits/reallocate-surplus`, `DebtService` (constitution manuelle) | `GET /api/v2/finance/gaps` (paginé), `POST …/gaps/{id}/decisions` ; `GET …/credit-balances` ; SPI `finance.api.CashDebtPort` implémenté par `sale` |
| Arrêté du jour | `/api/v1/accounting-days/{open,close,current}`, `/api/v1/cash-desks/{open,close}` | `GET /api/v2/finance/day-closures/{date}` (contrôles) + `POST …/close`, `POST …/reopen` ; `GET …/day-closures` (historique) ; PDF |
| Clôture du mois | — | `GET /api/v2/finance/month-closures/{yyyy-MM}` + `POST …/close`, `POST …/reopen` ; PDF + Excel |
| Paramètres | propriétés applicatives | `GET/PUT /api/v2/finance/settings` |
| Tableau de bord | `/api/v1/finance/dashboard` | Indicateurs §7, filtrés par agence et par permission |

### 9.2 Services

- **Dépréciation systématique** dans la PR qui livre chaque remplaçant, liste suivie dans le changelog de chaque lot.
- `AccountingDay`, `AccountingDayService`, `AccountingDayStepExecutor`, `DailyAccounting`, `DailyAccountingService` → remplacés par `FinanceDay` (agence, date) et sa garde `ensureWritable(agencyId, date)` ; plus de bascule automatique ni de `synchronized`. Les appelants de `getOpenAccountingDate()` (recouvrement, synchronisation) utilisent la date métier du jour.
- `DailyAccountancy`, `DailyAccountancyService`, `/api/v1/cash-desks/*` → remplacés par la journée du commercial (calculée) ; TFJ → saisie des recouvrements de Ventes.
- `reporting.DailyReportEventListener` : n'écrit plus le « à verser » ; `DailyCommercialReport` devient une projection recalculée depuis le registre et les versements (commande de recalcul par commercial et période).
- `CashDepositService` : agence, reçu, Mobile Money, annulation demandée / validée, `@PreAuthorize` ; la ventilation et les rattrapages tontine sont conservés.
- `CashSurplusReallocationService` et l'imputation `CASH_SURPLUS` de `DebtService` → avoir du commercial.
- `CashPeriodRemittanceService` → remise au gestionnaire par agence.
- `ExpenseService` : circuit demande / approbation / paiement, annulation tracée ; `SupplyExpensePortAdapter` → catégorie `ACHAT_MARCHANDISES`.
- `AgencyDailyReportService`, `AgencyWeeklyReportService`, `AgencyWeeklyDepositService` → vues du journal de trésorerie.
- `DebtService.computeCashGapForDay/Month` : retrait de la ligne « Ventes au comptant » ; dette constituée depuis les écarts décidés.
- `SaleDayClosureService` : ajout du contrôle bloquant « journées des commerciaux versées » (par le port Finance).
- `CashSalesRegisterService` (Ventes) : à la clôture de session, publie `CashSessionClosedEvent` (montants par mode) consommé par la Finance.

### 9.3 Migrations Flyway proposées

Dernière migration sur la branche : `V089` ; `V052`–`V061` restent réservés à `main`. La refonte Finance commence à **`V090`** :

| Migration | Contenu |
|---|---|
| `V090__finance_day_per_agency.sql` | `finance_day` (agence, date, statut, contrôles, auteur, motif ; unique `(agency_id, business_date)`), `finance_day_regularization` ; abandon de l'unicité `accounting_day.accounting_date` (table conservée en lecture jusqu'au lot 9) ; paramètres `FINANCE_*` |
| `V091__commercial_cash_ledger.sql` | `commercial_cash_entry` (agence, commercial, date métier, catégorie, montant signé, `source_type`, `source_id`, clé unique d'idempotence, auteur) ; index par commercial et date ; `daily_commercial_report.state` (journée `OPEN`, `DEPOSITED`, `GAP_PENDING`, `SETTLED`) |
| `V092__treasury_accounts_and_movements.sql` | `treasury_account` (agence, nature, libellé, IBAN / numéro marchand, actif), `treasury_movement` (compte source, compte destination, montant, nature, pièce, auteur, régularisation), `cash_count` + `cash_count_line` (coupure, quantité) |
| `V093__deposits_v2.sql` | `cash_deposit` : `agency_id`, `receipt_number`, `status`, lien `treasury_movement`, `cash_count_id` ; `cash_deposit_payment` (mode `CASH` / `FLOOZ` / `MIXX_BY_YAS`, référence) ; `cash_deposit_cancel_request` |
| `V094__session_and_manager_remittances.sql` | `cash_session_remittance` (session de caisse ventes, montants attendus par mode, recompté, écart, reçu par) ; `cash_period_remittance` : `agency_id`, montant compté, recompté, lien mouvement |
| `V095__expense_workflow.sql` | `expense` : `status`, `requested_by`, `approved_by`, `paid_by`, `paid_from_account_id`, `attachment_id`, `cancel_reason` ; `expense_type` : `category`, `approval_threshold`, `monthly_budget`, `attachment_required_above` |
| `V096__cash_gaps_and_credit_balances.sql` | `cash_gap` (commercial, date, montant, statut, décision, date limite de report, dette liée, auteur), `commercial_credit_balance` + mouvements d'avoir |
| `V097__finance_month_closure_and_permissions.sql` | `finance_month_closure` (agence, mois, contrôles, solde de relevé bancaire, auteur), permissions `ROLE_FINANCE_*` et rattachement aux profils par défaut |

Chaque DDL met à jour `backend/src/main/resources/ai/schema-catalog.json`.

---

## 10. Mobile

Étape ultérieure (lot 8), après validation des écrans web, avec la fin de journée du plan Ventes.

- **Local-first conservé** : la journée, le « à verser » par catégorie et l'avoir sont calculés en SQLite depuis les opérations locales ; les **versements reçus** et les **écarts** sont copiés localement à la synchronisation (aujourd'hui lus en ligne, contraire à la règle) et filtrés par `commercialUsername`.
- **Plus d'ouverture de « caisse »** à la synchronisation (`checkAndOpenCashDesk` déprécié puis supprimé).
- **Fin de journée** : récapitulatif signé (à verser par catégorie, rattrapages, contrôle terrain) envoyé au serveur ; le guichet l'affiche.
- **Reçu de versement** reçu au téléphone (PDF ou écran), écart du jour et date limite de report visibles.
- Montée de schéma SQLite et de version (`package.json`, `environment.ts`, `environment.prod.ts`, règle `mobile-version-bump`). Pas de compatibilité avec l'ancienne application (nouvelle version imposée au login, comme pour Ventes).

---

## 11. Mise en œuvre par lots

| Lot | Contenu | Dépend de | Priorité |
|---|---|---|---|
| **1. Journée par agence et registre** | `finance_day` + garde de date close, registre « à verser » dans la transaction source, projection du rapport journalier, port `CommercialCashDayPort` et **contrôle bloquant ajouté à la clôture des ventes**, `@PreAuthorize` à la place des noms de profil, dépréciation de `AccountingDay`, `DailyAccountancy`, `/cash-desks`, script de contrôle compteurs ↔ registre (`V090`, `V091`) | Ventes (fait) | **Avant janvier 2027** |
| **2. Guichet et versements** | Versement v2 (agence, billetage structuré, Mobile Money, reçu numéroté), annulation demandée / validée, écrans Journées, Fiche journée, Guichet, Versements (`V093`) | 1 | **Avant janvier 2027** |
| **3. Trésorerie et remises** | Comptes, mouvements, comptages ; remise des sessions de caisse ventes (événement Z) ; remise au gestionnaire par agence ; dépôts en banque ; opérations et dépôts d'agence dépréciés (`V092`, `V094`) | 2 | **Avant janvier 2027** (comptes, remises) ; banque : haute |
| **4. Arrêté de caisse du jour** | Liste de contrôle, comptages du soir, régularisation, PDF | 1, 2, 3 | **Avant janvier 2027** |
| **5. Écarts, avoirs et dettes de caisse** | File des écarts, décisions, avoir unique, port `CashDebtPort`, retrait de « Ventes au comptant » du calcul de dette (`V096`) | 2, 4 | Haute |
| **6. Dépenses** | Circuit demande / approbation / paiement, justificatif, budgets, catégorie achats (`V095`) | 3 | Haute |
| **7. Clôture du mois, tableau de bord, navigation** | Clôture mensuelle, rapprochement bancaire, rapport ; tableau de bord §7 ; menu §8.1 ; anciennes routes redirigées (`V097`) | 4, 5, 6 | Moyenne |
| **8. Mobile** | Journée locale, versements et écarts copiés, fin de journée signée, plus d'ouverture de caisse | 2, 5 | Après les écrans web |
| **9. Nettoyage** | Suppression en bloc de tout ce qui porte `@Deprecated(forRemoval = true)` : `AccountingDay`, `DailyAccounting`, `DailyAccountancy`, `/cash-desks`, TFJ, opérations et dépôts d'agence, remise de période mensuelle, réallocation de surplus, écritures « à verser » des écouteurs, permissions remplacées, écrans hérités | Production stable | Après production |

Chaque lot : changelog par composant, guide utilisateur + index RAG, `schema-catalog.json`, memory-bank, tests (unitaires + intégration Testcontainers sur versement, annulation, arrêté, écarts).

---

## 12. Reprise des données et risques

| Risque | Parade |
|---|---|
| Compteurs « à verser » historiques faux (V1) | Le registre démarre au **1er janvier 2027** (nouvelle année, nouvelle version) ; l'historique reste lisible dans `daily_commercial_report` ; script de contrôle (lecture seule) compteurs ↔ `daily_operation_log` avant la bascule |
| Soldes de trésorerie inconnus au démarrage | **Comptage d'ouverture** par agence (guichet, coffre) et saisie du solde bancaire au 1er janvier, validés par le GES : ils deviennent les mouvements d'ouverture |
| Manquants anciens non décidés | Reprise en écarts « à décider » datés d'origine, ou en dettes de caisse déjà constituées (pas de doublon : contrôle par commercial et jour) |
| Remise de période en attente au moment de la bascule | Obligation de réceptionner (ou d'annuler) toutes les remises `PENDING` avant le 31 décembre |
| Double imputation des surplus pendant la transition | Désactivation de la réallocation dès que l'avoir est livré ; surplus non imputés repris en avoir d'ouverture |
| Clôture des ventes bloquée par le nouveau contrôle | Motif de levée (comme les autres contrôles) et tolérance paramétrable ; lancement en mode « avertissement » la première semaine |
| Plusieurs instances du backend | Plus de verrou Java : unicité en base (`finance_day`, idempotence du registre et des versements) |
| Ancien code laissé trop longtemps | `@Deprecated(forRemoval = true)` dès le remplacement ; lot 9 planifié dès la mise en production |

---

## 13. Questions métier ouvertes

| # | Question | Proposition par défaut | Où dans le plan |
|---|---|---|---|
| 1 | Qui reçoit les versements des commerciaux : seulement le SEC, ou aussi le GES ou un caissier Finance ? | Toute personne avec `ROLE_FINANCE_DEPOSIT_RECEIVE` ; SEC par défaut | §5.2, §6 |
| 2 | Un commercial peut-il verser par **Flooz / Mixx by Yas** ? Quelle preuve ? | Oui, référence de transaction obligatoire, compte Mobile Money de l'agence | §5.2, §5.5 |
| 3 | Quelle **tolérance d'écart** (en francs) solde automatiquement une journée ? | 100 F | §5.3 |
| 4 | Un manquant du soir peut-il être **reporté** ? Combien de jours avant de devenir une dette ? | Oui, 2 jours maximum, décision du GES | §5.3 |
| 5 | Surplus : **imputation automatique** sur les manquants les plus anciens, ou décision du GES à chaque fois ? Peut-on **rendre** un surplus au commercial ? | Automatique (paramètre) ; restitution interdite, l'avoir reste jusqu'à la clôture du mois | §5.4 |
| 6 | **Remise au gestionnaire** : quelle fréquence (quotidienne, hebdomadaire, mensuelle comme aujourd'hui) ? Vers le coffre ou en main propre ? | Quotidienne, vers le coffre, à l'arrêté du soir | §5.7 |
| 7 | **Dépenses** : seuil d'approbation par type ? Qui paie ? Justificatif obligatoire au-delà de quel montant ? Budget mensuel par type ? | Seuil par type (5 000 F par défaut) ; SEC paie depuis le guichet ; justificatif au-delà de 2 000 F ; budget facultatif | §5.6 |
| 8 | Les **achats fournisseur** créés par les réceptions restent-ils des dépenses, hors indicateur des charges ? | Oui, catégorie `ACHAT_MARCHANDISES` | §5.6 |
| 9 | **Banque** : combien de comptes par agence ? Fréquence des dépôts ? Bordereau scanné obligatoire ? Rapprochement mensuel avec le relevé ? | Un compte au moins ; dépôt hebdomadaire ; bordereau obligatoire ; rapprochement à la clôture du mois | §5.5, §5.9 |
| 10 | **Ordre des clôtures** : arrêté de caisse Finance après la clôture des ventes (21 h) ? Heure limite ? Ou une seule « clôture d'agence » qui regroupe les deux ? | Deux clôtures, Finance après Ventes, limite 22 h | §5.8 |
| 11 | **Clôture du mois** : qui, quand, et quel effet (plus aucune écriture du mois) ? | GES, avant le 3 du mois suivant ; plus aucune écriture, réouverture ADM | §5.9 |
| 12 | Les **dettes de caisse** restent-elles dans le menu Ventes (« Dettes ») avec les dettes de marchandise, ou passent-elles dans Finance ? Comment se règlent-elles (espèces, retenue sur commission ou salaire) ? | Écarts et dettes de caisse dans Finance, dettes de marchandise dans Ventes ; règlement en espèces ou par avoir | §5.3, §8.1 |
| 13 | **Rapport journalier** : le cockpit reste dans Pilotage et la partie argent (versements, journal, remise, surplus) passe dans Finance ? | Oui | §5.10 |
| 14 | Catégories du « à verser » : faut-il séparer **adhésions** et **soldes des nouveaux comptes** dans la ventilation du versement ? | Oui, quatre catégories : crédit, tontine, nouveaux comptes, adhésions | §5.1 |
| 15 | Le **chef de recouvrement** a-t-il sa propre journée et verse-t-il au même guichet ? | Oui, même circuit que le commercial | §5.1 |
| 16 | **Annulation d'un versement** : délai (3 jours aujourd'hui, ADM sans limite) ? Demande par le SEC, validation par le GES ? | 3 jours, demande SEC, validation GES ; au-delà, régularisation ADM | §5.2 |
| 17 | **Plafond d'espèces** au guichet au-delà duquel une remise au coffre est exigée ? | 1 000 000 F par agence | §5.5 |
| 18 | Faut-il une **petite caisse** distincte du guichet pour les menues dépenses ? | Non au départ ; dépenses payées depuis le guichet | §5.5, §5.6 |
| 19 | Le commercial doit-il voir ses **versements, écarts et dettes hors ligne** sur le mobile ? | Oui (copie locale à la synchronisation) | §10 |
