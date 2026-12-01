---
name: Bilan et clôture d'exercice annuel
overview: Proposition de clôture de l'exercice de gestion d'ELYKIA (année civile, par agence puis consolidée) — préparation de décembre, inventaires du 31/12, période complémentaire, bilan de gestion et compte de résultat de gestion, report à nouveau des éléments ouverts vers l'année suivante, archivage en lecture seule des opérations soldées. Complète le plan Finance & Caisse (clôture du mois, avoirs restitués en fin d'exercice).
status: Proposition à valider. Aucun code applicatif. Questions métier au §15.
branch: migration/finance-redesign-maquettes
depends_on: .cursor/plans/finance_redesign.plan.md
---

# Bilan et clôture d'exercice annuel

> **Statut : proposition à valider.** Plan seulement, aucun code applicatif. S'appuie sur la refonte Finance & Caisse (`finance_redesign.plan.md` : journée d'agence, clôture du mois, trésorerie, écarts, avoirs) et sur l'existant des modules Ventes, Tontine, Stock et Stock commercial.
>
> **Ce qu'ELYKIA est, et n'est pas.** ELYKIA est un outil de **gestion** (ventes à crédit, tontine, stock, caisse). Il ne remplace pas la comptabilité générale SYSCOHADA tenue par l'expert-comptable. La clôture proposée ici produit un **bilan de gestion** fiable, figé et signé, et la **liasse d'export** dont le comptable a besoin pour ses états financiers. Les rubriques sont nommées en langage métier ; une correspondance facultative vers les comptes SYSCOHADA est prévue pour l'export (§6.5).
>
> **Règle de transition.** Comme pour les autres refontes : tout mécanisme remplacé est marqué `@Deprecated(forRemoval = true)` dès que son remplaçant existe, puis supprimé en bloc dans une itération de nettoyage.

## Sommaire

