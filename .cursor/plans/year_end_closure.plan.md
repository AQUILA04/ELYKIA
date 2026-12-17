---
name: Bilan et clôture d'exercice annuel
overview: Clôture de l'exercice de gestion d'ELYKIA (année civile, agences puis entreprise) — préparation de décembre, inventaires du dernier jour ouvré, période complémentaire, bilan et résultat de gestion, comptabilité en partie double et états SYSCOHADA produits par ELYKIA (pas de comptable aujourd'hui), report à nouveau des éléments ouverts vers l'année suivante, archivage des opérations soldées dans des tables d'archive. Complète le plan Finance & Caisse.
status: Réponses métier du 2026-12-01 intégrées (§15), questions A à C comprises. Aucun point ouvert. Aucun code applicatif.
branch: migration/finance-redesign-maquettes
depends_on: .cursor/plans/finance_redesign.plan.md
---

# Bilan et clôture d'exercice annuel

> **Statut : réponses métier du 2026-12-01 intégrées.** Plan seulement, aucun code applicatif. S'appuie sur la refonte Finance & Caisse (`finance_redesign.plan.md` : journée d'agence, clôture du mois, trésorerie, écarts, avoirs) et sur l'existant des modules Ventes, Tontine, Stock et Stock commercial.
>
> **ELYKIA tient lieu de comptable.** L'entreprise n'a pas de comptable aujourd'hui. ELYKIA doit donc produire lui-même ce qu'un comptable produirait : un **journal en partie double** alimenté automatiquement par les opérations, le grand livre, la balance, puis le **bilan**, le **compte de résultat** et le **tableau des flux de trésorerie** au format SYSCOHADA (§6.5). Une étape de **validation par un comptable** est prévue mais **désactivée par défaut** ; elle sera activée le jour où l'entreprise aura un comptable.
>
> **Qui décide.** Le **gestionnaire** gère l'**entreprise** (toutes les agences) et prend **toutes les décisions financières** de la clôture. Il peut **déléguer au secrétaire** la préparation et la clôture d'une agence. L'**administrateur** est un superviseur technique : il a les mêmes accès que le gestionnaire pour lui venir en appui, sans décision qui lui soit réservée.
>
> **Règle de transition.** Comme pour les autres refontes : tout mécanisme remplacé est marqué `@Deprecated(forRemoval = true)` dès que son remplaçant existe, puis supprimé en bloc dans une itération de nettoyage.

> **Décision du 2026-12-17** : la version n'est pas déployée avant la fin 2026. La clôture 2026 (§13) est abandonnée ; le premier exercice est 2027. Écrans codés directement sur le design system, sans maquettes. Lot 1 livré sur `feat/fiscal-year-closure` (hors numérotation annuelle). Fin du lot 1 sur `feat/fiscal-year-lot1-garde` (garde ventes, tontine, stock ; numérotation). Déploiement au plus tard le 15 janvier 2027, reprise de l'activité après le 20.

## Sommaire

