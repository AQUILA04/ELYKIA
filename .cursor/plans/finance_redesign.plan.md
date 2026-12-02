---
name: Refonte du module Finance & Caisse
overview: Refonte métier du module Finance & Caisse d'ELYKIA (journée de chaque commercial et « à verser », versements, caisse des versements, coffre, banque et Mobile Money, dépenses, mouvements de trésorerie, écarts et dettes de caisse, surplus, remises au gestionnaire, arrêté de caisse du jour et clôture du mois, rapport journalier), dans la continuité des refontes Stock (PR 310) et Ventes (PR 312). Livrable 1 = ce plan et les maquettes web de docs/maquettes/finance/, à valider avant toute implémentation.
status: Lots 1 à 8 livrés (registre V090–V092, guichet V093, trésorerie V094, remises V095, origine d'arrêté V096, écarts et avoirs V097, dépenses V098, clôture du mois V099, journée mobile V100). Le lot 9 reste à faire. Le rapport mensuel des commerciaux n'est pas figé par la clôture. Réponses métier du 2026-12-01 intégrées (§13).
branch: migration/finance-redesign-maquettes
maquettes: docs/maquettes/finance/
---

# Refonte du module Finance & Caisse

> **Statut : réponses métier du 2026-12-01 intégrées.** Plan et maquettes seulement, aucun code applicatif. Les décisions sont au §13.1 (questions 1 à 19 et points A à E) ; plus aucun point ouvert, la validation du lot 1 peut se faire sur cette base. Retours du propriétaire pris en compte : billetage avec les images des billets et des pièces, remise déclarée et reçue directement par le gestionnaire, écrans limités à l'agence et à l'utilisateur selon le profil TERRAIN ou GLOBAL (§6.1).
>
> **Règle de transition (s'applique à tout le chantier).** Tout ancien mécanisme remplacé (journée comptable globale, « caisse » ouverte par commercial, TFJ, opérations et dépôts d'agence saisis à la main, remise de période mensuelle, contrôles par nom de profil…) est marqué **`@Deprecated(forRemoval = true)`** côté Java (et `/** @deprecated */` côté TypeScript) **dès que son remplaçant existe**, avec un renvoi vers le remplaçant. Il ne reçoit plus de nouvelle fonctionnalité. Il est conservé le temps de la mise en production et de la vérification sur le nouveau code, puis supprimé en bloc dans une **itération de nettoyage** (lot 9).
>
> **Bases neuves pour les journées et les caisses.** L'existant (`AccountingDay`, `DailyAccounting`, `DailyAccountancy`, `CashDeposit`, `CashPeriodRemittance`, `CashSurplusReallocation`, `DailyOperationLog`, compteurs « à verser » de `DailyCommercialReport`, `AgencyDailyReport`, `AgencyWeeklyDeposit`) a été construit par ajouts successifs. **La refonte ne l'étend pas et n'en hérite pas** : elle pose un modèle neuf, dans de nouvelles tables et de nouvelles classes, conçu d'emblée pour le multi-agence, le `BigDecimal`, les permissions et la pagination. L'ancien modèle est **gelé** (lecture seule) à la bascule du 1er janvier 2027, déprécié, puis supprimé au lot 9. Seules les **règles métier** utiles sont reprises et réécrites (ventilation du jour le plus ancien, rattrapages tontine, versement remis non annulable), pas le code (§9.2).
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
13. [Réponses métier et évolutions](#13-réponses-métier-et-évolutions)

---

## 1. Résumé

La refonte des ventes a fixé une règle : **un encaissement appartient à une seule caisse** (journée du commercial pour le terrain, session de caisse pour le comptoir). La Finance est l'aval de cette règle : elle reçoit l'argent du terrain (versements), l'argent du comptoir (remise après le Z), paie les dépenses et suit l'argent jusqu'au coffre et à la banque. Aujourd'hui, elle le fait mal sur quatre points :

1. **Pas de multi-agence réel.** La journée comptable est **une seule ligne par date** pour toutes les agences (`accounting_day.accounting_date` unique), ouverte et basculée automatiquement sous un verrou Java. La remise de période (`cash_period_remittance`) est unique par mois, toutes agences confondues. Les versements (`cash_deposit`) n'ont pas d'agence.
2. **Le « à verser » est un compteur, pas un registre.** `DailyCommercialReport.totalAmountToDeposit` est incrémenté par une dizaine d'écouteurs d'événements, certains dans la transaction, d'autres après le commit. Un écouteur qui échoue fausse le « à verser » sans trace, et rien ne permet de le recalculer.
3. **L'argent n'est pas suivi après le versement.** Il n'y a ni caisse des versements, ni coffre, ni banque : les « opérations agence » et « dépôts agence » sont des totaux **saisis à la main** (encaissement, dépense, solde), sans lien avec les versements réels. Les dépenses sont « déduites » de la remise mensuelle au lieu d'être payées depuis une caisse.
4. **Les contrôles reposent sur le nom du profil** (`user.is(SECRETARY)`, `user.is(GESTIONNAIRE)`) et sur des permissions d'indicateurs détournées (`ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` autorise une réallocation de surplus). Deux mécanismes concurrents traitent le surplus (réallocation et imputation sur dette), et la clôture des ventes n'a **pas encore** le contrôle « journées versées » que son plan annonce.

La cible tient en une phrase : **chaque franc encaissé par un commercial est une ligne de son registre « à verser » ; chaque versement, remise, dépense ou dépôt en banque est un mouvement entre deux comptes de trésorerie de l'agence ; chaque soir, la journée de chaque commercial est soldée (versée, ou son écart décidé), puis l'agence arrête sa caisse ; chaque mois, l'agence clôture.**

Le module **Finance & Caisse** gagne : un tableau de bord par profil, les **journées des commerciaux** (à verser, versé, écart), un **guichet de versement** avec billetage et reçu, la **trésorerie de l'agence** (caisse des versements, coffre, banque, Flooz, Mixx by Yas) avec journal et comptages, l'enregistrement des **dépenses** payées au guichet (reçu, budget indicatif, déduction à la remise), une file **écarts et dettes de caisse**, la gestion des **surplus**, les **remises au gestionnaire**, les **arrêtés de caisse**, la **clôture d'agence** qui les totalise et la **clôture du mois**.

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
| V6 | Montants en `Double` (`cash_deposit`, `daily_commercial_report`, `daily_operation_log`, `cash_period_remittance`, `cash_surplus_reallocation`, `daily_accountancy`) ; seule `expense.amount` est en `BigDecimal` | Erreurs d'arrondi possibles sur les sommes ; incompatible avec une règle « pas de tolérance d'écart » (§5.3) |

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

1. **Un registre « à verser » par commercial.** Chaque encaissement terrain écrit **une ligne** (`commercial_cash_entry`) dans la même transaction que la pièce source, avec catégorie, montant signé, référence source et clé d'idempotence. « À verser » = somme des lignes. La journée du commercial (`commercial_cash_day`) en est la synthèse recalculable ; l'ancien rapport journalier n'est plus la source de l'argent.
2. **Une journée par commercial, soldée chaque soir.** La journée est **ouverte** dès la première ligne, **versée** quand le versé couvre le « à verser » au franc près, sinon son **écart est décidé** (report motivé, dette, perte). Plus d'ouverture ni de fermeture manuelle de « caisse ».
3. **L'argent se déplace entre comptes, jamais ne disparaît.** Comptes de trésorerie par agence : caisse des versements, coffre, banque(s), Flooz, Mixx by Yas. Versement, remise de session de caisse, paiement de dépense, remise au gestionnaire, dépôt en banque, ajustement : chacun est **un mouvement** d'un compte vers un autre, avec pièce et auteur. Le solde d'un compte se calcule, il ne se saisit pas.
4. **Compter, c'est contrôler.** Tout comptage (billetage au guichet, coffre, arrêté du soir) produit un écart motivé ; l'écart de caisse d'agence est distinct de l'écart d'un commercial.
5. **Séparation des rôles.** Celui qui reçoit un versement ne l'annule pas ; une dépense payée par le secrétaire est contrôlée par le gestionnaire à la remise ; celui qui remet ne réceptionne pas ; celui qui arrête la caisse ne rouvre pas la journée.
6. **Une journée par agence, puis un mois par agence.** Arrêtés de caisse au fil de la soirée, clôture d'agence (supérieure, avec les ventes) qui arrête les caisses restantes, clôture mensuelle ; une date close refuse toute écriture sauf **régularisation** datée du jour, motivée et tracée (même règle que les ventes).
7. **Pas de duplication avec Ventes.** La Finance lit le Z de la caisse ventes et reçoit sa remise ; elle fournit à la clôture des ventes le contrôle « journées versées » par un port `finance.api`.
8. **Droits par permission `ROLE_*`**, jamais par nom de profil ; plus de permission d'indicateur pour autoriser une action.
9. **Paginé côté serveur** (`PageResponse`, `ely-paginator`, tri en liste blanche, état dans l'URL), avec `/summary` pour les totaux.
10. **L'ancien code est déprécié puis supprimé** (règle de transition en tête, lot 9).
11. **Montants exacts.** Tout montant Finance est un `BigDecimal` (colonne `numeric(19,2)`), additionné sans arrondi ; l'affichage arrondit au franc. Les nouvelles tables naissent en `numeric(19,2)` ; seules les tables qui restent actives hors de ce modèle sont converties (§9.3).
12. **Chacun ne voit que son périmètre.** Un profil TERRAIN ne voit que son agence, et un caissier ou un commercial que ses propres données ; un profil GLOBAL choisit l'agence. Le serveur applique ce filtre, pas l'écran (§6.1).
13. **Modèle neuf, indépendant de l'existant.** Journées, registre, versements, trésorerie, remises, écarts et clôtures ont leurs **propres tables et classes** ; aucune colonne ajoutée aux anciennes tables de caisse, aucun nouveau code qui lit ou écrit l'ancien modèle hors de la reprise d'ouverture. Pas d'écriture double entre l'ancien et le nouveau modèle.

---

## 5. Processus cibles

Abréviations : **COM** commercial, **CR** chef de recouvrement, **CAI** caissier (point de vente, module Ventes), **SEC** secrétaire (guichet des versements), **GES** gestionnaire, **ADM** administrateur.

### 5.1 Journée du commercial et « à verser »

- **Alimentation.** Chaque encaissement terrain écrit une ligne du registre, dans la transaction de la pièce source (plus d'écouteur après commit) :

  | Catégorie de versement | Sources (`OperationType` actuels) |
  |---|---|
  | Crédit | Recouvrements (`CREDIT_COLLECTION`, annulations en négatif), avances / acomptes de distribution, **comptant terrain** (distribution soldée, plan Ventes §5.3), recouvrements du chef de recouvrement |
  | Tontine | Collectes (`TONTINE_COLLECTION`), rattrapages (répartis par jour de cotisation) |
  | Adhésions (nouveaux comptes) | `NEW_ACCOUNT`, `ADHESION_PERSONAL`, `ADHESION_BUSINESS`, `ADHESION_EVENT`, `ADHESION_TOP_UP` : dans la version à plusieurs souscriptions, l'argent d'un nouveau compte **est** l'adhésion ; une seule catégorie (point A) |
  | Contrôle terrain | Montants retenus par un contrôle (`carnet`), affichés au guichet |

  Une vente **caisse** n'écrit jamais dans ce registre (règle Ventes). Le **chef de recouvrement** a sa propre journée et verse au même guichet (réponse 15).
- **Ventilation (réponse à la question 14).** Ventiler un versement, c'est dire à quelle catégorie et à quel jour chaque franc versé est affecté. Exemple : COM005 doit 318 000 du 28/11 (262 000 crédit, 56 000 tontine) et 364 000 du 01/12 ; il verse 600 000. La ventilation solde d'abord le 28/11 (crédit puis tontine), puis affecte les 282 000 restants au 01/12 ; il reste 82 000 dus sur le 01/12, et l'écran dit dans quelle catégorie. Cela sert à trois choses : savoir si l'argent des **cotisations tontine** (qui appartient aux clients) est bien rentré, imputer chaque **rattrapage tontine** au bon jour de cotisation, et calculer les dettes de caisse par nature. La ventilation a trois catégories : **crédit**, **tontine**, **adhésions** (nouveaux comptes compris, point A), plus le surplus qui devient un avoir. Les catégories sont une liste de référence, pas des colonnes : une catégorie **« solde de compte »** (argent ajouté par un client sur un compte BUSINESS ou EVENT) pourra être séparée des adhésions sans migration de structure (§13.3).
- **États de la journée** : `OUVERTE` (au moins une ligne) → `VERSÉE` (versé = à verser, au franc près) **ou** `ÉCART À DÉCIDER` (à l'arrêté du soir) → `SOLDÉE` (écart décidé : reporté, imputé sur l'avoir, mis en dette, accordé). **Pas de tolérance** (réponse 3) : tout écart, même de 50 F, est décidé ; un surplus devient un avoir. Une journée sans aucune ligne n'existe pas.
- **Fin de journée (mobile, lot 8 Ventes).** Le commercial signe son récapitulatif (à verser par catégorie) avant de passer au guichet ; le SEC voit la signature.
- **Indicateurs.** À verser du jour, taux de versement (versé ÷ à verser), journées non versées à 21 h, écart cumulé par commercial.

### 5.2 Versement au guichet

- **Qui.** Le **secrétaire** reçoit l'argent des commerciaux, des chefs de recouvrement et des caissiers (réponse 1) ; c'est lui qui remet ensuite au gestionnaire (§5.7). Le droit suit la permission `ROLE_FINANCE_DEPOSIT_RECEIVE`, accordée par défaut au profil secrétaire.
- **Étapes.** Choix du commercial → l'écran montre le **à verser** par catégorie (jours non soldés compris, du plus ancien au plus récent), les rattrapages tontine et le contrôle terrain → saisie du **billetage** : une ligne par billet et par pièce, avec **l'image de la coupure** (images existantes de `frontend/src/assets/images/money/`), sa valeur en grand, la quantité et le sous-total sur une seule ligne, sans retour à la ligne des montants → paiements **Flooz / Mixx by Yas** acceptés (réponse 2, référence de transaction obligatoire) → **ventilation automatique** sur les catégories et les jours les plus anciens (règle actuelle conservée), modifiable avant validation → le surplus éventuel est affiché comme tel → validation → **reçu numéroté** (PDF, impression, envoi au mobile) → mouvement « versement » vers la **caisse des versements** de l'agence (espèces) ou le compte Flooz / Mixx.
- **Contrôles.** Idempotence par référence ; journée d'agence ouverte ; total billetage = montant ; une seule ventilation possible par jour soldé ; contrôle terrain imputé visiblement.
- **Annulation (réponse 16).** Délai compté depuis la saisie, selon la permission de l'utilisateur (jamais selon le nom du profil) :

  | Permission | Délai par défaut | Accordée par défaut à |
  |---|---|---|
  | `ROLE_FINANCE_DEPOSIT_CANCEL` | 3 jours (`FINANCE_DEPOSIT_CANCEL_DAYS`) | secrétaire |
  | `ROLE_FINANCE_DEPOSIT_CANCEL_EXTENDED` | 7 jours (`FINANCE_DEPOSIT_CANCEL_EXTENDED_DAYS`) | gestionnaire |
  | `ROLE_FINANCE_DEPOSIT_CANCEL_UNLIMITED` | sans limite | administrateur |

  Motif obligatoire, contre-écriture (jamais de suppression), trace de l'auteur. Un versement déjà remis au gestionnaire ou daté d'une journée arrêtée ne s'annule que par une **régularisation** du jour (permission illimitée).
- **Indicateurs.** Versements du jour (nombre, montant, espèces / Mobile Money), délai moyen encaissement → versement, annulations demandées.

### 5.3 Écarts et dettes de caisse

- **Écart d'une journée** = à verser − versé, calculé à l'arrêté de caisse du soir, au franc près : **aucune tolérance** (réponse 3). Un manquant est d'abord couvert automatiquement par l'avoir du commercial s'il en a un (§5.4) ; le reste entre dans la file.
- **File « Écarts à décider »** (GES, `ROLE_FINANCE_GAP_DECIDE`), une ligne par commercial et par jour :

  | Décision | Effet |
  |---|---|
  | **Reporter** (versement promis) | Date limite jusqu'à **30 jours** (`FINANCE_GAP_MAX_DEFER_DAYS` = 30, réponse 4) ; l'écart reste ouvert ; passé la date, il revient dans la file en rouge |
  | **Imputer un surplus** | Fait automatiquement quand l'avoir existe ; manuel seulement pour un avoir créé après l'écart |
  | **Constituer une dette de caisse** | Crée un `DebtDocument` `CASH_SHORTAGE` par le port `CashDebtPort` (implémenté par `sale.DebtService`), avec le détail du registre au lieu des lignes recalculées ; règlement en espèces au guichet, par surplus, ou passage en perte (ADM) |
  | **Accorder** (perte acceptée) | Décision du GES (l'ADM en appui), motif obligatoire ; apparaît dans les indicateurs |

- **Clôture du mois** : aucun écart du mois ne peut rester **sans décision** ; un report encore dans ses 30 jours passe au mois suivant tel quel ; un écart non décidé est proposé en dette.
- **Correction de l'existant.** La ligne « Ventes au comptant » du calcul de dette disparaît (E3) ; la dette mensuelle devient la somme des écarts décidés « dette » du mois, plus un recalcul global.

### 5.4 Surplus du commercial

- Un versement au-delà du « à verser » crée un **avoir** du commercial (`commercial_credit_balance`), visible au guichet et sur son reçu.
- **Conservation et imputation (réponse 5).** L'avoir est **conservé** d'un jour, d'un mois à l'autre ; il est **imputé automatiquement** sur le prochain manquant du commercial (le plus ancien d'abord), puis sur ses dettes de caisse ouvertes. Chaque imputation est un mouvement daté, annulable par contre-écriture.
- **Fin d'exercice** : l'avoir est imputé sur les dettes ouvertes du commercial ; le **reste est conservé** et reste utilisable l'année suivante pour régler d'autres dettes (plan [`year_end_closure.plan.md`](year_end_closure.plan.md), §7.2).
- **Restitution** en espèces seulement en cas de **fin de contrat** du commercial, à tout moment. Décision du GES (`ROLE_FINANCE_CREDIT_BALANCE_REFUND`), mouvement de sortie du guichet, reçu signé.
- **Un seul mécanisme** : `CashSurplusReallocationService` et l'imputation `CASH_SURPLUS` de `DebtService` sont remplacés par l'avoir ; les deux sont dépréciés.

### 5.5 Trésorerie de l'agence : caisse des versements, coffre, banque, Mobile Money

- **Comptes par agence** (`treasury_account`) : `GUICHET` (caisse des versements tenue par le SEC), `COFFRE` (tenu par le GES), `BANQUE` (un ou plusieurs comptes, réponse 9), `FLOOZ`, `MIXX_BY_YAS`. Pas de petite caisse : les dépenses se paient avec l'espèce du guichet (point E ; évolution possible au §13.3).
- **Mouvements** (`treasury_movement`, un compte source, un compte destination, montant, nature, pièce, auteur) :

  | Nature | De → vers | Déclencheur |
  |---|---|---|
  | Versement commercial | (extérieur) → GUICHET / FLOOZ / MIXX | §5.2 |
  | **Remise de session de caisse ventes** | (session du point de vente) → GUICHET (espèces), FLOOZ, MIXX | Clôture de session et Z dans Ventes ; le caissier remet au **secrétaire** (réponse 1), qui **recompte** et confirme ; écart motivé, validé par le GES. L'argent part ensuite au gestionnaire avec la remise du guichet (§5.7) |
  | Paiement de dépense | GUICHET / COFFRE / BANQUE / Mobile Money → (extérieur) | §5.6 |
  | **Remise au gestionnaire** | GUICHET → COFFRE | §5.7 |
  | Dépôt en banque | COFFRE → BANQUE | Bordereau (numéro, scan) — remplace « Dépôts agence » |
  | Retrait banque, apport, virement entre agences | BANQUE → COFFRE, (extérieur) → COFFRE, COFFRE(A) → COFFRE(B) | GES, pièce obligatoire |
  | Ajustement de comptage | compte ↔ « écart de trésorerie » | Comptage avec écart, motif, validation GES |

- **Comptage** (`cash_count`, lignes par coupure) : au guichet à chaque versement, au coffre à chaque remise et à l'arrêté du soir ; écart = compté − calculé.
- **Plafond d'espèces** au guichet (`FINANCE_GUICHET_CASH_LIMIT`, réponse 17) : configurable par agence, **illimité par défaut** ; s'il est fixé, au-delà, point d'attention « faire une remise au gestionnaire ».
- **Dépôt en banque** : bordereau (numéro et scan) obligatoire, rapprochement avec le relevé à la clôture du mois (réponse 9).
- **Remplacement de l'existant.** « Opérations agence » (`AgencyDailyReport`) et « Dépôts agence » (`AgencyWeeklyDeposit`) deviennent des **vues calculées** du journal de trésorerie (plus de saisie de totaux).

### 5.6 Dépenses

- **Pas d'approbation (point B).** Une dépense est faite **avant** d'être enregistrée : le secrétaire la paie avec l'espèce dont il dispose au guichet, puis l'enregistre (type, montant, bénéficiaire, motif, date de paiement). Elle naît `PAYÉE` et crée le mouvement GUICHET → extérieur. Le gestionnaire peut aussi enregistrer une dépense payée depuis le coffre ou la banque.
- **Contrôle à la remise.** À la remise au gestionnaire (§5.7), les dépenses de la période sont **déduites** pour calculer le montant réel à remettre ; le gestionnaire les voit, avec leurs reçus, au moment de réceptionner. Une dépense comprise dans une remise reçue ne peut plus être annulée.
- **Annulation ou correction** : avec motif, par contre-mouvement (`ANNULÉE`), jamais de suppression ; même délai par permission que les versements.
- **Types** : libellé, catégorie (`FONCTIONNEMENT`, `PERSONNEL`, `TRANSPORT`, `ACHAT_MARCHANDISES`…), **photo du reçu obligatoire au-delà d'un montant** configurable par type, **budget mensuel** facultatif par agence : alerte **indicative** quand il est dépassé, jamais de blocage.
- **Achats de marchandises (réponse 8).** Les dépenses créées par une réception fournisseur (`SupplyExpensePort`) gardent leur type ; le type porte un réglage **« compte dans les charges de l'agence »** (oui / non), désactivé par défaut pour `ACHAT_MARCHANDISES`.
- **Indicateurs.** Dépenses du mois par type et vs budget (indicatif), dépenses à déduire de la prochaine remise, dépenses sans reçu au-delà du seuil.

### 5.7 Remise au gestionnaire

- Remplace la remise de période mensuelle. **Qui** : le SEC remet l'argent reçu des commerciaux et des caissiers ; le GES (ou ADM) réceptionne.
- **Période choisie (réponse 6).** La remise porte sur une période **date de début – date de fin** choisie à la création, avec deux raccourcis : **semaine** (par défaut) et **mois**. Les périodes de deux remises d'une même agence ne se chevauchent pas.
- **Étapes (cas normal).** Le SEC choisit la période et compte le GUICHET (billetage) → crée la remise. **Montant à remettre** = versements en espèces + remises de sessions recomptées − **dépenses payées par le secrétaire** − annulations de la période ; le comptage du guichet doit retrouver ce montant, sinon l'écart est motivé → `EN ATTENTE` → le GES recompte et **accuse réception** → `REÇUE` (mouvement GUICHET → COFFRE) ; écart de recomptage motivé. Celui qui remet ne réceptionne pas.
- **Remise déclarée par le gestionnaire.** Quand l'argent lui a été remis en main et que c'est le GES qui l'enregistre, il **déclare et réceptionne en une seule étape** (`ROLE_FINANCE_REMITTANCE_RECEIVE`) : la remise naît `REÇUE`, avec le nom du remettant choisi dans la liste (SEC de l'agence) et la mention « déclarée par le gestionnaire ». Aucune autre validation n'est attendue ; le remettant la voit dans son historique.
- **Par agence.** Une remise en attente au plus par agence.
- **Versements remis** : un versement inclus dans une remise reçue ne peut plus être annulé (règle actuelle conservée).

### 5.8 Arrêtés de caisse et clôture d'agence

**Arrêtés de caisse et clôture d'agence (réponse 10, point C).** Les deux coexistent, et la clôture d'agence est **supérieure** :

- Chaque **caisse** de l'agence (guichet du secrétaire, coffre du gestionnaire, comptes Flooz et Mixx by Yas ; les sessions de caisse ventes ont leur Z dans Ventes) peut être **arrêtée une à une** au fil de la soirée : comptage (billetage) ou relevé, écart motivé, état `ARRÊTÉE`, auteur et heure.
- La **clôture d'agence** (`/sales/day-close`, 21 h) clôture les ventes et la caisse en une action. Elle **arrête d'office** chaque caisse restée ouverte, à son solde calculé, avec la mention « arrêtée par la clôture d'agence, non comptée », et fait le **total de l'agence** (somme des caisses arrêtées). Il n'y a donc plus de paramètre de mode ni d'heure d'arrêté séparée.

Ordre du soir dans une agence :

1. Les commerciaux versent (avant 21 h par défaut).
2. Les caissiers clôturent leur session (Z, Ventes) et **remettent** l’argent au secrétaire, qui recompte (§5.5).
3. La **clôture des ventes du jour** (`/sales/day-close`, 21 h, SEC / GES / ADM) appelle le nouveau port `finance.api.CommercialCashDayPort` : contrôle **bloquant** « journées des commerciaux versées ou écart décidé ». Ce contrôle manque aujourd'hui (A1) ; il est ajouté par le lot 1.
4. Les **caisses** peuvent être arrêtées une à une (`ROLE_FINANCE_CASH_CLOSE` : SEC pour le guichet, GES pour le coffre).
5. La **clôture d'agence** (`ROLE_FINANCE_DAY_CLOSE` : SEC avec permission, GES, ADM) montre les contrôles des ventes et de la caisse sur une seule liste, arrête les caisses restantes et totalise. Liste de contrôle :
   - clôture des ventes du jour faite ;
   - toutes les journées des commerciaux versées ou leur écart décidé ;
   - remises de sessions de caisse ventes reçues et recomptées ;
   - dépenses du jour enregistrées, reçu joint au-delà du seuil (non bloquant) ;
   - demandes d'annulation de versement décidées ;
   - caisses arrêtées une à une, écarts motivés ; à défaut, arrêtées d'office au solde calculé (information) ;
   - (information) montant du guichet en attente de remise au gestionnaire.
   Un point bloquant peut être levé avec un motif (comme pour les ventes).
- **Effet.** Journée Finance de l'agence `CLOSE` : versements, dépenses et mouvements de la date figés ; saisie tardive = **régularisation** du jour avec référence (`ROLE_FINANCE_DAY_REGULARIZE`). Réouverture : GES (`ROLE_FINANCE_DAY_REOPEN`, l'ADM en appui), motif.
- **Rapport.** PDF « Arrêté de caisse du jour » : à verser / versé / écarts par commercial, mouvements par compte, soldes comptés, dépenses.
- **Remplace** la journée comptable globale (`AccountingDay`, `DailyAccounting`) et sa bascule automatique.

### 5.9 Clôture du mois

- **Ce que fait la clôture du mois (question 11).** L'arrêté du soir fige **un jour**. La clôture du mois fige **le mois entier** d'une agence une fois tout vérifié : on ne peut plus rien modifier sur ce mois (ni versement, ni dépense, ni annulation, ni régularisation), et les chiffres du rapport mensuel ne bougent plus. Décision (point D) : le **gestionnaire** la fait, **au plus tard le 5 du mois suivant** ; un oubli déclenche une **alerte** au tableau de bord, rien n'est bloqué.
- **Par agence**, du 1er au 5 du mois suivant (délai `FINANCE_MONTH_CLOSE_DAYS` = 5), par GES (`ROLE_FINANCE_MONTH_CLOSE`).
- **Liste de contrôle** : toutes les clôtures d'agence du mois faites ; aucun écart sans décision (les reports encore dans leurs 30 jours passent au mois suivant) ; avoirs reportés (ils sont conservés, §5.4) ; remises au gestionnaire couvrant le mois reçues ; dépôts en banque rapprochés du relevé (saisie du solde de relevé, écart motivé) ; dépenses du mois comprises dans une remise reçue ; rapport mensuel des commerciaux généré (`CommercialReportMonthly`) et figé.
- **Effet.** Mois `CLOS` : plus aucune écriture du mois, même en régularisation journalière ; réouverture par le GES (l'ADM en appui), motivée.
- **Fin d'exercice.** La clôture de décembre est le prérequis de la clôture annuelle (bilan de gestion, à-nouveaux, archivage), proposée dans un plan séparé : [`year_end_closure.plan.md`](year_end_closure.plan.md).
- **Rapport.** PDF et Excel « Clôture du mois » : trésorerie (soldes d'ouverture, mouvements, soldes de clôture par compte), versements, dépenses par type vs budget, écarts et dettes, surplus.

### 5.10 Rapport journalier

- Le **cockpit** de pilotage (`/report/daily` : performance, fiche commercial, synthèse annuelle) reste dans **Pilotage & Rapports** et lit les montants d'argent (à verser, versé, écart) par le port `CommercialCashDayPort` du nouveau modèle.
- La **partie argent** (saisie d'un versement, liste des versements, journal des opérations, remise, réallocation de surplus) passe dans **Finance** : écrans « Journées des commerciaux », « Versements », « Journal de trésorerie », « Remises ». Les pages `report/daily/deposits`, `daily/journal`, `daily/remittance` et `daily/classic` sont remplacées et redirigées.

---

## 6. Rôles et droits

Le **gestionnaire** gère l'entreprise (toutes les agences) et prend **toutes les décisions financières** ; il peut déléguer au secrétaire la gestion courante d'une agence. L'**administrateur** est un superviseur technique : il a les mêmes accès que le gestionnaire pour lui venir en appui, sans décision qui lui soit réservée (réponse du 2026-12-01, plan de clôture d'exercice). La colonne ADM ci-dessous se lit ainsi.

| Action | COM | CR | CAI | SEC | GES | ADM |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Consulter sa journée, son à verser, ses versements, son avoir | ✓ (mobile) | ✓ | | | | |
| Recevoir un versement (guichet) | | | | ✓ | ✓ (perm.) | |
| Annuler un versement (3 j / 7 j / sans limite selon la permission) | | | | ✓ (3 j) | ✓ (7 j) | ✓ |
| Remettre sa session de caisse ventes au secrétaire | | | ✓ | | | |
| Recompter et réceptionner une remise de session de caisse | | | | ✓ | ✓ | |
| Enregistrer une dépense déjà payée (guichet ; coffre ou banque pour le GES) | | | | ✓ | ✓ | |
| Annuler une dépense (motif, délai de la permission) | | | | ✓ (3 j) | ✓ (7 j) | ✓ |
| Créer une remise au gestionnaire | | | | ✓ | | |
| Réceptionner une remise, ou la déclarer et la réceptionner en une étape | | | | | ✓ | ✓ |
| Restituer un avoir (fin de contrat du commercial) | | | | | ✓ | ✓ |
| Dépôt / retrait en banque, apport, virement entre agences | | | | | ✓ | ✓ |
| Saisir un comptage (guichet, coffre) | | | | ✓ | ✓ | |
| Décider un écart (reporter, imputer, dette) | | | | | ✓ | ✓ |
| Accorder un écart (perte) | | | | | ✓ | ✓ |
| Arrêter une caisse (guichet pour le SEC, coffre pour le GES) | | | | ✓ | ✓ | ✓ |
| Clôturer l'agence (ventes, caisses restantes, total) | | | | ✓ (perm.) | ✓ | ✓ |
| Régulariser sur une journée close | | | | | ✓ (perm.) | ✓ |
| Rouvrir une journée, un mois | | | | | ✓ | ✓ |
| Clôturer le mois | | | | | ✓ | ✓ |
| Paramètres Finance, types de dépense | | | | | ✓ (types) | ✓ |

« perm. » : seulement si la permission est accordée à l'utilisateur ; le droit suit toujours la permission, jamais le nom du profil.

**Permissions proposées** (`@PreAuthorize`) : `ROLE_FINANCE_DEPOSIT_RECEIVE`, `ROLE_FINANCE_DEPOSIT_CANCEL`, `ROLE_FINANCE_DEPOSIT_CANCEL_EXTENDED`, `ROLE_FINANCE_DEPOSIT_CANCEL_UNLIMITED`, `ROLE_FINANCE_SESSION_REMITTANCE_RECEIVE`, `ROLE_FINANCE_CREDIT_BALANCE_REFUND`, `ROLE_FINANCE_VIEW_AGENCY`, `ROLE_FINANCE_EXPENSE_REQUEST`, `ROLE_FINANCE_EXPENSE_APPROVE`, `ROLE_FINANCE_EXPENSE_PAY`, `ROLE_FINANCE_REMITTANCE_SUBMIT`, `ROLE_FINANCE_REMITTANCE_RECEIVE`, `ROLE_FINANCE_TREASURY_MOVE`, `ROLE_FINANCE_CASH_COUNT`, `ROLE_FINANCE_GAP_DECIDE`, `ROLE_FINANCE_GAP_WRITE_OFF`, `ROLE_FINANCE_DAY_CLOSE`, `ROLE_FINANCE_DAY_REGULARIZE`, `ROLE_FINANCE_DAY_REOPEN`, `ROLE_FINANCE_MONTH_CLOSE`, `ROLE_FINANCE_SETTINGS`, `ROLE_FINANCE_VIEW` (lecture du module).

**Dépréciées puis supprimées (lot 9)** : `ROLE_OPEN_CASH_DESK`, `ROLE_CLOSE_CASH_DESK`, `ROLE_OPEN_ACCOUNTING_DAY`, `ROLE_CLOSE_ACCOUNTING_DAY`, `ROLE_CONSULT_OPEN_ACCOUNTING_DAY`, `ROLE_CONSULT_AGENCY_REPORT`, `ROLE_EDIT_AGENCY_REPORT`, `ROLE_DEL_AGENCY_REPORT`, `ROLE_CONSULT_AGENCY_DEPOSIT`, `ROLE_EDIT_AGENCY_DEPOSIT`, `ROLE_DEL_AGENCY_DEPOSIT`, `ROLE_CANCEL_EXPENSE` (remplacée par l'annulation tracée). Les contrôles `user.is(SECRETARY / GESTIONNAIRE / ADMIN / SU)` de `CashDepositService` et `CashPeriodRemittanceService` sont remplacés par des `@PreAuthorize`. `ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` reste une permission **de lecture** seulement. Conservées : `ROLE_KPI_FINANCIER_DEPENSE`, `ROLE_DEBT_MANAGEMENT`, `ROLE_CASH_REGISTER_*` (Ventes).

### 6.1 Périmètre des données : agence et utilisateur

Deux filtres s'appliquent **côté serveur**, sur chaque lecture comme sur chaque écriture ; l'écran ne fait que refléter ce que l'API renvoie. Un écran ne montre jamais une agence ou un utilisateur hors du périmètre, même dans un historique, un total, un export ou un point d'attention.

**Filtre agence**, par le mécanisme existant (`AgencyProfils`, `AgencyScopeFilter`, `AgencyContext`) :

| Profil | Classe | Agence vue |
|---|---|---|
| Secrétaire (`SECRETARY`), caissier (`CASHIER`), chef de recouvrement (`RECOVERY_MANAGER`), commercial (`PROMOTER`), magasinier (`STOREKEEPER`) | **TERRAIN** | **Son agence seulement.** L'agence vient du compte (`AgencyContext`), jamais d'un paramètre de requête : un `agencyId` envoyé par l'écran est ignoré. Pas de sélecteur d'agence à l'écran |
| Gestionnaire (`GESTIONNAIRE`), administrateur (`ADMIN`, `SUPER_ADMIN`), chef magasinier (`STOREKEEPER_MANAGER`) | **GLOBAL** | Toutes les agences, avec un **sélecteur d'agence** (« Toutes les agences » ou une agence) ; l'agence choisie est dans l'URL |

**Filtre utilisateur**, à l'intérieur de l'agence :

| Données | Commercial / chef de recouvrement | Caissier | Secrétaire | Gestionnaire, administrateur |
|---|---|---|---|---|
| Journée, registre, avoir, écarts, dettes de caisse | les siens (mobile) | — | toute l'agence | agence(s) choisie(s) |
| Versements et reçus | les siens (mobile) | — | toute l'agence | agence(s) choisie(s) |
| Sessions de caisse et leurs remises | — | **les siennes seulement** | toute l'agence | agence(s) choisie(s) |
| Trésorerie, journal, comptages | — | — | son agence | agence(s) choisie(s) |
| Remises au gestionnaire | — | — | celles de son agence | agence(s) choisie(s) |
| Dépenses | — | — | son agence | agence(s) choisie(s) |
| Arrêtés du jour, clôtures du mois | — | — | son agence (arrêté seulement) | agence(s) choisie(s) |
| Tableau de bord | — | ses sessions | son agence | agence(s) choisie(s) |

Règles de mise en œuvre :

- Chaque requête Finance prend l'agence dans `AgencyContext` pour un profil TERRAIN ; pour un profil GLOBAL, `agencyId` est un filtre facultatif. Toutes les nouvelles tables Finance naissent avec `agency_id` (`finance_day`, `commercial_cash_day`, `finance_deposit`, `finance_*_remittance`, `treasury_*`, `cash_gap`) ; aucune ancienne table n'est complétée.
- Le filtre utilisateur s'appuie sur la permission : sans `ROLE_FINANCE_VIEW_AGENCY`, un utilisateur ne lit que ses propres lignes (`cashier_username`, `commercial_username`) ; avec, il lit toute son agence. Le caissier ne l'a pas.
- Tests d'intégration obligatoires par point d'entrée : un utilisateur TERRAIN de l'agence A ne lit ni n'écrit rien de l'agence B ; un caissier ne lit pas la session d'un autre caissier.
- Constat sur l'existant : le cloisonnement des profils TERRAIN repose sur le nom du profil (`AgencyProfils`). Il est conservé tel quel pour le périmètre d'agence ; les **droits d'action** restent des permissions `ROLE_*`.

---

## 7. Pilotage : tableau de bord et indicateurs

Tableau de bord du module (maquette `01`), adapté au profil (GES, SEC, CAI, ADM) et au périmètre du §6.1 : le caissier ne voit que ses sessions, le secrétaire son agence, le gestionnaire l'agence choisie.

| Indicateur | Définition | Cible / alerte (à confirmer) |
|---|---|---|
| À verser du jour | Σ registre du jour, par catégorie (crédit, tontine, adhésions) | — |
| Taux de versement | Versé ÷ à verser (jour, mois) | < 100 % à 21 h en orange |
| Journées non versées | Commerciaux dont la journée n'est ni versée ni décidée | > 0 à l'heure de clôture en orange, veille en rouge |
| Écarts à décider | Nombre, montant, âge | Âge > 2 j en rouge |
| Manquants / surplus du mois | Σ écarts négatifs / avoirs créés | — |
| Dettes de caisse en cours | Montant restant, nombre de commerciaux | Tendance |
| Trésorerie | Solde calculé par compte (guichet, coffre, banque, Flooz, Mixx) et dernier comptage | Écart de comptage ≠ 0 en orange ; guichet > plafond (s'il est fixé) en orange |
| Remises | Remises de sessions de caisse non reçues ; remise au gestionnaire en attente | Âge > 24 h en orange |
| Dépenses | Payées du mois vs budget, par type ; à déduire de la prochaine remise ; sans reçu au-delà du seuil | Budget dépassé en orange (indicatif) |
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
| | Guichet : nouveau versement | `/finance/deposits/new` | `cash-deposit-modal`, `/cash-desk/daily-operation`, TFJ (billetage) | SEC (permission de recevoir) |
| | Versements | `/finance/deposits` | `/report/daily/deposits` | SEC, GES |
| Trésorerie | Caisse, coffre et banque | `/finance/treasury` | `/operation/list`, `/deposit/list` | SEC, GES, ADM |
| | Journal de trésorerie | `/finance/treasury/journal` | `/report/daily/journal` | SEC, GES, ADM |
| | Remises | `/finance/remittances` | `/report/daily/remittance` | SEC, GES, CAI (ses remises) |
| Dépenses | Dépenses | `/finance/expenses` | `/expense`, `/expense/list` | SEC, GES |
| Contrôle | Écarts et dettes de caisse | `/finance/gaps` | dettes de caisse de `/debts`, `surplus-reallocation-dialog` | GES, ADM |
| | Clôture d’agence et arrêté de caisse | `/finance/day-close` (même action que `/sales/day-close`) | `/accounting-day`, `/cash-desk/open` (fermeture) | SEC (perm.), GES, ADM |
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
| `04-guichet.html` | Nouveau versement | Commercial, à verser par jour et catégorie, billetage avec l'image de chaque billet et pièce, Flooz / Mixx by Yas, ventilation proposée, surplus en avoir, reçu |
| `05-versements.html` | Versements | Liste paginée (période, commercial, mode, état), reçu, annulation avec le délai de la permission de l'utilisateur |
| `06-tresorerie.html` | Caisse, coffre et banque | Comptes de l'agence (solde calculé, dernier comptage), mouvements du jour, actions : comptage, dépôt en banque, apport, virement ; remises de sessions de caisse à recevoir |
| `07-journal.html` | Journal de trésorerie | Tous les mouvements, filtres (compte, nature, période), paginé, export |
| `08-remises.html` | Remises | Remises des sessions de caisse au secrétaire (Z, recomptage ; le caissier ne voit que les siennes) ; remise au gestionnaire sur une période choisie (création par le secrétaire puis accusé, ou déclaration et réception directes par le gestionnaire) |
| `09-depenses.html` | Dépenses | Enregistrement d'une dépense déjà payée (compte, reçu photo au-delà du seuil), liste paginée (à déduire de la remise, remises, annulées), budget indicatif par type |
| `10-ecarts.html` | Écarts et dettes de caisse | File des écarts à décider (reporter jusqu'à 30 j, dette, accorder ; avoir imputé automatiquement), dettes de caisse en cours, avoirs des commerciaux et restitution |
| `11-arrete-jour.html` | Clôture d’agence et arrêtés de caisse | Caisses de l'agence arrêtées une à une ou d'office par la clôture, total de l'agence, contrôles des ventes et de la caisse sur une seule liste (§5.8), historique limité à l’agence pour un profil TERRAIN |
| `12-cloture-mois.html` | Clôture du mois | Liste de contrôle (§5.9), trésorerie d'ouverture / clôture, rapprochement bancaire, rapport |
| `13-parametres.html` | Paramètres Finance | Report maximal (30 j), avoirs (imputation automatique, restitution), plafond du guichet (illimité par défaut), période par défaut des remises, délais d'annulation par permission, clôture d'agence et délai de clôture du mois (5 jours), modes de versement, coupures du billetage, comptes de trésorerie, types de dépense (reçu au-delà d'un montant, budget indicatif, catégorie, charge de l'agence) |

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
| Versements | `POST /api/cash-deposits`, `/{id}/cancel`, `/catchup-allocation` | `POST /api/v2/finance/deposits` (billetage structuré, paiements Mobile Money, ventilation, reçu), `GET …/deposits` paginé, `POST …/deposits/{id}/cancellations` (délai selon la permission), `GET …/deposits/{id}/receipt.pdf` |
| Trésorerie | `/api/v1/agency-daily-reports`, `/api/v1/agency-weekly-*` | `GET /api/v2/finance/treasury/accounts`, `GET …/treasury/movements` (paginé, `/summary`), `POST …/treasury/transfers`, `POST …/treasury/counts` |
| Remises de sessions de caisse | `CashSalesRegisterService.close` (Z) | Événement `CashSessionClosedEvent` (Ventes) → remise `EN ATTENTE` au guichet du secrétaire ; `POST /api/v2/finance/session-remittances/{id}/receive` (recomptage) ; le caissier ne lit que ses sessions |
| Remise au gestionnaire | `/api/cash-period-remittances/{summary,submit,acknowledge,initiate}` | `POST /api/v2/finance/remittances` (période début – fin), `POST …/{id}/receive`, `POST …/remittances/declared` (déclaration et réception par le gestionnaire) ; par agence |
| Dépenses | `/api/v1/expenses` (CRUD), `/api/v1/expense-types` | `/api/v2/finance/expenses` : demande, `approve`, `reject`, `pay`, `cancel`, justificatif ; types enrichis |
| Écarts, avoirs, dettes | `/api/cash-deposits/reallocate-surplus`, `DebtService` (constitution manuelle) | `GET /api/v2/finance/gaps` (paginé), `POST …/gaps/{id}/decisions` ; `GET …/credit-balances` ; SPI `finance.api.CashDebtPort` implémenté par `sale` |
| Arrêté du jour | `/api/v1/accounting-days/{open,close,current}`, `/api/v1/cash-desks/{open,close}` | `GET /api/v2/finance/day-closures/{date}` (contrôles) + `POST …/close`, `POST …/reopen` ; `GET …/day-closures` (historique) ; PDF |
| Clôture du mois | — | `GET /api/v2/finance/month-closures/{yyyy-MM}` + `POST …/close`, `POST …/reopen` ; PDF + Excel |
| Paramètres | propriétés applicatives | `GET/PUT /api/v2/finance/settings` |
| Tableau de bord | `/api/v1/finance/dashboard` | Indicateurs §7, filtrés par agence et par permission |

### 9.2 Code : nouveau modèle et ancien modèle gelé

**Nouveau code**, dans le module `finance`, en sous-paquets par fonctionnalité (`finance.day`, `finance.ledger`, `finance.deposit`, `finance.treasury`, `finance.remittance`, `finance.expense`, `finance.gap`, `finance.closure`, `finance.api` pour les ports). Aucune de ces classes n'étend, n'appelle ni ne lit une classe de l'ancien modèle ; les tests portent sur le nouveau modèle seul.

| Fonctionnalité | Nouvelles classes (indicatif) | Remplace (gelé puis supprimé) |
|---|---|---|
| Journée d'agence | `FinanceDay`, `FinanceDayService.ensureWritable(agencyId, date)`, `FinanceDayRegularization` | `AccountingDay`, `AccountingDayService`, `AccountingDayStepExecutor`, `DailyAccounting`, `DailyAccountingService` (bascule automatique, `synchronized`) |
| Journée du commercial et registre | `CommercialCashDay` (état `OPEN`, `DEPOSITED`, `GAP_PENDING`, `SETTLED`), `CommercialCashEntry`, `CommercialCashLedgerService` derrière le port `CommercialCashLedgerPort` | `DailyAccountancy`, `DailyAccountancyService`, `/api/v1/cash-desks/*`, TFJ, écritures « à verser » / « versé » de `reporting.DailyReportEventListener` |
| Versements | `Deposit`, `DepositPayment` (espèces, Flooz, Mixx by Yas), `DepositAllocation` (ventilation par jour et catégorie), `DepositCancellation`, `ReceiptNumberGenerator`, `DepositService` | `CashDeposit`, `CashDepositService`, billetage JSON, lignes filles de rattrapage |
| Trésorerie | `TreasuryAccount`, `TreasuryMovement`, `CashCount`, `CashCountLine`, `TreasuryAccountClosure` | `AgencyDailyReport`, `AgencyWeeklyReport`, `AgencyWeeklyDeposit` (saisie de totaux) |
| Remises | `SessionRemittance` (Z de Ventes), `ManagerRemittance` (période, déclarée ou non) | `CashPeriodRemittance`, `CashPeriodRemittanceService` |
| Écarts et avoirs | `CashGap`, `CommercialCreditBalance`, `CreditBalanceMovement`, port `CashDebtPort` | `CashSurplusReallocation`, `CashSurplusReallocationService`, imputation `CASH_SURPLUS` de `DebtService` |
| Clôtures | `AgencyClosureService` (arrête les caisses restantes, total), `FinanceMonthClosure` | Bascule de `AccountingDay` |

- **Dépenses** : `Expense` est déjà par agence et en `BigDecimal` ; elle est **conservée et complétée** (compte payeur, reçu, lien remise, annulation par contre-mouvement), car ce n'est pas une classe de journée ou de caisse. `SupplyExpensePortAdapter` → catégorie `ACHAT_MARCHANDISES`.
- **Rapport journalier (Pilotage)** : `DailyCommercialReport` reste la source des indicateurs de performance du cockpit, mais n'est plus la source de l'argent. Ses compteurs « à verser » et « versé » sont dépréciés ; le cockpit lit ces montants par le port `finance.api.CommercialCashDayPort`.
- **Points d'entrée hors Finance** : `SaleDayClosureService` ajoute le contrôle bloquant « journées des commerciaux versées » (port Finance) ; `CashSalesRegisterService` (Ventes) publie `CashSessionClosedEvent` à la clôture de session ; `DebtService.computeCashGapForDay/Month` perd la ligne « Ventes au comptant » et constitue la dette depuis les écarts décidés ; les appelants de `getOpenAccountingDate()` (recouvrement, synchronisation) passent à la date métier du jour.
- **Règles reprises, code réécrit** : ventilation automatique du jour le plus ancien et des catégories, imputation des rattrapages tontine au jour de cotisation, versement compris dans une remise reçue non annulable.
- **Ancien modèle gelé** : à la bascule, ses écritures sont coupées (services marqués `@Deprecated(forRemoval = true)`, points d'entrée renvoyant vers `/api/v2/finance`), ses tables restent en lecture pour l'historique, puis tout est supprimé au lot 9.

### 9.3 Migrations Flyway proposées

Dernière migration sur la branche : `V089` ; `V052`–`V061` restent réservés à `main`. La refonte Finance commence à **`V090`** :

| Migration | Contenu |
|---|---|
| `V090__finance_amounts_to_numeric.sql` | Passage en `numeric(19,2)` (`BigDecimal`, réponse 3) des seules tables qui **restent actives** hors du nouveau modèle : `cash_register_payment`, `cash_sales_register_entry`, `cash_sales_register_session` (caisse Ventes), `daily_commercial_report` (cockpit). Conversion sans perte (`ROUND(x, 2)`), contrôle des sommes avant / après. Les tables gelées (`cash_deposit`, `cash_period_remittance`, `cash_surplus_reallocation`, `daily_operation_log`, `daily_accountancy`, `accounting_day`, `agency_*`) ne sont pas modifiées |
| `V091__finance_day_per_agency.sql` | `finance_day` (agence, date, statut, contrôles, auteur, motif ; unique `(agency_id, business_date)`), `finance_day_regularization` ; `accounting_day` n'est pas modifiée (gelée, supprimée au lot 9) ; paramètres `FINANCE_*` |
| `V092__commercial_cash_ledger.sql` | `commercial_cash_entry` (agence, commercial, date métier, catégorie, montant signé `numeric`, `source_type`, `source_id`, clé unique d'idempotence, auteur) ; index par commercial et date ; `commercial_cash_day` (agence, commercial, date, état `OPEN` / `DEPOSITED` / `GAP_PENDING` / `SETTLED`, à verser, versé, écart, signature de fin de journée ; unique `(commercial, business_date)`) |
| `V093__finance_deposits.sql` | Tables neuves : `finance_deposit` (agence, commercial, numéro de reçu unique, montant, statut, reçu par, lien `treasury_movement`, `cash_count_id`, clé d'idempotence), `finance_deposit_payment` (mode `CASH` / `FLOOZ` / `MIXX_BY_YAS`, référence), `finance_deposit_bill` (coupure, quantité), `finance_deposit_allocation` (journée, catégorie, montant), `finance_deposit_cancellation` (auteur, motif, délai appliqué). `cash_deposit` n'est pas modifiée. Numéro avancé avant la trésorerie : Flyway n'est pas `out-of-order` |
| `V094__treasury_accounts_and_movements.sql` | `treasury_account` (agence, nature, libellé, IBAN / numéro marchand, plafond, actif), `treasury_movement` (compte source, compte destination, montant, nature, pièce, auteur, régularisation), `cash_count` + `cash_count_line` (coupure, quantité), `treasury_account_closure` (compte, date, calculé, compté, écart). Le drapeau d'origine est ajouté ensuite : la migration était déjà appliquée |
| `V095__finance_remittances.sql` | Tables neuves : `finance_session_remittance` (session de caisse ventes, attendu par mode, recompté, écart, reçu par), `finance_manager_remittance` (agence, `period_start`, `period_end`, montant calculé, compté, recompté, `declared_by_manager`, remettant, réceptionnaire, lien mouvement). `cash_period_remittance` n'est pas modifiée |
| `V096__treasury_account_closure_origin.sql` | `treasury_account_closure.closed_by_agency_closure` : vrai quand la clôture d'agence a arrêté la caisse au solde calculé |
| `V097__cash_gaps_and_credit_balances.sql` | `cash_gap` (agence, commercial, date, montant, statut, décision, date limite de report, dette liée, auteur), `commercial_credit_balance` + mouvements d'avoir (imputation, restitution) |
| `V098__expense_v2.sql` | `expense` : `status` (`PAID`, `CANCELLED`), `beneficiary`, `paid_by`, `paid_from_account_id`, `paid_from_kind`, `receipt_reference`, `remittance_id`, `cancel_reason`, lien mouvement ; `expense_type` : `category`, `monthly_budget`, `attachment_required_above`, `counts_as_agency_charge`. Livré avant la clôture du mois |
| `V099__finance_month_closure_and_permissions.sql` | `finance_month_closure` (agence, mois, contrôles, solde de relevé bancaire, auteur), permissions `ROLE_FINANCE_*` et rattachement aux profils par défaut |

Chaque DDL met à jour `backend/src/main/resources/ai/schema-catalog.json`. La reprise d'ouverture (§12) est une **commande applicative** exécutée une fois à la bascule, pas une migration : elle lit l'ancien modèle et crée les soldes d'ouverture du nouveau.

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
| **1. Journée par agence et registre** | Modèle neuf : `finance_day` + garde de date close, `commercial_cash_day` et registre « à verser » écrit dans la transaction source, lecture du cockpit par port, port `CommercialCashDayPort` et **contrôle bloquant ajouté à la clôture des ventes**, `@PreAuthorize` à la place des noms de profil, dépréciation de `AccountingDay`, `DailyAccountancy`, `/cash-desks`, script de contrôle compteurs ↔ registre (`V090`–`V092`, dont le passage des montants en `BigDecimal`) | Ventes (fait) | **Avant janvier 2027** |
| **2. Guichet et versements** | Versements neufs (`finance_deposit` : agence, billetage structuré, Mobile Money, ventilation, reçu numéroté), annulation selon le délai de la permission, billetage avec images, écrans Journées, Fiche journée, Guichet, Versements (`V093`) | 1 | **Avant janvier 2027** |
| **3. Trésorerie et remises** | Comptes, mouvements, comptages ; remise des sessions de caisse ventes (événement Z) ; remise au gestionnaire par agence ; dépôts en banque ; opérations et dépôts d'agence dépréciés (`V094`, `V095`) | 2 | **Avant janvier 2027** (comptes, remises) ; banque : haute |
| **4. Arrêtés de caisse et clôture d'agence** | Livré : arrêté par caisse, arrêt d'office à la clôture des ventes, liste de contrôle, PDF (`V096`) | 1, 2, 3 | **Avant janvier 2027** |
| **5. Écarts, avoirs et dettes de caisse** | Livré : file des écarts, avoir unique, dette depuis l'écart décidé, ventes au comptant retirées du calcul (`V097`) | 2, 4 | Haute |
| **6. Dépenses** | Dépense enregistrée payée, photo du reçu au-delà du seuil, scan du bordereau, déduction à la remise, budgets indicatifs, réglage « compte dans les charges » (`V098`) — livré | 3 | Haute |
| **7. Clôture du mois, tableau de bord, navigation** | Livré : clôture mensuelle, rapprochement bancaire, rapport PDF et Excel, vue d'ensemble, anciennes routes redirigées (`V099`). Le rapport mensuel des commerciaux reste dans Pilotage | 4, 5, 6 | Moyenne |
| **8. Mobile** | Livré : journée locale (crédit et tontine), versements et écarts copiés, fin de journée signée, plus d'ouverture de caisse (`V100`, SQLite v45) | 2, 5 | Après les écrans web |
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
| Clôture des ventes bloquée par le nouveau contrôle | Motif de levée (comme les autres contrôles) ; lancement en mode « avertissement » la première semaine |
| Deux modèles en parallèle | Pas d'écriture double : l'ancien modèle est coupé et gelé le jour de la bascule ; la commande de reprise crée les ouvertures du nouveau (écarts non décidés, avoirs, soldes de trésorerie comptés, remises en attente) et produit un rapport de contrôle ancien ↔ nouveau signé par le GES |
| Plusieurs instances du backend | Plus de verrou Java : unicité en base (`finance_day`, idempotence du registre et des versements) |
| Ancien code laissé trop longtemps | `@Deprecated(forRemoval = true)` dès le remplacement ; lot 9 planifié dès la mise en production |

---

## 13. Réponses métier et évolutions

### 13.1 Réponses du 2026-12-01

| # | Question | Décision | Où dans le plan |
|---|---|---|---|
| 1 | Qui reçoit l'argent ? | Les **commerciaux et les caissiers** remettent au **secrétaire** ; le secrétaire remet au gestionnaire | §5.2, §5.5, §5.7 |
| 2 | Versement par Flooz / Mixx by Yas | **Oui**, référence de transaction obligatoire | §5.2 |
| 3 | Tolérance d'écart | **Aucune** : tout écart est décidé ; montants Finance migrés de `Double` vers `BigDecimal` | §4, §5.1, §5.3, §9.3 |
| 4 | Report d'un manquant | Jusqu'à **30 jours** | §5.3 |
| 5 | Surplus | **Avoir conservé**, imputé automatiquement sur les manquants ; en fin d'exercice, imputé sur les dettes ouvertes et **reste conservé** pour l'année suivante ; restitué seulement en **fin de contrat** du commercial | §5.4 |
| 6 | Remise au gestionnaire | Sur une **période choisie** (date de début – date de fin), raccourcis **semaine** (par défaut) et **mois** ; le gestionnaire peut déclarer et réceptionner en une étape quand l'argent lui est remis en main | §5.7 |
| 8 | Achats de marchandises | Hors charges de l'agence, **configurable** par type de dépense | §5.6 |
| 9 | Banque | **Oui** : plusieurs comptes possibles, bordereau scanné, rapprochement mensuel | §5.5, §5.9 |
| 10 | Ordre des clôtures | Les caisses peuvent être arrêtées une à une ; la **clôture d'agence est supérieure** : elle arrête celles qui restent et fait le total (point C) | §5.8 |
| 12 | Dettes de caisse | Dans **Finance** (dettes de marchandise dans Ventes) | §5.3, §8.1 |
| 13 | Rapport journalier | Cockpit dans Pilotage, partie argent dans Finance | §5.10 |
| 15 | Chef de recouvrement | Même circuit que le commercial | §5.1 |
| 16 | Délai d'annulation d'un versement | **3 jours** (secrétaire), **7 jours** (gestionnaire), **sans limite** (administrateur), portés par des permissions | §5.2, §6 |
| 17 | Plafond d'espèces au guichet | **Configurable**, illimité par défaut | §5.5 |
| 19 | Versements et écarts hors ligne sur le mobile | **Oui** | §10 |

| A | Nouveaux comptes et adhésions | **Même argent** dans la version à plusieurs souscriptions : une catégorie « adhésions » ; le solde de compte BUSINESS / EVENT pourra être séparé plus tard | §5.1, §13.3 |
| B | Dépenses | **Pas d'approbation** (la dépense est faite avant d'être enregistrée) ; photo du reçu au-delà d'un montant configurable ; budget mensuel **indicatif**, sans blocage ; le **secrétaire** paie avec l'espèce du guichet et les dépenses sont déduites à la remise au gestionnaire | §5.6, §5.7 |
| C | Arrêté et clôture d'agence | Les arrêtés de caisse coexistent avec la clôture d'agence, qui leur est **supérieure** : une caisse non arrêtée est arrêtée et totalisée par la clôture | §5.8 |
| D | Clôture du mois | Par le **gestionnaire**, au plus tard le **5** du mois suivant ; alerte si oubliée, rien n'est bloqué | §5.9 |
| E | Petite caisse | **Non** pour l'instant (évolution possible) | §5.5, §13.3 |

Retours sur les maquettes : billetage avec les images des billets et des pièces (§5.2) ; remise déclarée et reçue par le gestionnaire (§5.7) ; données limitées à l'agence pour les profils TERRAIN et à l'utilisateur pour le caissier (§6.1).

### 13.2 Points à confirmer

Aucun.

### 13.3 TODO — évolutions souhaitables (nice-to-have)

- **Petite caisse** (`PETITE_CAISSE`) : somme confiée à une personne pour les menues dépenses, réapprovisionnée sur justificatifs (point E).
- **Catégorie « solde de compte »** : séparer des adhésions l'argent ajouté par un client sur un compte BUSINESS ou EVENT, si le métier le demande (point A).