1. [Résumé](#1-résumé)
2. [Ce qui traverse l'année aujourd'hui](#2-ce-qui-traverse-lannée-aujourdhui)
3. [Problèmes relevés](#3-problèmes-relevés)
4. [Principes](#4-principes)
5. [Calendrier et étapes de la clôture](#5-calendrier-et-étapes-de-la-clôture)
6. [Le bilan de fin d'année](#6-le-bilan-de-fin-dannée)
7. [Report à nouveau : ce qui continue en N+1](#7-report-à-nouveau--ce-qui-continue-en-n1)
8. [Archivage des opérations soldées](#8-archivage-des-opérations-soldées)
9. [Rôles et droits](#9-rôles-et-droits)
10. [Écrans proposés](#10-écrans-proposés)
11. [Backend : modèle, API, migrations](#11-backend--modèle-api-migrations)
12. [Mobile et Espace Client](#12-mobile-et-espace-client)
13. [Premier exercice : 2026, l'année de la bascule](#13-premier-exercice--2026-lannée-de-la-bascule)
14. [Mise en œuvre par lots et risques](#14-mise-en-œuvre-par-lots-et-risques)
15. [Questions métier](#15-questions-métier)

---

## 1. Résumé

Chaque année civile devient un **exercice** (`fiscal_year`) qui passe par cinq états : **ouvert** → **en préparation** (décembre) → **en clôture** (période complémentaire, du 1er au 15 janvier) → **clos** (bilan figé et signé) → **archivé**.

La clôture produit, par agence puis pour l'entreprise :

- un **bilan de gestion au 31/12** : ce que l'entreprise possède (trésorerie, créances clients, stock, créances sur les commerciaux) et ce qu'elle doit (cotisations tontine non livrées, soldes des comptes clients, avoirs des commerciaux) ;
- un **compte de résultat de gestion** : marge sur ventes au coût FIFO, part société tontine, charges, pertes, provisions sur créances anciennes ;
- un **tableau de trésorerie** et une **balance âgée** des créances ;
- un **dossier de clôture** (PDF signé, exports Excel, empreinte SHA-256) remis au comptable et conservé dix ans (durée de conservation OHADA).

Les éléments encore ouverts au 31/12 ne sont **ni recopiés ni perdus** : ils continuent de vivre dans leurs documents d'origine, et la clôture enregistre une **ligne d'à-nouveau** par élément (montant au 31/12, référence), qui ouvre l'exercice suivant et sert de contrôle. Les opérations **soldées** de l'exercice clos passent en **archive** : lecture seule, absentes de la synchronisation mobile et des listes de travail, toujours consultables et exportables.

---

## 2. Ce qui traverse l'année aujourd'hui

| Élément | Module | Comportement actuel au 31/12 |
|---|---|---|
| Crédits clients (ventes à crédit) | `sale` | Le document continue ; le **bilan annuel option B** (`bilan_annuel_option_b`) calcule un « stock d'ouverture au 01/01 » à la volée, sans arrêté figé |
| Sessions tontine | `tontine` | Session `ANNUELLE-{année}` du 1er février au 30 novembre, livraisons en décembre ; sessions `EXTRA` (Pâques, vacances…) ; statuts `ACTIVE`, `ENDED`, `CLOSED` ; part société calculée par membre (`societyShare`) |
| Reliquat tontine d'un client | `tontine` | `TontineOrderBalance.refundableBalance` ; dépôt sur le compte client (`ClientAccountMovement`, `TONTINE_DELIVERY_DEPOSIT`) |
| Stock entrepôt | `inventory` | Couches FIFO à coût d'achat immuable, inventaires ; pas d'inventaire annuel obligatoire ni de valorisation figée au 31/12 |
| Stock confié aux commerciaux | `commercialstock` | Position continue FIFO ; arrêtés `commercial_stock_period_snapshot` par `MONTH`, `TONTINE_SESSION`, `CUSTOM` — pas d'arrêté annuel |
| Dettes des commerciaux | `sale` | `DebtType` : `MERCHANDISE`, `CASH_SHORTAGE`, `CASH_SURPLUS`, `INVENTORY_SHORTAGE` ; continuent sans date de bascule |
| Argent (versements, remises, trésorerie) | `finance` | Refonte en cours : modèle neuf au 1er janvier 2027, clôture du mois par agence, avoirs restitués en fin d'exercice (réponse 5) |
| Dépenses | `finance` | Par agence, `BigDecimal` ; rattachées à une remise (refonte Finance) |
| Numérotation des pièces | divers | Séries sans notion d'exercice selon les documents |
| Rapports annuels | `reporting` | Synthèse annuelle des commerciaux (cockpit), recalculée en direct : un chiffre de l'an passé peut changer si une opération ancienne est modifiée |

---

## 3. Problèmes relevés

| # | Problème | Conséquence |
|---|---|---|
| P1 | Aucun **arrêté annuel figé** : tous les bilans sont recalculés en direct | Le bilan 2026 lu en mars 2027 peut différer de celui lu en janvier ; aucun chiffre opposable |
| P2 | Rien n'empêche d'écrire sur l'année passée une fois les chiffres remis | Écarts entre ELYKIA et la comptabilité, sans trace |
| P3 | Les créances anciennes ne sont ni classées par ancienneté ni dépréciées | Le portefeuille crédit surévalue l'actif ; aucune décision de passage en perte |
| P4 | Les cotisations tontine non livrées à la fin de la session n'ont pas de sort défini au 31/12 | Dette envers les clients invisible au bilan ; risque de réclamation |
| P5 | Le stock n'a pas d'**inventaire du 31/12** ni de valeur de clôture figée (entrepôt et commerciaux) | Coût des ventes et marge annuels non arrêtés |
| P6 | Les tables d'opérations grossissent sans fin (collectes, journaux, mouvements) | Synchronisation mobile plus lourde, écrans plus lents, sauvegardes plus longues |
| P7 | Pas de **dossier de clôture** remis au comptable ni conservé | Dépendance à des exports manuels ; pas de preuve d'intégrité |
| P8 | Numérotation des pièces sans exercice | Rapprochement d'une pièce avec son année difficile |

---

## 4. Principes

1. **Un exercice = une année civile**, par agence puis consolidé. La clôture d'une agence n'attend pas les autres ; la clôture de l'entreprise attend toutes les agences.
2. **Arrêter, puis figer.** Le bilan est calculé **une fois**, contrôlé, signé, puis **stocké** (`fiscal_year_balance_line`). Plus aucun recalcul ne le modifie.
3. **Ne rien recopier, tout tracer.** Un crédit, une dette, un membre tontine non livré restent dans **leur document** ; la clôture enregistre une **ligne d'à-nouveau** (montant au 31/12, référence). Ouverture N+1 = somme des à-nouveaux ; tout écart entre les à-nouveaux et la réalité du 1er janvier est un signal d'anomalie.
4. **Un exercice clos refuse toute écriture.** Une correction découverte après la clôture est passée **dans l'exercice ouvert**, datée du jour, avec référence à la pièce d'origine (« correction sur exercice antérieur »). Réouverture exceptionnelle : super-administrateur, motif, avant archivage seulement.
5. **Période complémentaire courte.** Du 1er au 15 janvier (paramétrable), seules les **écritures d'inventaire** datées du 31/12 sont permises (écarts d'inventaire, provisions, passages en perte, restitution des avoirs). Les opérations courantes de janvier vivent dans N+1 dès le 1er janvier.
6. **Prudence.** Les créances anciennes sont **provisionnées** selon une grille par ancienneté ; un passage en perte est une décision nominative, jamais automatique. Un recouvrement ultérieur d'une créance passée en perte est un produit de l'année où il arrive.
7. **Archiver n'est pas supprimer.** L'archive est en lecture seule, consultable, exportable et conservée **dix ans**. Rien n'est effacé.
8. **Montants exacts** (`BigDecimal`, `numeric(19,2)`) et **périmètre** par agence (TERRAIN : son agence ; GLOBAL : sélecteur et consolidé), comme dans la refonte Finance.

---

## 5. Calendrier et étapes de la clôture

```mermaid
flowchart LR
  A[Ouvert<br/>janv.–nov.] --> B[En préparation<br/>1er–31 déc.]
  B --> C[Inventaires du 31/12<br/>clôture de décembre]
  C --> D[En clôture<br/>1er–15 janv. N+1<br/>écritures d'inventaire]
  D --> E[Clos<br/>bilan figé, signé]
  E --> F[Archivé<br/>après validation du comptable]
```

### 5.1 Préparation (1er au 31 décembre)

Ouverte automatiquement le 1er décembre. Le tableau de bord de clôture (maquette `Y1`) suit, par agence, une **liste de préparation** :

| Fonctionnalité | Point à traiter avant le 31/12 | Bloquant |
|---|---|---|
| Tontine | Session `ANNUELLE-N` terminée (30/11) ; livraisons faites ; membres non livrés listés avec leur sort (§7.3) ; part société validée (`societyShareStatus` revu) | Oui pour la décision de sort ; non pour la livraison elle-même |
| Crédits | Revue des crédits sans paiement depuis plus de 90 jours ; propositions de provision et de passage en perte préparées | Non |
| Commerciaux | Dettes de caisse et de marchandise relues ; écarts « à décider » décidés ou reportés (le report de 30 jours peut traverser l'année, §7) | Non |
| Avoirs | Restitution de fin d'exercice (réponse 5) préparée : imputation d'abord sur les dettes ouvertes du commercial, puis restitution du reste | Oui |
| Remises | Remise au gestionnaire couvrant décembre créée ; remises de sessions de caisse reçues | Oui au 31/12 |
| Banque | Relevés de décembre demandés | Non |
| Commandes | Commandes en ligne et demandes de stock en attente relues | Non |
| Stock | Inventaire du 31/12 planifié (entrepôt et commerciaux), équipes désignées | Oui |

### 5.2 Le 31 décembre

1. Clôture d'agence du 31/12 (ventes et caisses, plan Finance §5.8).
2. **Inventaire physique** de l'entrepôt et du stock confié à chaque commercial (module Stock, inventaire de type `ANNUAL`), comptage du coffre et du guichet.
3. **Arrêté annuel** du stock commercial : nouveau grain `YEAR` dans `commercial_stock_period_snapshot`.

### 5.3 Clôture du mois de décembre

Clôture du mois habituelle (plan Finance §5.9), au plus tard le 5 janvier ; elle est un prérequis de la clôture annuelle.

### 5.4 Période complémentaire (1er au 15 janvier N+1)

Seules ces **écritures d'inventaire**, datées du 31/12, sont permises sur l'exercice N :

- écarts d'inventaire de stock (entrepôt, commerciaux) décidés : perte accordée, dette du commercial (`INVENTORY_SHORTAGE`), correction ;
- **provisions** pour créances douteuses (grille §6.3) ;
- **passages en perte** de créances irrécouvrables (décision nominative) ;
- **restitution ou imputation des avoirs** de fin d'exercice ;
- rapprochement bancaire au 31/12 ;
- sort des cotisations tontine non livrées (§7.3).

### 5.5 Clôture de l'exercice

- **Par agence** (gestionnaire, `ROLE_YEAR_CLOSE_AGENCY`) : liste de contrôle complète (§5.1 à §5.4 faits, les 12 clôtures de mois faites), aperçu du bilan, signature. L'agence passe à `CLOSED` pour N.
- **Entreprise** (administrateur, `ROLE_YEAR_CLOSE`) : toutes les agences closes ; bilan consolidé, signature, génération du **dossier de clôture** (§6.6). L'exercice passe à `CLOSED`.
- **Effet** : toute écriture datée de N est refusée (garde unique `FiscalYearGuard.ensureWritable(agencyId, date)`, appelée par les gardes de journée et de mois existantes).

### 5.6 Archivage

Après **validation du comptable** (case « dossier reçu et validé », date, nom), ou au plus tard le 31 mars N+1 : l'administrateur lance l'archivage (§8). L'exercice passe à `ARCHIVED` ; la réouverture n'est plus possible.

---

## 6. Le bilan de fin d'année

### 6.1 Bilan de gestion au 31/12 (par agence et consolidé)

| Ce que l'entreprise possède (actif) | Source | Ce que l'entreprise doit (passif) | Source |
|---|---|---|---|
| **Trésorerie** : guichet, coffre, banques, Flooz, Mixx by Yas (soldes **comptés** au 31/12, rapprochés) | `treasury_account_closure` | **Cotisations tontine non livrées** : contributions disponibles des membres non livrés, nettes de la part société | `TontineMember.availableContribution` |
| **Créances clients** : reste dû des crédits, brut | `credit` (reste au 31/12) | **Soldes des comptes clients** : reliquats tontine déposés, soldes BUSINESS / EVENT | `ClientAccountMovement`, soldes de compte |
| − **Provisions** sur créances douteuses | §6.3 | **Avoirs des commerciaux** non restitués | `commercial_credit_balance` |
| **Stock entrepôt** valorisé au coût FIFO, après inventaire | couches FIFO | **Acomptes reçus** sur commandes non livrées | commandes |
| **Stock confié aux commerciaux** au coût FIFO, après inventaire | `commercial_stock_period_snapshot` `YEAR` | **Fonds propres de gestion** = actif − passif (solde) | calculé |
| **Créances sur les commerciaux** : dettes de caisse et de marchandise ouvertes | `DebtDocument`, `cash_gap` | | |
| **Argent en transit** : remises de sessions et remises au gestionnaire non reçues au 31/12 | `finance_*_remittance` | | |

### 6.2 Compte de résultat de gestion (de janvier à décembre)

| Produits | Charges |
|---|---|
| Ventes à crédit (montant des crédits ouverts) et ventes comptant (caisse et terrain) | **Coût des marchandises vendues** au coût FIFO (ventes crédit, comptant, livraisons tontine) |
| **Part société** de la tontine (sessions closes dans l'exercice) | **Dépenses** de l'agence par type (charges seulement, hors achats de marchandises) |
| Adhésions et frais facturés | **Pertes accordées** : écarts de caisse, écarts d'inventaire passés en perte |
| Recouvrements de créances déjà passées en perte | **Dotations aux provisions** sur créances (§6.3) et créances passées en perte |
| Reprises de provisions (créance recouvrée) | Frais de retrait Mobile Money |

**Marge brute** = ventes − coût FIFO ; **résultat de gestion** = produits − charges. La présentation distingue ventes **facturées** (crédits ouverts) et argent **encaissé** (recouvrements), deux chiffres que le métier suit déjà.

### 6.3 Balance âgée et provisions sur créances

Les crédits ouverts au 31/12 sont classés par **ancienneté du dernier paiement** : 0–30 j, 31–90 j, 91–180 j, 181–365 j, plus d'un an. Grille de provision proposée (paramétrable, à confirmer, §15) :

| Ancienneté | Provision proposée |
|---|---|
| ≤ 90 jours | 0 % |
| 91 à 180 jours | 25 % |
| 181 à 365 jours | 50 % |
| Plus d'un an | 100 %, avec proposition de passage en perte |

Le gestionnaire revoit les propositions crédit par crédit (client décédé, parti, litige, plan de paiement) ; l'administrateur décide les **passages en perte**. Un crédit passé en perte reste dû et **reste recouvrable** : un paiement ultérieur est enregistré normalement et compté en produit de l'année du paiement. Une provision est **reprise** l'année suivante si la créance est payée.

### 6.4 Tableaux d'analyse joints

- **Tableau de trésorerie** : solde d'ouverture, entrées, sorties, solde de clôture, par compte et par nature de mouvement (journal de trésorerie du plan Finance).
- **Mouvement du stock** : valeur d'ouverture + entrées (réceptions) − sorties (ventes, livraisons tontine, pertes) ± écarts d'inventaire = valeur de clôture, entrepôt et commerciaux.
- **Portefeuille crédit par commercial** : reprise du bilan annuel option B (stock d'ouverture, ouvertures, créances reçues et cédées, versements, reste), désormais **figé**.
- **Tontine par session** : membres, cotisations, part société, livraisons, reliquats, non livrés.
- **Charges par type** et par mois, comparées au budget indicatif.
- **Indicateurs de l'année** : taux de recouvrement, taux de versement, écarts de caisse, rotation du stock, panier moyen ; comparaison N / N−1.

### 6.5 Correspondance comptable (facultative)

Chaque rubrique porte un code de rubrique (`CASH_SAFE`, `RECEIVABLE_CREDIT`, `PROVISION_RECEIVABLE`, `STOCK_WAREHOUSE`, `TONTINE_DUE_TO_CLIENTS`, `SALES_CREDIT`, `COST_OF_GOODS_SOLD`, `SOCIETY_SHARE`…). Une table de correspondance, renseignée avec le comptable, associe chaque rubrique à un compte SYSCOHADA (par exemple stock de marchandises 31, clients 411, dépréciations 491, banques 52, caisse 57, ventes de marchandises 701, achats 601). L'export produit alors une **balance de gestion** directement exploitable par le comptable. Sans correspondance, l'export reste par rubrique.

### 6.6 Dossier de clôture

Généré à la clôture de l'entreprise, stocké avec son **empreinte SHA-256** :

- PDF « Bilan et résultat de gestion N » (consolidé et par agence), signé (nom, date, heure de chaque signataire) ;
- Excel : bilan, résultat, balance âgée, mouvement du stock, trésorerie, à-nouveaux, tontine par session, charges ;
- Export de la balance de gestion (CSV) selon la correspondance §6.5 ;
- Procès-verbaux des inventaires du 31/12 et des décisions (provisions, pertes, sort des cotisations tontine).

---

## 7. Report à nouveau : ce qui continue en N+1

### 7.1 Règle générale

Pour chaque élément ouvert au 31/12, la clôture écrit une ligne `fiscal_year_carry_forward` : type, agence, référence du document, tiers (client, commercial), montant au 31/12. L'élément lui-même **continue dans son document**, sans copie ni renumérotation. Le contrôle d'ouverture du 1er janvier compare, par type, la somme des à-nouveaux à la réalité ; un écart bloque la clôture définitive.

### 7.2 Ce qui est reporté, et comment

| Élément ouvert au 31/12 | Ce qui continue en N+1 | Ce qui est figé dans N |
|---|---|---|
| **Crédit non soldé** | Le même crédit, ses échéances et ses paiements ; le reste au 31/12 devient le **stock d'ouverture** du portefeuille du commercial (bilan option B, désormais figé) | Ventes, paiements et provisions de N |
| **Crédit passé en perte** | Reste dû, recouvrable ; suivi dans une liste « créances passées en perte » | La perte de N |
| **Membre tontine non livré** | Selon la décision §7.3 : livraison reportée avec date limite, ou dépôt du reliquat sur le compte client | Cotisations et part société de N |
| **Session tontine `EXTRA` à cheval** | La session continue ; ses cotisations de N restent dans N, celles de N+1 dans N+1 | Cotisations de N |
| **Solde de compte client** | Le même compte, solde d'ouverture = solde au 31/12 | — |
| **Dette d'un commercial** (caisse, marchandise, inventaire) | La même dette, son échéancier et ses retenues | Constitution de la dette dans N |
| **Écart de caisse reporté** (≤ 30 jours) | Le report court au-delà du 31/12 jusqu'à sa date limite | L'écart, compté dans N |
| **Avoir d'un commercial** | Rien : restitué ou imputé en fin d'exercice (réponse 5) ; seul un avoir dont la restitution est en cours est reporté | Restitution ou imputation |
| **Stock entrepôt** | Les couches FIFO restantes, avec leur coût d'origine | Valeur au 31/12 après inventaire |
| **Stock confié aux commerciaux** | La position continue ; ouverture N+1 = clôture de l'arrêté `YEAR` | Arrêté annuel |
| **Trésorerie** | Soldes comptés au 31/12 = mouvements d'ouverture du 1er janvier | Soldes de clôture |
| **Remise ou remise de session non reçue** | Réception en janvier ; argent en transit au bilan de N | — |
| **Commande en ligne, demande de stock en attente** | La même demande | Acomptes éventuels au passif |

### 7.3 Cotisations tontine non livrées (proposition, à confirmer)

À la fin de la période de livraison de la session annuelle (proposée : 31 janvier N+1, paramétrable) :

1. le membre est **livré** normalement s'il se présente avant la date limite ;
2. sinon, son **reliquat net** (cotisations disponibles − part société) est **déposé sur son compte client** (`ClientAccountMovement`), utilisable pour une prochaine adhésion, une commande ou un remboursement ;
3. aucune cotisation n'est jamais acquise à l'entreprise au-delà de la part société sans décision nominative.

Au bilan de N, ces montants figurent au passif « cotisations tontine non livrées » ; ils deviennent « soldes des comptes clients » une fois déposés.

### 7.4 Numérotation des pièces

Les séries portent l'**année de l'exercice** et repartent à 1 chaque 1er janvier, par agence : `VER-2027-LC-000001`, `DEP-2027-LC-000001`, `RG-2027-LC-0001`. Les anciennes séries restent valides pour les pièces déjà émises.

---

## 8. Archivage des opérations soldées

### 8.1 Ce qui est archivé

Une opération est **archivable** quand son exercice est clos **et** qu'elle est soldée :

| Fonctionnalité | Archivé | Reste actif |
|---|---|---|
| Crédits | Crédits soldés ou annulés dont le dernier mouvement date de N ou avant | Crédits ouverts, passés en perte non soldés |
| Tontine | Sessions `CLOSED` de N, leurs membres livrés ou dont le reliquat est déposé, collectes, livraisons | Sessions en cours, membres en attente de livraison |
| Finance | Versements, remises, mouvements, comptages, dépenses, écarts décidés de N | Dettes ouvertes, reports en cours |
| Stock | Mouvements, réceptions, inventaires de N ; couches FIFO épuisées | Couches FIFO restantes, positions |
| Ventes comptant | Sessions de caisse et tickets de N | — |
| Journaux et audits | Journaux d'opérations de N | — |

### 8.2 Comment

- **Lecture seule garantie par la base** : chaque table d'opérations porte `fiscal_year` ; un déclencheur refuse tout `UPDATE` / `DELETE` sur une ligne d'un exercice `CLOSED` ou `ARCHIVED` (en plus de la garde applicative).
- **Partitionnement par année** (PostgreSQL, partitions déclaratives) des grandes tables d'opérations : collectes tontine, registre « à verser », mouvements de trésorerie, mouvements de stock, journaux. Les partitions archivées peuvent être placées sur un espace de stockage moins coûteux ; les requêtes courantes ne lisent que la partition de l'année.
- **Hors des listes de travail** : les écrans de travail et les recherches par défaut excluent l'archive ; un filtre « inclure les exercices archivés » la rend visible, en lecture seule, avec un bandeau « Exercice 2027 archivé ».
- **Dossier d'archive** : le dossier de clôture (§6.6) et un export complet des opérations de l'exercice (CSV par table, manifeste et empreintes) sont déposés sur le stockage objet (Contabo), avec une durée de conservation de **dix ans**.
- **Sauvegardes** : une sauvegarde complète de la base est faite juste avant l'archivage et conservée avec le dossier.
- **Pas de suppression** pendant la durée de conservation ; une éventuelle purge au-delà de dix ans est une décision séparée.

---

## 9. Rôles et droits

| Action | SEC | GES | ADM | SUPER_ADMIN |
|---|---|---|---|---|
| Voir le tableau de bord de clôture de son agence | ✓ | ✓ | ✓ | ✓ |
| Préparer : listes, inventaires, revues | ✓ (inventaire) | ✓ | ✓ | |
| Proposer des provisions | | ✓ | ✓ | |
| Passer une créance en perte | | | ✓ | |
| Décider le sort des cotisations tontine non livrées | | ✓ | ✓ | |
| Clôturer l'exercice d'une agence (`ROLE_YEAR_CLOSE_AGENCY`) | | ✓ | ✓ | |
| Clôturer l'exercice de l'entreprise (`ROLE_YEAR_CLOSE`) | | | ✓ | |
| Enregistrer la validation du comptable, lancer l'archivage (`ROLE_YEAR_ARCHIVE`) | | | ✓ | |
| Rouvrir un exercice clos non archivé (`ROLE_YEAR_REOPEN`, motif) | | | | ✓ |

Droits par **permission** `ROLE_*`, jamais par nom de profil. Le secrétaire et les profils TERRAIN ne voient que leur agence ; le gestionnaire et l'administrateur choisissent l'agence ou le consolidé.

---

## 10. Écrans proposés

Dans le module **Finance & Caisse**, rubrique « Exercice ». Maquettes à produire après validation de ce plan (`docs/maquettes/exercice/`, même charte que `finance/`).

| Maquette | Écran | Contenu |
|---|---|---|
| `Y1` | Clôture de l'exercice | État de l'exercice et calendrier ; par agence, avancement de la liste de préparation et de clôture ; points bloquants ; actions selon le rôle |
| `Y2` | Inventaires du 31/12 | Entrepôt et commerciaux : avancement, écarts, décisions |
| `Y3` | Balance âgée et provisions | Crédits par ancienneté, provision proposée, revue ligne à ligne, passages en perte |
| `Y4` | Tontine : fin de session | Membres non livrés, reliquats, date limite, dépôt sur compte client |
| `Y5` | Avoirs et dettes des commerciaux | Restitution ou imputation des avoirs, dettes reportées |
| `Y6` | Bilan et résultat de gestion | Bilan, compte de résultat, comparaison N−1, détail par rubrique jusqu'au document |
| `Y7` | À-nouveaux et ouverture N+1 | Lignes reportées par type, contrôle d'ouverture, écarts |
| `Y8` | Dossier et archivage | Signatures, dossier de clôture (téléchargement, empreinte), validation du comptable, archivage |
| `Y9` | Paramètres de l'exercice | Grille de provisions, période complémentaire, date limite tontine, correspondance comptable |

---

## 11. Backend : modèle, API, migrations

### 11.1 Modèle (nouveau, module `finance`, sous-paquet `finance.fiscalyear`)

| Table | Contenu |
|---|---|
| `fiscal_year` | Année, statut (`OPEN`, `PREPARING`, `CLOSING`, `CLOSED`, `ARCHIVED`), dates de période complémentaire, clôture, validation du comptable, archivage, auteurs |
| `fiscal_year_agency_closure` | Agence, année, statut, liste de contrôle (JSON typé), signature |
| `fiscal_year_balance_line` | Année, agence (ou consolidé), état (`BALANCE_SHEET`, `INCOME_STATEMENT`), rubrique, montant, montant N−1 |
| `fiscal_year_carry_forward` | Année, agence, type, référence source, tiers, montant au 31/12, contrôle d'ouverture |
| `receivable_provision` | Crédit, année, ancienneté, taux, montant, statut (proposée, validée, reprise), auteur |
| `receivable_write_off` | Crédit, montant, motif, décideur, date |
| `fiscal_year_closing_bundle` | Année, fichier, empreinte SHA-256, emplacement de stockage, date |
| `accounting_rubric_mapping` | Rubrique, compte SYSCOHADA, libellé |

Les autres modules exposent leurs montants au 31/12 par des **ports** (`finance.api.YearEndSnapshotPort` implémenté par `sale`, `tontine`, `inventory`, `commercialstock`, `finance`) ; la clôture n'accède jamais à leurs tables.

### 11.2 API (`/api/v2/finance/fiscal-years`)

`GET /{year}` (état, contrôles par agence) · `POST /{year}/agencies/{agencyId}/close` · `POST /{year}/close` · `GET /{year}/balance?agencyId=` · `GET /{year}/carry-forwards` (paginé) · `GET /{year}/receivables/aging` (paginé) · `POST /{year}/provisions` · `POST /receivables/{id}/write-off` · `POST /{year}/accountant-validation` · `POST /{year}/archive` · `POST /{year}/reopen` · `GET /{year}/bundle`.

### 11.3 Migrations proposées

À numéroter après la refonte Finance (`V090`–`V098`) : `V099__fiscal_year.sql` (exercice, clôtures d'agence, bilan, à-nouveaux, dossier), `V100__receivable_provisions.sql`, `V101__fiscal_year_column_and_guards.sql` (colonne `fiscal_year` et déclencheurs de lecture seule sur les tables d'opérations), `V102__yearly_partitions.sql` (partitionnement des grandes tables, par étapes), `V103__document_numbering_per_year.sql`, ajout de `YEAR` à `SnapshotPeriodGrain`. Chaque DDL met à jour `schema-catalog.json`.

---

## 12. Mobile et Espace Client

- **Mobile (local-first)** : la synchronisation ne descend plus que l'exercice ouvert et les éléments reportés (crédits ouverts, membres non livrés, dettes) ; la base SQLite du téléphone s'allège chaque janvier. Une opération faite hors ligne et datée d'un exercice clos est refusée à la synchronisation avec un message clair et reprise datée du jour.
- **Espace Client** : le client garde l'historique de ses crédits et de ses tontines archivés, en lecture seule ; ses soldes d'ouverture apparaissent au 1er janvier.

---

## 13. Premier exercice : 2026, l'année de la bascule

L'exercice 2026 est tenu dans l'**ancien modèle** Finance, et la bascule vers le nouveau a lieu le 1er janvier 2027. Proposition :

- **Clôture 2026 simplifiée** : arrêté du 31/12/2026 calculé depuis l'ancien modèle (bilan option B, stock FIFO, tontine, dettes), inventaires du 31/12, trésorerie comptée ; pas de provisions la première année si le métier le préfère (§15).
- Ces arrêtés **sont** la reprise d'ouverture du plan Finance : les à-nouveaux 2026 deviennent les soldes d'ouverture 2027 du nouveau modèle.
- **Exercices antérieurs** (2025 et avant) : pas de clôture rétroactive ; ils sont marqués `ARCHIVED` sans bilan figé, consultables comme aujourd'hui.
- Clôture complète, avec provisions et archivage, à partir de l'exercice 2027.

---

## 14. Mise en œuvre par lots et risques

| Lot | Contenu | Dépend de |
|---|---|---|
| **1. Exercice et garde** | `fiscal_year`, états, garde `ensureWritable`, période complémentaire, numérotation par année | Finance lots 1 et 7 |
| **2. Arrêtés du 31/12** | Ports `YearEndSnapshotPort` par module, arrêté `YEAR` du stock commercial, inventaire annuel | 1 |
| **3. Créances** | Balance âgée, provisions, passages en perte, reprises | 1 |
| **4. Tontine fin de session** | Sort des non livrés, dépôt sur compte client, date limite | 1 |
| **5. Bilan, résultat, dossier** | Calcul figé, signatures, PDF et Excel, correspondance comptable | 2, 3, 4 |
| **6. À-nouveaux et ouverture** | Lignes reportées, contrôle d'ouverture | 5 |
| **7. Archivage** | Colonne `fiscal_year`, déclencheurs, partitions, dossier d'archive, filtres d'écran, synchronisation mobile allégée | 6 |

| Risque | Parade |
|---|---|
| Calcul du bilan trop long sur de gros volumes | Calcul par agence en tâche de fond, résultat stocké, aperçu progressif |
| Écritures tardives après le 31/12 | Garde par exercice ; correction sur exercice antérieur dans l'exercice ouvert |
| Partitionnement d'une table déjà volumineuse | Migration par étapes, hors heures de travail, contrôle des comptes de lignes avant / après |
| Désaccord ELYKIA / comptable | Dossier signé et empreinte ; balance de gestion exportée ; validation du comptable avant archivage |
| Oubli d'un élément reporté | Contrôle d'ouverture par type (à-nouveaux ↔ réalité du 1er janvier) bloquant |

---

## 15. Questions métier

| # | Question | Proposition |
|---|---|---|
| 1 | L'exercice est-il bien l'**année civile** (1er janvier – 31 décembre) ? | Oui |
| 2 | Qui signe le bilan : le gestionnaire par agence puis l'administrateur pour l'entreprise ? Le comptable doit-il valider avant l'archivage ? | Oui, validation du comptable avant archivage, au plus tard le 31 mars |
| 3 | Durée de la **période complémentaire** (écritures d'inventaire datées du 31/12) ? | Du 1er au 15 janvier |
| 4 | **Grille de provisions** des créances (§6.3) : la retenir, la modifier, ou ne pas provisionner la première année ? | Grille proposée, à partir de 2027 |
| 5 | Qui décide un **passage en perte**, et à partir de quelle ancienneté peut-on le proposer ? | L'administrateur, à partir d'un an sans paiement |
| 6 | **Cotisations tontine non livrées** : date limite de livraison de la session annuelle, puis dépôt du reliquat sur le compte client (§7.3) ? | 31 janvier, puis dépôt sur le compte client |
| 7 | La **part société** des membres non livrés est-elle acquise à l'entreprise au 31/12, ou seulement à la livraison ? | Acquise à la fin de la session, comme aujourd'hui |
| 8 | **Inventaire physique** du 31/12 obligatoire pour l'entrepôt **et** pour chaque commercial ? | Oui, les deux |
| 9 | **Avoirs** de fin d'exercice : imputer d'abord sur les dettes ouvertes du commercial, puis restituer le reste ? | Oui |
| 10 | **Numérotation** des pièces repartant à 1 chaque année, avec l'année et l'agence dans le numéro ? | Oui |
| 11 | Souhaitez-vous la **correspondance SYSCOHADA** (§6.5), à renseigner avec votre comptable ? | Oui, facultative |
| 12 | **Conservation** de l'archive : dix ans sur le stockage objet, sans purge ? | Oui |