1. [Résumé](#1-résumé)
2. [Ce qui traverse l'année aujourd'hui](#2-ce-qui-traverse-lannée-aujourdhui)
3. [Problèmes relevés](#3-problèmes-relevés)
4. [Principes](#4-principes)
5. [Calendrier et étapes de la clôture](#5-calendrier-et-étapes-de-la-clôture)
6. [Le bilan de fin d'année et la comptabilité](#6-le-bilan-de-fin-dannée-et-la-comptabilité)
7. [Report à nouveau : ce qui continue en N+1](#7-report-à-nouveau--ce-qui-continue-en-n1)
8. [Archivage : tables d'archive](#8-archivage--tables-darchive)
9. [Rôles et droits](#9-rôles-et-droits)
10. [Écrans proposés](#10-écrans-proposés)
11. [Backend : modèle, API, migrations](#11-backend--modèle-api-migrations)
12. [Mobile et Espace Client](#12-mobile-et-espace-client)
13. [Premier exercice : 2026, l'année de la bascule](#13-premier-exercice--2026-lannée-de-la-bascule)
14. [Mise en œuvre par lots et risques](#14-mise-en-œuvre-par-lots-et-risques)
15. [Réponses métier et questions](#15-réponses-métier-et-questions)

---

## 1. Résumé

Chaque année civile devient un **exercice** (`fiscal_year`) qui passe par cinq états : **ouvert** → **en préparation** (décembre) → **en clôture** (période complémentaire, du 1er au 15 janvier) → **clos** (bilan figé et signé par le gestionnaire) → **archivé**.

La clôture produit, par agence puis pour l'entreprise :

- un **bilan de gestion au 31/12** : ce que l'entreprise possède (trésorerie, créances clients, stock, créances sur les commerciaux) et ce qu'elle doit (cotisations tontine non livrées, soldes des comptes clients, avoirs des commerciaux) ;
- un **compte de résultat** : marge sur ventes au coût FIFO, part société tontine, charges, pertes, provisions sur créances anciennes ;
- la **comptabilité de l'exercice** : journal en partie double, grand livre, balance et états SYSCOHADA, produits par ELYKIA ;
- un **dossier de clôture** (PDF signé, exports Excel, empreinte SHA-256) conservé dix ans sur votre Google Drive, par le même mécanisme `rclone` que les sauvegardes de la base (§8.4).

Les **inventaires** se font le **dernier jour ouvré** de l'année (lundi au samedi). Les éléments encore ouverts au 31/12 continuent dans leurs documents d'origine ; la clôture enregistre une **ligne d'à-nouveau** par élément, qui ouvre l'exercice suivant et sert de contrôle. Les opérations **soldées** de l'exercice clos sont **basculées dans des tables d'archive**, pour que les tables de travail restent légères (§8).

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
| Argent (versements, remises, trésorerie) | `finance` | Refonte en cours : modèle neuf au 1er janvier 2027, clôture du mois par agence, avoirs des commerciaux |
| Dépenses | `finance` | Par agence, `BigDecimal` ; rattachées à une remise (refonte Finance) |
| Comptabilité | — | Aucune : ni journal, ni plan de comptes, ni état SYSCOHADA |
| Numérotation des pièces | divers | Séries sans notion d'exercice selon les documents |
| Rapports annuels | `reporting` | Synthèse annuelle des commerciaux (cockpit), recalculée en direct : un chiffre de l'an passé peut changer si une opération ancienne est modifiée |

---

## 3. Problèmes relevés

| # | Problème | Conséquence |
|---|---|---|
| P1 | Aucun **arrêté annuel figé** : tous les bilans sont recalculés en direct | Le bilan 2026 lu en mars 2027 peut différer de celui lu en janvier ; aucun chiffre opposable |
| P2 | Rien n'empêche d'écrire sur l'année passée une fois les chiffres arrêtés | Chiffres qui bougent après coup, sans trace |
| P3 | Les créances anciennes ne sont ni classées par ancienneté ni dépréciées | Le portefeuille crédit surévalue l'actif ; aucune décision de passage en perte |
| P4 | Les cotisations tontine non livrées à la fin de la session n'ont pas de sort défini au 31/12 | Dette envers les clients invisible au bilan ; risque de réclamation |
| P5 | Le stock n'a pas d'**inventaire de fin d'année** ni de valeur de clôture figée (entrepôt et commerciaux) | Coût des ventes et marge annuels non arrêtés |
| P6 | **Pas de comptable et pas de comptabilité** | Aucun état financier présentable (banque, administration fiscale, associés) |
| P7 | Les tables d'opérations grossissent sans fin (collectes, journaux, mouvements) | Synchronisation mobile plus lourde, écrans plus lents, sauvegardes plus longues |
| P8 | Pas de **dossier de clôture** conservé | Pas de preuve d'intégrité des chiffres d'une année |
| P9 | Numérotation des pièces sans exercice | Rapprochement d'une pièce avec son année difficile |

---

## 4. Principes

1. **Un exercice = une année civile**, par agence puis pour l'entreprise. La clôture d'une agence n'attend pas les autres ; celle de l'entreprise attend toutes les agences.
2. **Arrêter, puis figer.** Le bilan est calculé **une fois**, contrôlé, signé, puis **stocké**. Plus aucun recalcul ne le modifie.
3. **Ne rien recopier, tout tracer.** Un crédit, une dette, un membre tontine non livré restent dans **leur document** ; la clôture enregistre une **ligne d'à-nouveau** (montant au 31/12, référence). Ouverture N+1 = somme des à-nouveaux ; tout écart entre les à-nouveaux et la réalité du 1er janvier est une anomalie.
4. **Un exercice clos refuse toute écriture.** Une correction découverte après la clôture est passée **dans l'exercice ouvert**, datée du jour, avec référence à la pièce d'origine (« correction sur exercice antérieur »). Réouverture exceptionnelle par le gestionnaire, avec motif, avant l'archivage seulement.
5. **Période complémentaire du 1er au 15 janvier.** Seules les **écritures d'inventaire** datées du 31/12 sont permises (écarts d'inventaire, provisions, passages en perte, imputation des avoirs). Les opérations courantes de janvier vivent dans N+1 dès le 1er janvier.
6. **Dernier jour ouvré.** On travaille du lundi au samedi. Les inventaires et les comptages de fin d'année se font le **dernier jour ouvré** de l'année : le 31/12, ou le samedi 30/12 quand le 31/12 est un dimanche (par exemple en 2028). Un **calendrier des jours fériés**, paramétrable, est pris en compte ; en pratique il n'y a en général aucun jour férié après le 25 décembre. Le bilan reste daté du 31/12.
7. **Prudence.** Les créances anciennes sont **provisionnées** selon une grille par ancienneté ; un passage en perte est une décision nominative du gestionnaire, jamais automatique. Un recouvrement ultérieur d'une créance passée en perte est un produit de l'année où il arrive.
8. **Une opération, une écriture.** Chaque opération qui fait bouger de la valeur produit automatiquement son **écriture en partie double**, équilibrée ; personne ne saisit d'écriture à la main, sauf les écritures d'inventaire guidées.
9. **Archiver n'est pas supprimer.** L'archive est en lecture seule, consultable, exportable et conservée **dix ans** ; elle est séparée des tables de travail (§8).
10. **Montants exacts** (`BigDecimal`, `numeric(19,2)`) et **périmètre** par agence (secrétaire : son agence ; gestionnaire et administrateur : sélecteur et entreprise), comme dans la refonte Finance.

---

## 5. Calendrier et étapes de la clôture

```mermaid
flowchart LR
  A[Ouvert<br/>janv.–nov.] --> B[En préparation<br/>1er–31 déc.]
  B --> C[Inventaires du<br/>dernier jour ouvré<br/>clôture de décembre]
  C --> D[En clôture<br/>1er–15 janv. N+1<br/>écritures d'inventaire]
  D --> E[Clos<br/>bilan figé,<br/>signé par le gestionnaire]
  E --> F[Archivé<br/>tables d'archive]
```

### 5.1 Préparation (1er au 31 décembre)

Ouverte automatiquement le 1er décembre. Le tableau de bord de clôture (maquette `Y1`) suit, par agence, une **liste de préparation** tenue par le secrétaire (par délégation) ou le gestionnaire :

| Fonctionnalité | Point à traiter avant la fin de l'année | Bloquant |
|---|---|---|
| Tontine | Session `ANNUELLE-N` terminée (30/11) ; livraisons faites ; membres non livrés listés (date limite du 31 janvier, §7.3) ; part société acquise à la fin de session et revue (`societyShareStatus`) | Oui pour la revue ; non pour la livraison elle-même |
| Crédits | Revue des crédits sans paiement depuis plus de 90 jours ; propositions de provision et de passage en perte préparées | Non |
| Commerciaux | Dettes de caisse et de marchandise relues ; écarts « à décider » décidés ou reportés (le report de 30 jours peut traverser l'année, §7) | Non |
| Avoirs | Imputation de fin d'exercice préparée : chaque avoir est imputé sur les dettes ouvertes du commercial, le reste est conservé (§7.2) | Oui |
| Remises | Remise au gestionnaire couvrant décembre créée ; remises de sessions de caisse reçues | Oui le dernier jour ouvré |
| Banque | Relevés de décembre demandés | Non |
| Commandes | Commandes en ligne et demandes de stock en attente relues | Non |
| Stock | Inventaire du dernier jour ouvré planifié (entrepôt et chaque commercial), équipes désignées | Oui |

### 5.2 Le dernier jour ouvré de l'année

Date calculée par ELYKIA (`lastWorkingDay(year)` : le dernier jour de l'année qui n'est ni un dimanche ni un jour férié du calendrier ; en pratique le 31/12, ou le samedi 30/12 si le 31/12 est un dimanche) et affichée dès le 1er décembre :

1. **Inventaire physique** de l'entrepôt **et** du stock confié à **chaque commercial** (module Stock, inventaire de type `ANNUAL`), après la fin des ventes du jour.
2. Comptage du guichet et du coffre ; relevés Flooz et Mixx by Yas.
3. Clôture d'agence du jour (ventes et caisses, plan Finance §5.8).
4. **Arrêté annuel** du stock commercial : nouveau grain `YEAR` dans `commercial_stock_period_snapshot`.

Si le 31/12 est un dimanche, aucune opération n'est attendue ce jour-là : une opération éventuelle (synchronisation tardive) est rattachée à l'exercice N, et l'inventaire du samedi reste la référence. Les écarts constatés entre l'inventaire et le 31/12 sont traités en période complémentaire.

### 5.3 Clôture du mois de décembre

Clôture du mois habituelle (plan Finance §5.9), au plus tard le 5 janvier ; elle est un prérequis de la clôture annuelle.

### 5.4 Période complémentaire (1er au 15 janvier N+1)

Seules ces **écritures d'inventaire**, datées du 31/12, sont permises sur l'exercice N :

- écarts d'inventaire de stock (entrepôt, commerciaux) décidés : perte accordée, dette du commercial (`INVENTORY_SHORTAGE`), correction ;
- **provisions** pour créances douteuses (grille §6.3) ;
- **passages en perte** de créances irrécouvrables (décision du gestionnaire) ;
- **imputation des avoirs** sur les dettes ouvertes des commerciaux ;
- rapprochement bancaire au 31/12 ;
- écritures de régularisation guidées (charges de décembre payées en janvier, par exemple).

### 5.5 Clôture de l'exercice

- **Par agence** (`ROLE_YEAR_CLOSE_AGENCY`, gestionnaire ou secrétaire par délégation) : liste de contrôle complète (§5.1 à §5.4, les 12 clôtures de mois faites), aperçu du bilan de l'agence, signature. L'agence passe à `CLOSED` pour N.
- **Entreprise** (`ROLE_YEAR_CLOSE`, gestionnaire) : toutes les agences closes ; journal équilibré, balance égale au bilan de gestion ; bilan de l'entreprise, signature, génération du **dossier de clôture** (§6.6). L'exercice passe à `CLOSED`.
- **Effet** : toute écriture datée de N est refusée (garde unique `FiscalYearGuard.ensureWritable(agencyId, date)`, appelée par les gardes de journée et de mois existantes).

### 5.6 Archivage

Le gestionnaire lance l'archivage après la clôture (au plus tôt le 1er février, pour laisser passer la date limite tontine) :

- si la **validation par un comptable** est activée (`FISCAL_YEAR_ACCOUNTANT_VALIDATION_ENABLED`, **désactivée par défaut**), elle est exigée avant l'archivage (case « dossier reçu et validé », date, nom) ;
- sinon, l'archivage suit directement la clôture.

L'exercice passe à `ARCHIVED` ; la réouverture n'est plus possible.

---

## 6. Le bilan de fin d'année et la comptabilité

### 6.1 Bilan de gestion au 31/12 (par agence et pour l'entreprise)

| Ce que l'entreprise possède (actif) | Source | Ce que l'entreprise doit (passif) | Source |
|---|---|---|---|
| **Trésorerie** : guichet, coffre, banques, Flooz, Mixx by Yas (soldes **comptés** le dernier jour ouvré, rapprochés) | `treasury_account_closure` | **Cotisations tontine non livrées** : contributions disponibles des membres non livrés, nettes de la part société | `TontineMember.availableContribution` |
| **Créances clients** : reste dû des crédits, brut | `credit` (reste au 31/12) | **Soldes des comptes clients** : reliquats tontine déposés, soldes BUSINESS / EVENT | `ClientAccountMovement`, soldes de compte |
| − **Provisions** sur créances douteuses | §6.3 | **Avoirs des commerciaux** (reste après imputation) | `commercial_credit_balance` |
| **Stock entrepôt** valorisé au coût FIFO, après inventaire | couches FIFO | **Acomptes reçus** sur commandes non livrées | commandes |
| **Stock confié aux commerciaux** au coût FIFO, après inventaire | `commercial_stock_period_snapshot` `YEAR` | **Fonds propres de gestion** = actif − passif (solde) | calculé |
| **Créances sur les commerciaux** : dettes de caisse et de marchandise ouvertes | `DebtDocument`, `cash_gap` | | |
| **Argent en transit** : remises de sessions et remises au gestionnaire non reçues au 31/12 | `finance_*_remittance` | | |

### 6.2 Compte de résultat (de janvier à décembre)

| Produits | Charges |
|---|---|
| Ventes à crédit (montant des crédits ouverts) et ventes comptant (caisse et terrain) | **Coût des marchandises vendues** au coût FIFO (ventes crédit, comptant, livraisons tontine) |
| **Part société** de la tontine, acquise à la fin de chaque session close dans l'exercice | **Dépenses** de l'agence par type (charges seulement, hors achats de marchandises) |
| Adhésions et frais facturés | **Pertes accordées** : écarts de caisse, écarts d'inventaire passés en perte |
| Recouvrements de créances déjà passées en perte | **Dotations aux provisions** sur créances (§6.3) et créances passées en perte |
| Reprises de provisions (créance recouvrée) | Frais de retrait Mobile Money |

**Marge brute** = ventes − coût FIFO ; **résultat** = produits − charges. La présentation distingue ventes **facturées** (crédits ouverts) et argent **encaissé** (recouvrements), deux chiffres que le métier suit déjà.

### 6.3 Balance âgée et provisions sur créances (grille validée)

Les crédits ouverts au 31/12 sont classés par **ancienneté du dernier paiement** : 0–30 j, 31–90 j, 91–180 j, 181–365 j, plus d'un an. Grille validée, paramétrable :

| Ancienneté | Provision |
|---|---|
| ≤ 90 jours | 0 % |
| 91 à 180 jours | 25 % |
| 181 à 365 jours | 50 % |
| Plus d'un an | 100 %, avec proposition de passage en perte |

Le gestionnaire revoit les propositions crédit par crédit (client décédé, parti, litige, plan de paiement) et décide les **passages en perte** ; le secrétaire peut préparer la revue de son agence. Un crédit passé en perte reste dû et **reste recouvrable** : un paiement ultérieur est enregistré normalement et compté en produit de l'année du paiement. Une provision est **reprise** l'année suivante si la créance est payée.

### 6.4 Tableaux d'analyse joints

- **Tableau de trésorerie** : solde d'ouverture, entrées, sorties, solde de clôture, par compte et par nature de mouvement (journal de trésorerie du plan Finance).
- **Mouvement du stock** : valeur d'ouverture + entrées (réceptions) − sorties (ventes, livraisons tontine, pertes) ± écarts d'inventaire = valeur de clôture, entrepôt et commerciaux.
- **Portefeuille crédit par commercial** : reprise du bilan annuel option B (stock d'ouverture, ouvertures, créances reçues et cédées, versements, reste), désormais **figé**.
- **Tontine par session** : membres, cotisations, part société, livraisons, reliquats, non livrés.
- **Charges par type** et par mois, comparées au budget indicatif.
- **Indicateurs de l'année** : taux de recouvrement, taux de versement, écarts de caisse, rotation du stock, panier moyen ; comparaison N / N−1.

### 6.5 Tenir lieu de comptable : journal en partie double et états SYSCOHADA

Sans comptable, ELYKIA tient la comptabilité lui-même, **à partir des opérations**, sans saisie manuelle :

- **Plan de comptes** SYSCOHADA livré pré-rempli avec les comptes utiles (classes 1 à 7), modifiable par le gestionnaire. **Comptes de tiers collectifs** (clients, commerciaux, fournisseurs), avec le détail par tiers sur chaque ligne d'écriture (décision C) : le grand livre et la balance âgée se lisent par tiers sans multiplier les comptes.
- **Schémas d'écriture** (`accounting_posting_rule`) : chaque type d'opération produit son écriture équilibrée, dans le même enregistrement que l'opération. Exemples :

  | Opération | Débit | Crédit |
  |---|---|---|
  | Vente à crédit | 411 Clients | 701 Ventes de marchandises |
  | Sortie de stock de la vente (coût FIFO) | 603 Variation des stocks | 31 Marchandises |
  | Recouvrement versé au guichet | 571 Caisse | 411 Clients |
  | Cotisation tontine collectée | 571 Caisse | 419 Clients, avances reçues (cotisations tontine) |
  | Part société à la fin de session | 419 Clients, avances reçues | 706 Services vendus (part société) |
  | Dépôt en banque | 521 Banque | 571 Caisse |
  | Dépense payée au guichet | 6xx selon le type de dépense | 571 Caisse |
  | Réception fournisseur | 601 Achats de marchandises | 401 Fournisseurs |
  | Manquant d'un commercial mis en dette | 4211 Personnel, avances (dette du commercial) | 571 Caisse |
  | Dotation aux provisions | 6594 Dotations pour créances | 491 Dépréciation des comptes clients |

  Les numéros de comptes ci-dessus sont des propositions à vérifier lors du lot comptable ; chaque schéma est paramétrable.
- **Journaux** : ventes, achats, caisse (un par agence), banque (un par compte), Mobile Money, opérations diverses (inventaire, provisions), à-nouveaux.
- **Sorties** : journal, **grand livre**, **balance générale**, balance âgée des tiers ; **bilan**, **compte de résultat** et **tableau des flux de trésorerie** au format SYSCOHADA, avec la note des principales méthodes (coût FIFO, grille de provisions).
- **Contrôles** : chaque écriture est équilibrée (refus sinon) ; la balance est équilibrée ; le bilan SYSCOHADA et le bilan de gestion (§6.1) concordent, rubrique par rubrique ; un écart bloque la clôture de l'entreprise.
- **Démarrage** : la comptabilité commence au 1er janvier 2027 avec le modèle Finance neuf ; les à-nouveaux du 31/12/2026 (§13) forment l'écriture d'ouverture.
- **Méthode selon l'entreprise (décision A).** Les informations légales et fiscales de l'entreprise sont saisies dans la **fiche entreprise** (table `company_profile` existante, complétée) ; ELYKIA en déduit la bonne méthode, sans code propre à une entreprise :

  | Information de la fiche entreprise | Effet |
  |---|---|
  | Forme juridique, RCCM, NIF (`tax_id` existant), adresse | En-tête des états et du dossier de clôture |
  | **Régime fiscal** (liste paramétrable : réel normal, réel simplifié, taxe professionnelle unique…) | Choix proposé du **système comptable** |
  | **Système comptable SYSCOHADA** : `NORMAL` ou `MINIMAL_TRESORERIE` (proposé d'après le régime, modifiable) | `NORMAL` : bilan, compte de résultat, tableau des flux de trésorerie, notes. `MINIMAL_TRESORERIE` : état des recettes et des dépenses, état de la trésorerie, état du patrimoine |
  | **Assujetti à la TVA** (oui / non), taux applicables | Oui : les schémas d'écriture séparent la TVA collectée et la TVA récupérable ; état mensuel de TVA. Non : montants sans TVA |
  | Devise (`XOF`), date de début de l'exercice (1er janvier) | Formats et bornes de l'exercice |

  La correspondance entre régime et système proposée par défaut est à vérifier par l'entreprise au moment du paramétrage ; ELYKIA prépare les chiffres et les états, les déclarations fiscales restent faites par l'entreprise.

### 6.6 Dossier de clôture

Généré à la clôture de l'entreprise, stocké avec son **empreinte SHA-256** :

- PDF « Bilan et résultat N » (entreprise et par agence) et états SYSCOHADA, signés (nom, date, heure de chaque signataire) ;
- Excel : bilan, résultat, balance âgée, mouvement du stock, trésorerie, à-nouveaux, tontine par session, charges ;
- journal, grand livre et balance générale (Excel et CSV) ;
- procès-verbaux des inventaires du dernier jour ouvré et des décisions (provisions, pertes, sort des cotisations tontine).

---

## 7. Report à nouveau : ce qui continue en N+1

### 7.1 Règle générale

Pour chaque élément ouvert au 31/12, la clôture écrit une ligne `fiscal_year_carry_forward` : type, agence, référence du document, tiers (client, commercial), montant au 31/12. L'élément lui-même **continue dans son document**, sans copie ni renumérotation. Le contrôle d'ouverture du 1er janvier compare, par type, la somme des à-nouveaux à la réalité ; un écart bloque la clôture définitive. En comptabilité, ces lignes forment l'**écriture d'à-nouveaux** du 1er janvier.

### 7.2 Ce qui est reporté, et comment

| Élément ouvert au 31/12 | Ce qui continue en N+1 | Ce qui est figé dans N |
|---|---|---|
| **Crédit non soldé** | Le même crédit, ses échéances et ses paiements ; le reste au 31/12 devient le **stock d'ouverture** du portefeuille du commercial (bilan option B, désormais figé) | Ventes, paiements et provisions de N |
| **Crédit passé en perte** | Reste dû, recouvrable ; suivi dans une liste « créances passées en perte » | La perte de N |
| **Membre tontine non livré** | Livraison possible jusqu'au **31 janvier** ; ensuite, dépôt du reliquat sur le compte client (§7.3) | Cotisations et part société de N |
| **Session tontine `EXTRA` à cheval** | La session continue ; ses cotisations de N restent dans N, celles de N+1 dans N+1 | Cotisations de N |
| **Solde de compte client** | Le même compte, solde d'ouverture = solde au 31/12 | — |
| **Dette d'un commercial** (caisse, marchandise, inventaire) | La même dette, réduite de l'avoir imputé, son échéancier et ses retenues | Constitution de la dette dans N |
| **Écart de caisse reporté** (≤ 30 jours) | Le report court au-delà du 31/12 jusqu'à sa date limite | L'écart, compté dans N |
| **Avoir d'un commercial** | En fin d'exercice, l'avoir est **imputé sur les dettes ouvertes** du commercial ; le **reste est conservé** et reporté, utilisable en N+1 pour régler d'autres dettes. Il peut être **restitué à tout moment en cas de fin de contrat** | L'imputation de fin d'exercice |
| **Stock entrepôt** | Les couches FIFO restantes, avec leur coût d'origine | Valeur au 31/12 après inventaire |
| **Stock confié aux commerciaux** | La position continue ; ouverture N+1 = clôture de l'arrêté `YEAR` | Arrêté annuel |
| **Trésorerie** | Soldes comptés = mouvements d'ouverture du 1er janvier | Soldes de clôture |
| **Remise ou remise de session non reçue** | Réception en janvier ; argent en transit au bilan de N | — |
| **Commande en ligne, demande de stock en attente** | La même demande | Acomptes éventuels au passif |

### 7.3 Cotisations tontine non livrées (validé)

1. Le membre est **livré** normalement s'il se présente avant le **31 janvier N+1** (paramétrable).
2. Sinon, son **reliquat net** (cotisations disponibles − part société) est **déposé sur son compte client** (`ClientAccountMovement`), utilisable pour une prochaine adhésion, une commande ou un remboursement.
3. La **part société** est acquise à l'entreprise à la **fin de la session**, livraison faite ou non ; aucune autre somme n'est acquise à l'entreprise sans décision nominative.

Au bilan de N, ces montants figurent au passif « cotisations tontine non livrées » ; ils deviennent « soldes des comptes clients » une fois déposés.

### 7.4 Numérotation des pièces (validé)

Les séries portent l'**année de l'exercice** et l'**agence**, et repartent à 1 chaque 1er janvier : `VER-2027-LC-000001`, `DEP-2027-LC-000001`, `RG-2027-LC-0001`. Les anciennes séries restent valides pour les pièces déjà émises.

---

## 8. Archivage : tables d'archive

### 8.1 Votre proposition, et ce que je propose

Votre idée : des **tables d'archive** dans lesquelles on bascule les opérations clôturées, pour que les tables de travail restent légères. C'est la bonne cible, et c'est ce que le plan retient. Il reste à choisir **comment** basculer, car deux familles de tables ne se déplacent pas de la même façon :

| Famille | Exemples | Particularité | Bascule proposée |
|---|---|---|---|
| **Mouvements** : gros volume, une ligne par geste, jamais référencés par une autre table | Collectes tontine, registre « à verser », mouvements de trésorerie, mouvements de stock, écritures comptables, journaux, transactions mobiles, traces d'audit | 80 à 90 % du volume ; seulement ajoutées, jamais modifiées | **Une table d'archive par année, obtenue sans copie** : la table de travail est partitionnée par exercice (PostgreSQL) ; à l'archivage, la partition de l'année est **détachée** puis déplacée dans le schéma `archive` (`archive.tontine_collection_2027`). L'opération est instantanée et sans risque de perte |
| **Documents** : volume modéré, avec des lignes filles et référencés par d'autres tables | Crédits et leurs paiements, membres tontine et livraisons, ventes, versements, remises, dépenses, inventaires | Relations entre tables ; un document peut rester ouvert d'une année sur l'autre | **Déplacement par lots** vers des tables miroirs du schéma `archive` (`archive.credit`, `archive.credit_payment`…) : copie du document **et de toutes ses lignes filles**, contrôle des nombres de lignes et des sommes, puis suppression des tables de travail, dans une même transaction par lot |

Pourquoi pas le déplacement ligne à ligne pour tout : sur les tables de mouvements, copier des millions de lignes puis les supprimer prend du temps, fragmente la base et ouvre une fenêtre d'erreur. Le détachement donne exactement le même résultat (une table d'archive, une table de travail allégée) en une instruction.

### 8.2 Ce qui est archivé

Un élément est archivé quand son exercice est clos **et** qu'il est soldé ; **rien de ce qui est reporté (§7.2) n'est archivé**.

| Fonctionnalité | Basculé en archive | Reste dans les tables de travail |
|---|---|---|
| Crédits | Crédits soldés ou annulés dont le dernier mouvement date de N ou avant | Crédits ouverts, crédits passés en perte non soldés |
| Tontine | Sessions `CLOSED` de N, leurs membres livrés ou dont le reliquat est déposé, collectes, livraisons | Sessions en cours, membres en attente de livraison |
| Finance | Versements, remises, mouvements, comptages, dépenses, écarts décidés de N | Dettes ouvertes, reports en cours, avoirs |
| Stock | Mouvements, réceptions, inventaires de N ; couches FIFO épuisées | Couches FIFO restantes, positions |
| Ventes comptant | Sessions de caisse et tickets de N | — |
| Comptabilité | Écritures de N | Écriture d'à-nouveaux de N+1 |
| Journaux et audits | Journaux de N | — |

Les données de référence (clients, articles, commerciaux, agences) ne sont jamais archivées : les tables d'archive les référencent.

### 8.3 Lire l'archive

- **Lecture seule par construction** : l'utilisateur de base de l'application n'a que le droit de lecture sur le schéma `archive` ; seul le traitement d'archivage y écrit.
- **Vues d'historique** (`history.credit`, `history.tontine_collection`…) : réunion des tables de travail et des tables d'archive, utilisées **uniquement** par les écrans d'historique, les rapports pluriannuels et l'Espace Client. Les écrans de travail, les recherches par défaut et la synchronisation mobile ne lisent que les tables de travail.
- **Filtre « inclure les exercices archivés »** dans les écrans d'historique, avec un bandeau « Exercice 2027 archivé — lecture seule ».

### 8.4 Conserver l'archive dix ans : même principe que les sauvegardes

Les sauvegardes de la base partent déjà du serveur Contabo vers votre **Google Drive** avec `rclone` (`deploy/setup-rclone.sh`, `deploy/db_backup_upload.sh` : remote `gdrive`, dossier `ELYKIA/backup/`, 30 jours de rétention). L'archive suit le même principe, avec ses propres règles :

| | Sauvegardes (existant) | Archive d'exercice (proposé) |
|---|---|---|
| Dossier sur le Drive | `ELYKIA/backup/` | `ELYKIA/archive/<année>/` |
| Contenu | Dump quotidien de la base, compressé | Dossier de clôture (§6.6) ; sauvegarde du schéma `archive` de l'année ; CSV par table ; `MANIFEST.json` (fichiers, lignes, sommes, empreintes SHA-256) ; sauvegarde complète prise juste avant l'archivage |
| Fréquence | Chaque soir (cron) | Une fois par exercice, à l'archivage |
| Rétention sur le Drive | 30 jours (`rclone delete --min-age`) | **Dix ans, aucune suppression automatique** |
| Script | `db_backup_upload.sh` | `archive_upload.sh` (nouveau) |
| Restauration | `db_restore_from_drive.sh` | `archive_restore_from_drive.sh` (nouveau) |

**Fonctionnement :**

1. Le traitement d'archivage d'ELYKIA écrit les fichiers de l'année dans un dossier du serveur partagé avec le conteneur (`ARCHIVE_ROOT`, par exemple `/var/archives/elykia/2027/`), avec le manifeste.
2. `archive_upload.sh` (cron sur le serveur, mêmes variables `RCLONE_CONFIG` et `RCLONE_REMOTE` que les sauvegardes) repère un dossier prêt, compresse, envoie par `rclone copy` vers `gdrive:ELYKIA/archive/<année>/`, puis vérifie par `rclone check` (empreintes) que le Drive contient exactement les fichiers du manifeste.
3. Le script écrit un **reçu de dépôt** (`UPLOADED.json` : date, nombre de fichiers, vérification réussie) dans le dossier ; ELYKIA le lit et affiche « Déposé sur le Drive le …, vérifié » dans l'écran d'archivage. L'exercice ne passe à `ARCHIVED` qu'une fois ce reçu présent.
4. La copie locale est conservée jusqu'à l'archivage de l'exercice suivant, puis supprimée du serveur ; le Drive reste la copie de référence.

**Règles de sécurité :**

- Toujours `rclone copy`, jamais `rclone sync` ni `rclone delete` sur `ELYKIA/archive/` : rien n'y est effacé automatiquement. Le nettoyage des sauvegardes ne touche que `ELYKIA/backup/` et ses fichiers `elykia_db_backup_prod_*.dump.gz`.
- **Test de restauration** chaque année : `archive_restore_from_drive.sh` restaure l'export de l'année précédente sur une base de recette et compare au manifeste.
- **Place sur le Drive** : un exercice archivé pèse de quelques centaines de Mo à quelques Go ; prévoir l'espace pour dix exercices. Une alerte prévient si l'espace libre du Drive descend sous un seuil.
- Le schéma `archive` peut aussi être placé, dans la base, sur un espace de stockage moins coûteux (tablespace dédié).
- Pas de suppression pendant la durée de conservation ; une purge au-delà de dix ans est une décision séparée.

---

## 9. Rôles et droits

| Action | SEC (par délégation) | GES | ADM (appui) |
|---|---|---|---|
| Voir le tableau de bord de clôture | Son agence | Toutes les agences et l'entreprise | Idem GES |
| Préparer : listes, inventaires, revues | ✓ | ✓ | ✓ |
| Proposer des provisions | ✓ | ✓ | ✓ |
| Décider les provisions et les passages en perte | | ✓ | ✓ |
| Imputer les avoirs, restituer un avoir en fin de contrat | | ✓ | ✓ |
| Décider le sort des cotisations tontine non livrées | | ✓ | ✓ |
| Clôturer l'exercice d'une agence (`ROLE_YEAR_CLOSE_AGENCY`) | ✓ (si délégué) | ✓ | ✓ |
| Clôturer l'exercice de l'entreprise (`ROLE_YEAR_CLOSE`) | | ✓ | ✓ |
| Valider en tant que comptable (si la fonction est activée) | | | |
| Lancer l'archivage (`ROLE_YEAR_ARCHIVE`) | | ✓ | ✓ |
| Rouvrir un exercice clos non archivé (`ROLE_YEAR_REOPEN`, motif) | | ✓ | ✓ |
| Plan de comptes et schémas d'écriture | | ✓ | ✓ |

- Toutes les **décisions financières** reviennent au **gestionnaire** ; l'administrateur a les mêmes accès pour lui venir en appui, et ses actions sont tracées comme celles du gestionnaire.
- La **délégation** au secrétaire se fait en lui accordant `ROLE_YEAR_CLOSE_AGENCY` sur son agence.
- La validation par un comptable utilise une permission `ROLE_ACCOUNTANT_VALIDATION`, accordée au profil comptable le jour où il existe.
- Droits par **permission** `ROLE_*`, jamais par nom de profil.

---

## 10. Écrans proposés

Dans le module **Finance & Caisse**, rubrique « Exercice ». Pas de maquette pour l'instant (décision du 2026-12-01) ; liste indicative des écrans, à maquetter plus tard dans `docs/maquettes/exercice/`.

| Maquette | Écran | Contenu |
|---|---|---|
| `Y1` | Clôture de l'exercice | État de l'exercice, calendrier et date du dernier jour ouvré ; avancement par agence ; points bloquants ; actions selon le rôle |
| `Y2` | Inventaires de fin d'année | Entrepôt et commerciaux : avancement, écarts, décisions |
| `Y3` | Balance âgée et provisions | Crédits par ancienneté, provision proposée, revue ligne à ligne, passages en perte |
| `Y4` | Tontine : fin de session | Membres non livrés, reliquats, date limite du 31 janvier, dépôt sur compte client |
| `Y5` | Avoirs et dettes des commerciaux | Imputation des avoirs, reste reporté, restitution en fin de contrat, dettes reportées |
| `Y6` | Bilan et résultat | Bilan de gestion, compte de résultat, comparaison N−1, détail par rubrique jusqu'au document |
| `Y7` | Comptabilité | Journaux, grand livre, balance, états SYSCOHADA, contrôles de concordance |
| `Y8` | À-nouveaux et ouverture N+1 | Lignes reportées par type, contrôle d'ouverture, écarts |
| `Y9` | Dossier et archivage | Signatures, dossier de clôture (téléchargement, empreinte), validation du comptable si activée, archivage |
| `Y10` | Paramètres de l'exercice | Fiche entreprise (régime fiscal, système comptable, TVA), calendrier des jours fériés, grille de provisions, période complémentaire, date limite tontine, validation par un comptable (désactivée), plan de comptes, schémas d'écriture |

---

## 11. Backend : modèle, API, migrations

### 11.1 Modèle (nouveau, module `finance`, sous-paquets `finance.fiscalyear` et `finance.accounting`)

| Table | Contenu |
|---|---|
| `fiscal_year` | Année, statut (`OPEN`, `PREPARING`, `CLOSING`, `CLOSED`, `ARCHIVED`), dernier jour ouvré, dates de période complémentaire, clôture, validation du comptable, archivage, auteurs |
| `fiscal_year_agency_closure` | Agence, année, statut, liste de contrôle (JSON typé), signature |
| `fiscal_year_balance_line` | Année, agence (ou entreprise), état (`BALANCE_SHEET`, `INCOME_STATEMENT`, `CASH_FLOW`), rubrique, montant, montant N−1 |
| `fiscal_year_carry_forward` | Année, agence, type, référence source, tiers, montant au 31/12, contrôle d'ouverture |
| `receivable_provision` | Crédit, année, ancienneté, taux, montant, statut (proposée, validée, reprise), auteur |
| `receivable_write_off` | Crédit, montant, motif, décideur, date |
| `accounting_account` | Plan de comptes (numéro, libellé, classe, actif) |
| `accounting_journal` | Journaux (ventes, achats, caisse par agence, banque par compte, Mobile Money, opérations diverses, à-nouveaux) |
| `accounting_posting_rule` | Type d'opération → comptes débit et crédit, conditions (agence, type de dépense, mode de paiement) |
| `accounting_entry` + `accounting_entry_line` | Écriture (journal, date, pièce, source, exercice, agence) et lignes (compte, tiers, débit, crédit) ; contrainte d'équilibre |
| `fiscal_year_closing_bundle` | Année, fichier, empreinte SHA-256, emplacement de stockage, date |
| `fiscal_year_archive_run` | Année, table, nombre de lignes et sommes avant / après, statut, durée, reçu de dépôt sur le Drive |

Les autres modules exposent leurs montants au 31/12 par des **ports** (`finance.api.YearEndSnapshotPort` implémenté par `sale`, `tontine`, `inventory`, `commercialstock`, `finance`) et publient leurs opérations vers `finance.accounting` par un port d'écriture appelé dans la transaction de l'opération (`AccountingPostingPort`). La clôture n'accède jamais aux tables des autres modules.

### 11.2 API (`/api/v2/finance/fiscal-years`, `/api/v2/finance/accounting`)

`GET /fiscal-years/{year}` (état, contrôles par agence) · `POST /{year}/agencies/{agencyId}/close` · `POST /{year}/close` · `GET /{year}/balance?agencyId=` · `GET /{year}/carry-forwards` (paginé) · `GET /{year}/receivables/aging` (paginé) · `POST /{year}/provisions` · `POST /receivables/{id}/write-off` · `POST /{year}/accountant-validation` (si activée) · `POST /{year}/archive` · `POST /{year}/reopen` · `GET /{year}/bundle` · `GET /accounting/entries` (paginé) · `GET /accounting/ledger?account=` · `GET /accounting/trial-balance?year=` · `GET /accounting/statements/{year}`.

### 11.3 Migrations proposées

À numéroter après la refonte Finance (`V090`–`V098`) :

| Migration | Contenu |
|---|---|
| `V099__fiscal_year.sql` | Exercice, clôtures d'agence, bilan, à-nouveaux, dossier, calendrier des jours fériés (`non_working_day`), paramètre `FISCAL_YEAR_ACCOUNTANT_VALIDATION_ENABLED = false` ; `company_profile` complétée : forme juridique, RCCM, régime fiscal, système comptable, assujettissement et taux de TVA, devise |
| `V100__receivable_provisions.sql` | Provisions, passages en perte |
| `V101__accounting.sql` | Plan de comptes SYSCOHADA pré-rempli, journaux, schémas d'écriture, écritures |
| `V102__document_numbering_per_year.sql` | Séries par exercice et par agence |
| `V103__archive_schema.sql` | Schéma `archive`, droits en lecture seule, vues `history.*`, journal des archivages |
| `V104__yearly_partitions.sql` | Partitionnement par exercice des tables de mouvements, par étapes (une table par migration si le volume l'exige) |

Ajout de `YEAR` à `SnapshotPeriodGrain`. Chaque DDL met à jour `schema-catalog.json`.

---

## 12. Mobile et Espace Client

- **Mobile (local-first)** : la synchronisation ne descend que les tables de travail (exercice ouvert et éléments reportés) ; la base SQLite du téléphone s'allège chaque année. Une opération faite hors ligne et datée d'un exercice clos est refusée à la synchronisation avec un message clair, et reprise datée du jour.
- **Espace Client** : le client garde l'historique de ses crédits et de ses tontines archivés (vues `history.*`), en lecture seule ; ses soldes d'ouverture apparaissent au 1er janvier.

---

## 13. Premier exercice : 2026, l'année de la bascule

L'exercice 2026 est tenu dans l'**ancien modèle** Finance ; la bascule vers le nouveau a lieu le 1er janvier 2027. Proposition :

- **Clôture 2026 simplifiée** : inventaires du jeudi 31/12/2026 (dernier jour ouvré), arrêté calculé depuis l'ancien modèle (bilan option B, stock FIFO, tontine, dettes), trésorerie comptée, provisions selon la grille validée.
- Ces arrêtés **sont** la reprise d'ouverture du plan Finance : les à-nouveaux 2026 deviennent les soldes d'ouverture 2027 du nouveau modèle et l'**écriture d'ouverture** de la comptabilité.
- **Exercices antérieurs** (2025 et avant) : pas de clôture rétroactive ; ils sont marqués `ARCHIVED` sans bilan figé. Leurs données sont basculées dans les tables d'archive lors du premier archivage, pour alléger les tables de travail dès 2027.
- Clôture complète, avec comptabilité en partie double et archivage, à partir de l'exercice 2027.

---

## 14. Mise en œuvre par lots et risques

| Lot | Contenu | Dépend de |
|---|---|---|
| **1. Exercice et garde** | `fiscal_year`, états, dernier jour ouvré, garde `ensureWritable`, période complémentaire, numérotation par année | Finance lots 1 et 7 |
| **2. Comptabilité en partie double** | Plan de comptes, schémas d'écriture, écritures automatiques depuis les opérations, journaux, grand livre, balance | Finance lots 2 à 6 |
| **3. Arrêtés de fin d'année** | Ports `YearEndSnapshotPort`, arrêté `YEAR` du stock commercial, inventaire annuel | 1 |
| **4. Créances** | Balance âgée, provisions, passages en perte, reprises | 1, 2 |
| **5. Tontine fin de session et avoirs** | Sort des non livrés, dépôt sur compte client, imputation des avoirs | 1, 2 |
| **6. Bilan, résultat, états SYSCOHADA, dossier** | Calcul figé, concordance gestion ↔ comptabilité, signatures, PDF et Excel | 2 à 5 |
| **7. À-nouveaux et ouverture** | Lignes reportées, écriture d'ouverture, contrôle d'ouverture | 6 |
| **8. Archivage** | Schéma `archive`, partitions des mouvements, déplacement des documents, vues `history.*`, scripts `archive_upload.sh` et `archive_restore_from_drive.sh` (Drive via `rclone`), test de restauration, synchronisation mobile allégée | 7 |

| Risque | Parade |
|---|---|
| Calcul du bilan trop long sur de gros volumes | Calcul par agence en tâche de fond, résultat stocké, aperçu progressif |
| Écriture comptable manquante pour un type d'opération | Contrôle de concordance gestion ↔ comptabilité bloquant ; liste des opérations sans schéma d'écriture |
| Écritures tardives après le 31/12 | Garde par exercice ; correction sur exercice antérieur dans l'exercice ouvert |
| Partitionnement d'une table déjà volumineuse | Migration par étapes, hors heures de travail, contrôle des comptes de lignes avant / après |
| Document archivé encore référencé | Un document n'est déplacé que si aucun élément ouvert ne le référence ; contrôle avant chaque lot |
| Perte de l'archive | Export annuel sur le Google Drive (`rclone`), vérifié par empreintes, jamais effacé automatiquement ; test de restauration annuel |
| Oubli d'un élément reporté | Contrôle d'ouverture par type (à-nouveaux ↔ réalité du 1er janvier) bloquant |

---

## 15. Réponses métier et questions

### 15.1 Réponses du 2026-12-01

| # | Question | Décision | Où dans le plan |
|---|---|---|---|
| — | Date des inventaires | **Dernier jour ouvré** de l'année (lundi au samedi) : le samedi 30/12 si le 31/12 est un dimanche | §4, §5.2 |
| 2 | Qui signe, validation comptable | Le **gestionnaire** pour l'entreprise ; clôture d'agence **déléguable au secrétaire**. Pas de comptable : ELYKIA **tient la comptabilité**. Validation par un comptable prévue, **désactivée par défaut** | En-tête, §5.5, §5.6, §6.5, §9 |
| 3 | Période complémentaire | Du **1er au 15 janvier** | §5.4 |
| 4 | Grille de provisions | **Validée** | §6.3 |
| 5 | Passage en perte | Décision du **gestionnaire** ; l'administrateur, superviseur technique, a les mêmes accès en appui | §6.3, §9 |
| 6 | Tontine non livrée | **Validé** : livraison jusqu'au 31 janvier, puis dépôt du reliquat sur le compte client | §7.3 |
| 7 | Part société | Acquise à la **fin de session** | §6.2, §7.3 |
| 8 | Inventaire physique | **Entrepôt et chaque commercial**, le dernier jour ouvré | §5.2 |
| 9 | Avoirs | **Imputés** sur les dettes ouvertes, le **reste conservé** pour l'année suivante ; **restitution à tout moment en fin de contrat** | §7.2 |
| 10 | Numérotation par année | **Oui** | §7.4 |
| 11 | Correspondance SYSCOHADA | **Oui, important** : devient une comptabilité complète en partie double | §6.5 |
| 12 | Conservation de l'archive | Tables d'archive (votre proposition), obtenues par détachement de partitions pour les mouvements et par déplacement par lots pour les documents ; export conservé dix ans sur le **Google Drive** via `rclone`, comme les sauvegardes | §8 |

| A | Régime fiscal et TVA | **Configurable** dans la fiche entreprise : régime, système comptable, TVA ; la bonne méthode s'applique selon l'entreprise | §6.5 |
| B | Jours fériés | **Oui**, calendrier paramétrable ; en général aucun jour férié après le 25 décembre | §4, §5.2 |
| C | Comptes de tiers | **Compte collectif**, détail par tiers | §6.5 |

### 15.2 Questions

Aucune.

---

## 16. Raccordement Migration 2027 (Lot 6.3)

Les 4 interfaces issues de la migration 2027 sont désormais exposées en lecture seule par `YearEndClosureReadinessService` (`GET /api/v1/pilotage/insights/year-end-readiness`, accès restreint aux profils paie/admin, cloisonné par agence) afin d'alimenter directement le bilan de clôture §6.1 et les à-nouveaux §7.2 :

1. **Dettes du personnel & reliquats paie (`CH-19`)** : agrégation des dettes ouvertes (`DebtDocumentRepository.sumOpenDebtRemaining()`, y compris dettes post-sortie) et des encours d'avances sur salaire + prêts au personnel (`PayrollReportingApi.outstanding(agencyId)`).
2. **Avoirs commerciaux (`RG-40`)** : somme des soldes ouverts (`CommercialCreditBalanceRepository.sumBalanceByAgency(agencyId)`), imputables sur les dettes en fin d'exercice et restituables en fin de contrat (`CreditBalanceService.refund(..., "DEPARTURE")`).
3. **Soldes comptes clients (`CH-06 A`)** : somme des comptes clients actifs (`AccountRepository.sumActiveAccountsBalanceByAgency(...)`), incluant les surplus et reliquats de packs tontine crédités au compte client.
4. **Clients archivés (`RG-09`)** : compteurs `ACTIVE` / `DORMANT` / `ARCHIVED` fournis par `PilotageInsightsService.clientStatusInsights(agencyId)` ; les fiches archivées sont exclues des opérations nouvelles sans altérer ni supprimer l'historique comptable figé de l'exercice clos.

