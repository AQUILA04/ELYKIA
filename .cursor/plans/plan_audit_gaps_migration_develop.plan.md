---
name: Plan des écarts d'audit — migration-develop face à main
overview: Plan d'implémentation des 66 écarts E01–E66 relevés par l'audit du 28 décembre 2026 sur migration-develop f0a05d160. Les décisions D1 à D4 sont prises. Les correctifs de main sont réécrits dans l'architecture de la migration, jamais cherry-pickés. Les écarts déjà couverts par le plan V2 personnel et packs sont renvoyés à ce plan.
status: Décisions prises — plan seulement, aucun code d'implémentation.
branch: cursor/plan-v2-personnel-packs-d351
base_commit: f0a05d160d35d2bae297ed80d059a125a824c964
audit: audit-gaps-migration-develop.md (28 décembre 2026, main 3f06c821e)
related_plan: .cursor/plans/plan_v2_personnel_packs.plan.md
---

# Plan des écarts d'audit — `migration-develop`

> **Base :** `migration-develop` `f0a05d160`, Backend `2.52.1` / Flyway `V134`, Frontend `3.33.2`, Mobile `3.12.0` / SQLite `v53`, Espace client `0.26.2`. Comparaison `main` `3f06c821e`.
>
> **Règles :** mêmes règles transverses que le plan V2 (rigueur opérationnelle, web standalone, mobile local-first, guide et changelog). Web et mobile d'un même parcours sont livrés dans le même lot.
>
> **Règle permanente D1.** Les correctifs de `main` sont toujours repensés pour entrer dans les évolutions de `migration-develop`. On ne cherry-pick pas un commit de `main`, on ne fusionne pas `main` tel quel, et on ne rejoue pas un fichier Flyway de `main` dont le numéro est déjà pris. Chaque correctif retenu est réécrit dans les modules Modulith, les écrans standalone et la synchro locale de la migration.
>
> Ce plan **ne remplace pas** [`.cursor/plans/plan_v2_personnel_packs.plan.md`](plan_v2_personnel_packs.plan.md). Quand un écart est déjà entièrement dans un lot V2, ce plan le cite et ne le redécrit pas.

---

## Sommaire

1. [Relecture de l'audit contre le code](#1-relecture-de-laudit-contre-le-code)
2. [Décisions prises](#2-décisions-prises)
3. [Lots](#3-lots)
4. [Hors lots — points intentionnels ou différés](#4-hors-lots--points-intentionnels-ou-différés)
5. [Traçabilité E01–E66](#5-traçabilité-e01e66)

---

## 1. Relecture de l'audit contre le code

Contrôles refaits sur l'arbre de la branche (code applicatif identique à `f0a05d160`). Les constats suivants tiennent :

- E20 : `staff.routes.ts` envoie `/equipe/contracts` vers `StaffDirectoryComponent`, et `/equipe/remuneration/daily` ainsi que `/equipe/deductions` vers `PayrollRunsComponent`.
- E41 : `ClientSecretaryVerificationGuard.assertCanCreateOrder` sort dès que `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION` est vrai, sans regarder le rejet. `assertCanValidateOrSell` bloque bien `PENDING` et `REJECTED`. `OrderService.createOrder` est le seul appelant de `assertCanCreateOrder`. Il sert la création web staff, l'espace client (`CustomerPortalService.submitOrder`) et la synchro mobile (`MobileSyncPushService`).
- E49 : `V061` pose le droit ; aucun contrôleur `cancel-delivered`.
- E50 : `TontineSaleService.recordInitialRecovery` enregistre `RecoverySource.INITIAL_SALE`. Le troisième indicateur vaut `true`, donc `publishesCommercialDailyReport` est vrai hors vente comptant, et `CreditRecoveryApplicationService` publie `CreditCollectionEvent`.
- E51 : `TontineDeliveryService` ligne 382 pose `client.getCollector()`.
- E16 / E19 : `PayrollMirrorRepository` n'est injecté que dans son spec.
- E05 : `packInsufficientMode()` n'a pas d'appelant hors de sa définition.
- E27 : `PayrollRunService.prepare` ne lit ni `FinanceDay` ni `CashGap`.
- E18 : `PayrollRunService` passe les gains à `FROZEN` à la validation de campagne. `DailyEarningsCalculator` refuse déjà de modifier un gain figé. Aucun gel n'est branché sur la clôture de `FinanceDay`.
- E33 : `ClientSecretaryVerificationService` passe le statut à `VERIFIED` sans appeler `validateForRegistrationActivation`, alors que `ClientRegistrationAdminService` l'appelle. `verify` accepte aujourd'hui un dossier déjà rejeté et le passe à `VERIFIED`, sans historique de vérification dédié : seul le changement d'activation est tracé.
- E35 : `CustomerPortalService.joinTontineSession` appelle `tontineService.registerMember(..., CUSTOMER_SPACE)` et crée le membre tout de suite. La file `TontineMembershipRequestService` existe, mais l'espace client ne l'alimente pas.
- E40 : `tontine-join.page.ts` plafonne `remainingSessionMonths` à 10 ; `tontine-detail.page.ts` divise encore par 10.
- E42 : `replaceLocalSubstitutes` n'est appelé nulle part.
- E57 : le mobile appelle `refreshTontineStocksPage`, pas une relecture de toutes les pages.
- JWT : sur la migration, `JwtUtils.generateTokenFromUsername` signe encore en `HS256`. Sur `main`, le même renouvellement passe par `sign(...)`, donc par l'algorithme de la clé réelle (`5184585d1`). L'équivalence citée par l'audit est fausse.
- `origin/main` a bien **134** commits absents de `migration-develop`, dont **79** hors fusions au recomptage de cette mise à jour (l'audit en comptait 84).

**Écart de formulation, pas de fond.** L'audit dit que `INITIAL_SALE(false, false, true)` « publie l'événement » et que `publishesCommercialDailyReport` « renvoie vrai dès que la vente n'est pas au comptant ». La seconde phrase est juste seulement parce que le troisième indicateur est vrai. Le correctif de `main` (`2141292c5`) reste le bon report : la remise tontine ne doit plus publier ce recouvrement.

**Montant d'adhésion, état actuel.** Voir la section 2.4. Il n'existe pas encore de « montant de l'adhésion » tontine configurable. `TontineMember.amount` et `TontineMembershipRequest.proposedAmount` sont la mise. Les frais `ClientAdhesion` sont l'adhésion crédit, un autre objet. Le propriétaire a confirmé que le montant demandé est le droit d'entrée tontine de G16.

**V2 et l'audit.** L'audit classe le surplus espèces en section 4, parce que le défaut du plan d'origine était le compte client. Le plan V2 a depuis retenu les espèces à partir d'une mise de 200. Ce n'est pas un 67ᵉ écart : c'est le lot **V2-K5**. Les décisions V2 suivantes sont dans ce plan V2, pas dans un lot G : écart d'un pack sous 200 (articles en plus ou compte client), mises 101–199 traitées comme sous 200, seuil 200 sur la mise cumulée ou sur chaque mise séparée, insuffisance multi-packs au §8, part société invisible au client (V2-K8), `CH-03` A et formule de mise (§5.11).

---

## 2. Décisions prises

Les quatre décisions sont prises le 28 décembre 2026. Il n'y a plus de défaut provisoire.

| Décision | Réponse du propriétaire | Effet sur le plan |
|---|---|---|
| **D1 — Report de `main`.** | « Les correctifs de `main` doivent toujours être repensés pour être intégrés aux évolutions de `migration-develop`. » | Règle permanente. G1 est scindé en **G1a** (E49–E57) et **G1b** (autres correctifs produit de `main`). Chaque correctif retenu est réécrit. On n'écarte que l'équivalent déjà en place, ou ce qui contredit une règle voulue de la migration. |
| **D2 — E41.** | Un client rejeté ne peut plus créer de commande, tant que son dossier n'a pas été revu et accepté. | G8 bloque la création sur tous les chemins de commande, et ajoute la revue qui rouvre le droit, avec le rôle et la trace. |
| **D3 — E18.** | Les gains sont figés à la clôture de journée. | G3 fige les gains du jour quand `FinanceDay` passe à clos. Le guide est aligné dans le même lot. |
| **D4 — E35.** | L'espace client passe par la file de demandes. Le montant de l'adhésion est le droit d'entrée tontine, configurable par session et par source (Staff, espace client). | G10 rétablit la file. **G16** porte la configuration de ce droit d'entrée, de bout en bout. |

### 2.1 Règle permanente D1

À chaque report futur depuis `main` :

1. Lire le correctif de `main` comme un comportement métier, pas comme un diff à coller.
2. Le réécrire dans le module, le DTO, l'écran et le chemin de synchro de `migration-develop`.
3. Garder les invariants déjà voulus de la migration (Modulith, stock continu, journée de caisse, session tontine non inscriptible après clôture, collecte ordinaire refusée hors session active).
4. Écarter seulement si le comportement est déjà le même sur la migration, ou s'il contredit une de ces règles voulues. Dire lequel et pourquoi.
5. Ne pas rejouer un numéro Flyway de `main` déjà appliqué. Le droit ou la colonne, s'ils manquent encore, prennent le prochain numéro libre de la migration.

### 2.2 Correctifs de `main` hors E49–E57

Recomptage : `origin/migration-develop..origin/main`, commits hors fusion. Les lots G1a et G1b réécrivent le comportement. Les commits de test, de version, de changelog et de skill suivent le correctif produit ; ils ne sont pas des lots.

**À réécrire dans G1a** (déjà E49–E57, plus le consentement de date qui dépend de E54) :

| Commit `main` | Comportement | Adaptation migration |
|---|---|---|
| `772344a62`, `c62b2120e` | Stock et commande sous le commercial tontine | E51, résolution `tontineCollector` dans `tontine` |
| `2141292c5` | Remise hors rapport de caisse | E50, plus d'événement de recouvrement depuis `TontineSaleService` |
| `f2098e70d` | Annuler une livraison déjà remise | E49, endpoint dans le module `tontine`, droit `V061` déjà là |
| `e5f39bded` | Annuler une commande, lier la collecte de livraison | E52 |
| `0c54f11f0`, `488d39bac` | Changer seulement la date prévue, consentement du jour | E54, `PATCH` et trace déjà en `V059` |
| `27b327e4a`, `d9a7ea465`, `75fe608b3` | Board et manque par date | E53 |
| `e434d560b`, `01c9b7442` | Pas de doublon de demande de sortie, clé d'envoi | E55 |
| `3e1bd4e1f` | Solder le crédit couvert par le reliquat | E56 |
| `e4234d5f3` | Relire le stock tontine avant remise | E57, toutes les pages |

**À réécrire dans G1b** (section 2.1 de l'audit, hors E49–E57) :

| Commit `main` | Comportement | Pourquoi ce n'est pas un collage |
|---|---|---|
| `d5512db35` | Nom complet des articles sur les reçus mobile | Le ticket mobile lit déjà `commercialName` ; contrôler le nom réellement imprimé et aligner le reçu tontine sur le même libellé que le catalogue migration. |
| `4f21e8602`, `895c4d0a5` | Reçu tontine à colonnes fixes, une seule taille | Le service d'impression migration a d'autres gabarits ; réécrire le ticket, pas le HTML de `main`. |
| `0649cde30`, `e5db0933b` | Feuille de tournée et reliquat imprimé | Absent des services d'impression migration. |
| `37e4e1b82`, `523ab6d35` | Filtres tableau de bord et commandes après clôture, filtre par date prévue | Écrans tontine migration, y compris session close en lecture. |
| `a08d0f913` | Lister les commandes sans date prévue | Le dépôt filtre `plannedFrom` / `plannedTo` ; ajouter le cas « sans date », sans changer le modèle de liste v2. |
| `cf2e01704`, `d3848adf9`, `13337af9c` | Garder le prix déjà enregistré, proposer le catalogue | `TontineDeliveryService.buildItems` recalcule encore `quoteTontine` à l'édition. Garder le prix de ligne déjà enregistré, dans le devis migration. |
| `9788d9e1e` | Collectes envoyées avant la commande | `sync-master.service.ts` envoie déjà les collectes tontine avant les livraisons. Revérifier le plafond de commande ; si l'ordre tient, le point est équivalent et sort de G1b. |
| `6e11a7cd4`, `1527e6644`, `0b7f5d7d2` | Complément de solde à la commande, plafond hors ligne, session encore lisible après détachement | La migration a déjà `TontineBalanceTopUp` pour la session clôturée. Réécrire le complément de commande dans ce modèle, sans rouvrir une session close à l'écriture. |
| `480b9b260` | Annuler une commande dont la sortie est déjà livrée | Distinct de E52. À brancher sur l'annulation G1a et le stock magasin migration. |
| `276a2cf90`, `ca4c793d1`, `a408aca20` | Manque : total séparé, ancienneté serveur, membres en manque | Complète E53, écrans web migration. |
| `5b8376714`, `c93255918`, `ca06a6351` | Fiches PDF de sortie tontine, commandes liées au détail | PDF migration, thème document Elykia. |
| `5c5fc2487` | Ne plus sérialiser le proxy de commande d'une collecte | Réécrire le DTO de collecte migration. |
| `95f588c70` | Stock tontine paginé et tri stable à l'initialisation | `TontineStockService.getAll` pagine déjà ; contrôler le tri stable et l'init mobile, réécrire seulement l'écart restant. |
| `5184585d1` | Renouvellement JWT signé avec la clé réelle | **Pas équivalent.** `generateTokenFromUsername` force `HS256`. Réécrire dans `JwtUtils` de la migration, sans reprendre le `backend-lib` de `main`. |
| `290eab825` | Tri `commercialName` sans 500 | Contrôler la liste articles migration ; réécrire le tri s'il 500 encore. |
| `54a8b8c56`, `c98bfa8e7` | Articles du retour stock : nom, pas le username | L'historique affiche déjà `commercialName`. Contrôler le formulaire de création ; réécrire s'il montre encore le compte. |
| `a28c3c788` | Filtre localité `TRIM`, reset, quartiers | Écran mobile migration. |
| `89bd9ab26`, `e0e6b1919` | Prix hors ligne aligné, conditionnement hors ligne | Catalogue et commande tontine mobile migration. |
| `b5b241971` | Injection `TontineMemberRepository` | Les pages actuelles importent le dépôt. Contrôler ; réécrire seulement si une injection NG2003 reste. |

**Écartés, déjà équivalents sur la migration** (ne pas reporter) :

| Commit `main` | Pourquoi c'est déjà là |
|---|---|
| `47ce12ff6` | Verrou de seconde remise simultanée, déjà compté équivalent par l'audit ; G1a le revérifie avec E49. |
| `374a4e2ee` | Demi-gros à la moitié du colis, déjà équivalent. |
| `7f44f9884` | Articles de commande à l'initialisation, déjà équivalent. |
| `5f669160f` | Livraison partielle sans doublon de sources, déjà équivalent. |
| `9fdcd3499` | Origine des réservations magasin, déjà reportée (décision du 2026-12-17). |
| `714009877` | Trace du retrait de reliquat : à revérifier dans G1a avec l'annulation ; s'il est déjà tracé, ne pas reporter. |
| `07995a83b` | Doublon d'inscription : `registerMember` refuse déjà un membre `ENABLED` de la session, et refuse une session non `ACTIVE`. L'effet utile est déjà là. |
| `fdcae544d`, `57a402707` | Droits du manque : `V054` / `V058` sont déjà sur la migration. |
| `0897134ab` | Ne pas faire passer `V061` pour une autre contrainte : les numéros Flyway de `main` sont déjà réservés. |
| `9788d9e1e` | Seulement si la revérification G1b confirme que les collectes partent déjà avant la commande tontine. |

**Écartés, parce qu'ils contredisent une règle voulue de la migration** :

| Sujet | Règle migration | Pourquoi on ne reporte pas le comportement `main` |
|---|---|---|
| Rattrapage de collecte ordinaire après clôture | `requireWritableSession` refuse toute collecte si la session n'est plus `ACTIVE`. Le contrôle de carnet a son propre chemin, y compris session `CLOSED`. | Rouvrir la collecte ordinaire après clôture casserait la clôture de session. |
| Inscription après fin de session | `registerMember` refuse une session non `ACTIVE` ou dont la date de fin est passée. | Un correctif `main` qui réinscrirait après la fin de session ne s'applique pas. |
| Recalcul du prix à chaque édition de commande | La migration a une grille tontine d'agence et un devis `quoteTontine`. | On ne fige pas le prix en ignorant la grille : G1b garde le prix **déjà enregistré sur la ligne**, et n'applique la grille qu'aux lignes nouvelles ou modifiées. |

**Écartés, hors produit** : `5f7ff6521`, `7a60c24db` (CI Maven / 429), commits `chore` de version, `37821f895`, `9a6c958fe` (skills), commits `docs` seuls, tests qui ne font que dater une fixture. La CI de `migration-develop` a son propre workflow.

### 2.3 D2 — client rejeté et commande

Un client `REJECTED` ne crée plus de commande, que `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION` soit vrai ou faux. `PENDING` reste soumis à ce paramètre, comme aujourd'hui. La validation et la vente restent bloquées pour `PENDING` et `REJECTED`.

La réouverture passe par une revue : le même droit que la file actuelle, `ROLE_VERIFY_CLIENT` (secrétaire, et les profils à qui ce droit est donné). Deux issues : renvoyer en `PENDING`, ou accepter (`VERIFIED`) après contrôle. Un motif est obligatoire. Chaque revue écrit une ligne d'historique (acteur, date, ancien statut, nouveau statut, motif). Tant que le statut n'est pas redevenu `PENDING` ou `VERIFIED`, aucun chemin de création ne passe.

### 2.4 D4 — file, et « montant de l'adhésion »

**File.** `joinTontineSession` ne crée plus le membre. Il crée une `TontineMembershipRequest`. Le pack choisi est enregistré sur la demande. La décision staff crée le membre et recopie le pack (E03, V2-K2).

**Décision confirmée.** Le « montant de l'adhésion » est le droit d'entrée tontine décrit par G16. Ce n'est ni la mise, ni le frais d'adhésion crédit, ni la date d'adhésion.

Dans le code actuel, trois montants ou dates portent un nom voisin, et aucun n'est ce droit d'entrée :

1. **Mise tontine.** `TontineMember.amount`, `TontineMembershipRequest.proposedAmount`, `dailyStake` de l'espace client. C'est la cotisation. Le plan V2 fixe déjà le minimum à 100.
2. **Frais d'adhésion crédit.** `AdhesionService.feeFor` : 500 / 2000 / 2000 selon le type, `ClientAdhesion.adhesionFee`. Ce frais ouvre le plafond de crédit. Il n'est pas par session tontine, et il n'est pas distinct Staff / espace client.
3. **Date d'adhésion tontine.** `registrationDate`, droit `ROLE_EDIT_TONTINE_ADHESION_DATE`. Ce n'est pas un montant.

Le droit d'entrée est fixé sur la session, avec une valeur Staff et une valeur espace client. Le métier peut décider, pour une session, que l'adhésion est gratuite : le tarif de la source vaut `0`. L'inscription passe alors sans paiement d'adhésion. `0` est aussi le défaut, pour ne pas changer les sessions déjà ouvertes tant que personne n'a saisi un montant. Le droit d'entrée n'entre pas dans le solde cotisé, ni dans la part société, ni dans le plafond de remise.

---

## 3. Lots

Ordre : d'abord ce qui bloque la remise, la caisse et la paie, puis les parcours packs déjà planifiés en V2, puis le reste. Un lot qui touche le web et le mobile les livre ensemble.

### G1a — Correctifs de `main` qui cassent la migration (E49–E57)

**État.** Livré sur `migration-develop` (Backend `2.53.2`, Frontend `3.34.2`, Mobile `3.13.1`) : commande et remise sous le commercial tontine, remise hors rapport de caisse, annulation de commande et de remise livrée, date prévue seule, board et manques magasin, `clientRequestId`, solde automatique du crédit couvert par le reliquat, relecture de toutes les pages de stock tontine.

**Objectif.** Remettre sur `migration-develop` les comportements de production dont l'absence casse la remise tontine, la caisse, le stock ou le crédit. Réécrire chaque correctif dans les modules de la migration. Ne pas rejouer les fichiers Flyway de `main` : `V054`, `V055`, `V058`, `V059`, `V061` et `V062` sont déjà sur la migration.

**Écarts.** E49, E50, E51, E52, E53, E54, E55, E56, E57.

**Côtés.** Backend, web, mobile.

**Changements.**
- E51 d'abord : la commande et la remise lisent `delivery.commercialUsername`, puis `client.tontineCollector`, puis `client.collector` seulement si les deux premiers sont vides. Même résolution à la création de la vente tontine.
- E50 : la remise tontine n'émet plus `CreditCollectionEvent`. La vente comptant continue. L'annulation ne retire un recouvrement du rapport que s'il y figure encore.
- E49 : `POST …/cancel-delivered`, droit déjà en `V061`, extourne vente, stock, reliquat, rapport. Écran web. Le mobile réaligne la remise locale si le serveur n'a plus de commande ouverte.
- E52 : annulation d'une commande non remise, droit `V055`, détachement de la demande de stock, web et mobile.
- E54 : `PATCH` de la seule date prévue, trace `V059`, web et mobile. Le consentement du jour avant ce changement part avec ce lot, réécrit sur l'écran mobile de date de la migration.
- E53 : calcul du manque par date et board de pilotage, droits `V054` / `V058`, écrans web. Les besoins packs (V2 et E10) s'appuient sur ce stock.
- E55 : `clientRequestId` à la création manuelle de demande de sortie, index `V062`, mobile.
- E56 : solder le crédit quand le reliquat couvre tout le reste. L'affichage du reste net existe déjà ; le statut du crédit doit suivre.
- E57 : avant la remise, relire toutes les pages de stock tontine quand le serveur est joignable.

**Migrations.** Aucune nouvelle si les versions citées sont déjà appliquées. Contrôler `flyway_schema_history` avant d'écrire du SQL.

**Acceptation.**
- Remise d'un client dont le commercial crédit et le commercial tontine diffèrent : le stock tontine du commercial tontine baisse, pas celui du commercial crédit.
- Après remise, le rapport de caisse du jour n'ajoute pas le montant de la vente tontine une seconde fois.
- Annuler une remise livrée : vente annulée, stock revenu, seconde remise à nouveau possible seulement après cette annulation.
- Crédit dont le reliquat couvre le reste : statut soldé, plus dans les retards.
- Double envoi mobile de la même demande de sortie : une seule demande.

### G1b — Autres correctifs de `main`, réécrits pour la migration

**État.** Partiel sur `migration-develop` (Backend `2.53.4`, Frontend `3.34.3`, Mobile `3.13.2`) : signature JWT selon la longueur de clé, prix enregistré conservé, filtre sans date prévue, annulation d'une commande dont la sortie est déjà livrée, tri catalogue, stock tontine paginé stable, manques magasin avec totaux, membres et ancienneté. Restent notamment les reçus mobile, la feuille de tournée, les filtres du tableau de bord mobile, le complément à la commande et le prix hors ligne.

**Objectif.** Reprendre les comportements utiles de `main` listés en 2.2, chacun réécrit pour Modulith, le web standalone, le mobile local-first et les PDF Elykia. G1a reste le premier lot : G1b ne commence pas par un correctif qui dépend d'une annulation ou d'un board encore absent.

**Écarts.** Aucun numéro E nouveau. Ce lot ferme la dette de report D1 hors E49–E57.

**Côtés.** Backend, web, mobile. Le renouvellement JWT est backend, avec contrôle login web, mobile et espace client.

**Dépend.** G1a pour l'annulation de commande dont la sortie est livrée, et pour le board de manque dont G1b complète les totaux.

**Changements.** Ceux de la table « À réécrire dans G1b ». Au début du lot, revérifier chaque ligne « déjà équivalent ». Si l'équivalence est fausse, le comportement entre dans G1b, toujours réécrit.

**Migrations.** Aucune reprise de numéro `main`. Une colonne seulement si un comportement retenu l'exige encore, au prochain numéro libre.

**Acceptation.**
- Renouvellement de session : le jeton est signé avec l'algorithme de la clé configurée, plus un `HS256` forcé.
- Édition d'une commande tontine : une ligne inchangée garde son prix enregistré ; une ligne nouvelle suit la grille d'agence.
- Liste des commandes : le filtre « sans date prévue » rend les commandes dont la date est vide.
- Reçu tontine : nom d'article lisible, colonnes stables, une taille de caractères.
- Session close : le tableau de bord mobile se filtre encore ; aucune collecte ordinaire ne s'écrit.

### G2 — Paie : volumes réels, reste du calcul (E16, E17, E48, et la part V2)

**Objectif.** Les gains du jour viennent des ventes et des mises. La rentabilité par agent ne lit plus un coût variable toujours vide.

**Écarts.** E16, E17, E48. Couverture V2 : **V2-P1** porte déjà l'assiette « com » sur la vente validée, « recov » sur la mise, et le statut en attente / acquis. **V2-P2** porte le chef de recouvrement. Ce lot ne refait pas ces règles. Il exige que V2-P1 soit le véhicule de E16 et E17, et ajoute E48 : `BiAgentProfitabilityService` et `/bi/insights` n'affichent un coût variable que si des gains existent ; un mois sans calcul affiche « gains non calculés », pas zéro silencieux.

**Côtés.** Backend, web. Le mobile suit en G4.

**Migrations.** Celles de V2-P1 (`V138` dans le plan V2). Pas de seconde table de gains.

**Acceptation.** Une vente validée alimente le gain du jour sans appel manuel à `/daily-earnings/compute`. `/bi/insights` montre le même coût variable que le cumul du jour. Sans vente, le coût variable n'est pas présenté comme une marge réelle.

### G3 — Paie : gel, préparation, paiement, écrans web (E18, E20, E21, E24, E25, E26, E27)

**Objectif.** Les routes web ouvrent l'écran annoncé. La préparation refuse un mois dont les journées ou les écarts ne sont pas tranchés. Le paiement écrit la dépense salaire. Les bulletins, le livre et le solde de sortie ont un PDF vérifiable. Les gains du jour sont figés à la clôture de journée.

**Écarts.** E18, E20, E21, E24, E25, E26, E27. D3 est prise.

**Côtés.** Backend, web. Le PDF mobile est dans G4.

**Changements.**
- E20 : `/equipe/contracts`, `/equipe/remuneration/daily` et `/equipe/deductions` chargent chacun leur écran.
- E27 : `prepare` liste les `FinanceDay` non arrêtées et les `CashGap` non décidés, et refuse.
- E18 : le passage de `FinanceDay` à clos fige (`FROZEN`) les gains du jour de cette agence. Un recalcul ultérieur ne les modifie plus (`DailyEarningsCalculator` le refuse déjà pour un gain figé). La validation de campagne continue de figer le mois, y compris un gain qui serait resté provisoire. Rouvrir la journée ne défige pas un gain déjà pris dans une campagne validée ; hors campagne validée, la réouverture peut remettre le jour en provisoire pour correction, puis le regel à la clôture suivante.
- Guide : `user-guide/docs/personnel_paie.md` dit aujourd'hui que les gains sont figés à la validation de campagne. Le lot réécrit cette phrase : le jour clos fige le gain du jour ; la campagne validée fige le mois. Même chaîne guide : index RAG, HTML `frontend/src/user-guide/`.
- E26 : le paiement crée la dépense du type salaire semé par `V127`, liée à l'agent et au mois, en plus du mouvement de trésorerie déjà écrit.
- E25 : l'écran des dettes propose « Retenue sur salaire », branché sur `DebtService.settleFromPayroll`.
- E24 : pages avances, prêts, retenues, et assistant `/equipe/exit/:contractId` qui exécute la checklist au lieu de seulement la déclarer.
- E21 : PDF bulletin, livre de paie, solde de tout compte, code `ELY-PAY-…` déjà calculé, contrôle d'authenticité.

**Migrations.** Aucune si les tables `V119`–`V121` suffisent. Une colonne de lien dépense sur `payroll_payment` seulement si `expense_id` manque vraiment : le plan V2 la prévoyait ; vérifier `V121` avant d'ajouter une migration.

**Acceptation.** Ouvrir `/equipe/contracts` montre les contrats, pas l'annuaire. Clôturer la journée : le gain du jour passe à figé, un recalcul ne le change plus. Préparer un mois avec une journée ouverte : refus et liste. Payer un bulletin : une dépense salaire et un mouvement. Télécharger le bulletin : PDF avec le code, vérifiable. Dette retenue sur salaire : le reste de la dette baisse, sans second règlement en espèces. Le guide du personnel décrit le gel à la clôture de journée.

### G4 — Paie mobile (E19, et la part mobile de E21)

**Objectif.** Le téléphone synchronise le miroir de paie et ouvre « Ma rémunération » et « Mon dossier ».

**Écarts.** E19. Reste de E21 côté mobile : consultation du bulletin PDF déjà produit par G3.

**Côtés.** Mobile. Dépend de G2 pour que le miroir ait des montants réels, et de G3 pour que le gain d'un jour clos arrive déjà figé.

**Changements.** Brancher `PayrollMirrorRepository` sur la synchro. Écrans rémunération et dossier. Estimation hors ligne selon V2-P1. Pas de second calcul divergent du serveur. Un gain figé à la clôture s'affiche comme figé.

**Migrations.** SQLite : `v55` du plan V2 si les taux V2 ne sont pas encore là ; sinon la version suivante.

**Acceptation.** Après synchro, le commercial voit le même gain du jour que le web. Hors ligne, l'estimation est marquée comme telle. Le bulletin d'un mois validé s'ouvre. Jour clos : le téléphone montre le gain figé.

### G5 — Suspension, alertes, profil (E22, E23, E28, E29)

**Objectif.** Suspendre un agent coupe aussi la session OAuth2 et clôt l'affectation du compte commercial. Les alertes de contrat arrivent au gestionnaire. `/my-profile` ouvre le dossier.

**Écarts.** E22, E23, E28, E29.

**Côtés.** Backend, web. Le mobile « Mon dossier » est dans G4.

**Changements.**
- E22 : `UserService.setActive(false)` révoque les refresh tokens **et** les autorisations OAuth2 via `OAuth2TokenRevocationHandler`. La suspension ou la sortie clôt `CommercialAccountAssignment` à la date d'effet, sans désactiver le compte `COM…` s'il a encore un titulaire.
- E23 : le scheduler notifie le gestionnaire. Ajouter l'alerte de pièce expirée. Ajouter les statuts `EXPIRING_SOON` et `EXPIRED_NO_DECISION` s'ils manquent encore après contrôle de `StaffContractStatus`.
- E28 : import Excel initial des contrats, `Q-06` du cahier personnel restant une liste à fournir : l'écran accepte le fichier, il n'invente pas les contrats.
- E29 : `/my-profile` ouvre le dossier ; la rémunération reste sur `/my-remuneration`.

**Migrations.** Statuts de contrat seulement s'ils ne sont pas déjà dans le `CHECK` de `V116`.

**Acceptation.** Agent suspendu en mode `HYBRID` : refresh refusé, session OAuth2 refusée. Compte commercial réaffectable le jour même. Alerte J-30 visible dans les notifications, pas seulement dans `staff_alert_log`. `/my-profile` montre l'identité et le contrat.

### G6 — Packs déjà couverts par le plan V2

Aucun nouveau travail. Ces écarts se ferment dans les lots V2 indiqués. Les livrer ici en double ferait deux implémentations.

| Écart | Lot V2 | Couverture |
|---|---|---|
| E01, E02 | **V2-K2** | Entière. Web et mobile dans le même lot, comme le plan V2 l'exige déjà. |
| E03 | **V2-K2** | Entière pour la recopie du pack à la décision. Le producteur de la file est E35, lot G10. |
| E04 | **V2-K4** | Entière, après V2-R1. |
| E05 | **V2-K5**, **V2-K6** | La règle a changé : plus de pack inférieur. V2-K5 livre le complément ou les articles du pack. V2-K6 traite l'insuffisance multi-packs. Rien à ajouter ici. |
| E09 | **V2-K7** | Entière pour les notifications packs et le push client. |
| E14 | **V2-K7** | Partielle. V2-K7 ajoute vie du pack, inscriptions au contrôle, filtre d'opération. Le reste est en G7. |

E06, E07, E11 sont seulement partiels dans V2 : le reliquat est en G7.

### G7 — Packs : reste du parcours v1.0 (E06, E07, E08, E10, E11, E14)

**Objectif.** Ce que le plan d'origine demandait et que ni le code ni un lot V2 ne ferment entièrement.

**Écarts.** E06 (reste), E07, E08, E10, E11, E14 (reste).

**Côtés.** Backend, web, mobile. Dépend de V2-C2 (offre d'édition) et de V2-K2 (adhésion). La remise mobile dépend aussi de G1a (commercial tontine, stock relu) et de V2-K5. Le reçu d'adhésion cite aussi le droit d'entrée quand G16 en a posé un.

**Changements.**
- E08 : à l'adhésion pack, comparer le solde prévisionnel au prix. Le plan d'origine (`RG-12`) refusait ou alertait ; le cahier v3.0 (`RG-28`) dit qu'une adhésion tardive garde la mise normale et que l'écart se comble plus tard. **Retenir v3.0** : ne pas bloquer, afficher le manque. E08 se ferme par cet affichage, pas par un refus.
- E06 reste : la fiche membre, les commandes et les remises web montrent le pack. `TontineMemberRespDto` expose le pack. L'écran de changement de pack appelle l'API déjà présente. Écran des substitutions.
- E07 : écran mobile « Mes packs », membres en retard d'abord. Remise pack sur la fiche mobile, avec la règle V2-K5 (pas d'espèces sous une mise de 200 ; écart éventuel : articles en plus ou compte client).
- E10 : job quotidien ShedLock qui enregistre `tontine_pack_need_snapshot`. L'écran de besoins peut continuer à recalculer à la demande.
- E11 : reçu d'adhésion, reçu de commande et reçu de remise citent le pack, l'économie, et le surplus seulement quand V2-K5 autorise les espèces. Fiche pack PDF. Aucun de ces documents client ne montre la part société (V2-K8).
- E14 reste : export Excel et PDF du tableau de bord packs v1.0, en plus des rapports V2-K7.

**Migrations.** Pas de nouvelle table si `V114` suffit. Le job écrit dans `tontine_pack_need_snapshot`.

**Acceptation.** Adhésion tardive : membre créé, manque visible, mise du pack inchangée et égale à celle de l'offre. Fiche web et fiche mobile montrent le même pack. « Mes packs » liste d'abord un membre en retard. Reçu de remise d'un pack à mise 100 : pack cité, pas de ligne d'espèces, pas de part société. Job du lendemain : une ligne de besoin par article, rejeu sans doublon (`uq_tontine_pack_need_snapshot`, en tenant compte de `V115` sur les nuls).

### G8 — Clients, secrétaire, saisie web (E30, E31, E32, E33, E34, E41)

**Objectif.** Les mêmes règles de validation s'appliquent à l'inscription espace client, à l'activation et à la vérification secrétaire. Le téléphone signale un renouvellement local refusé. Un client rejeté ne crée plus de commande tant que son dossier n'a pas été revu et accepté.

**Écarts.** E30, E31, E32, E33, E34, E41. D2 est prise.

**Côtés.** Backend, web, mobile, espace client.

**Changements.**
- E30 : `CustomerRegistrationService` appelle `ClientValidationRulesService` (âge, préfixes, numéros génériques paramétrés), plus seulement `requireTogoMobile` et l'âge figé à 18.
- E33 : la vérification secrétaire qui active un client rejoue `validateForRegistrationActivation`.
- E32 : le mobile envoie `X-Local-Renewal-Attempt-Id` quand un renouvellement local est suivi d'une opération.
- E31 : un client `ARCHIVED` déjà en SQLite est retiré, pas seulement ignoré à l'upsert.
- E34 : l'adhésion web ne garde pas un `clientId` numérique libre ; la recherche reste le seul choix. Le serveur refuse déjà un client non actif.
- E41, blocage : `assertCanCreateOrder` refuse `REJECTED` même si `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION` est vrai. Le paramètre continue de ne régler que `PENDING`. Chemins couverts, tous via `OrderService.createOrder` : création web staff, `CustomerPortalService.submitOrder`, `MobileSyncPushService`. `resolveClientForOrderSubmission` refuse déjà un rejeté côté espace client ; le garde serveur reste la règle, y compris si un autre appelant apparaît. La commande tontine (`TontineDeliveryService`) n'est pas une commande de vente ; la section 4 la laisse hors vérification secrétaire, comme le plan d'évolutions.
- E41, revue : `POST /api/v1/clients/secretary-verification/{clientId}/review`, droit `ROLE_VERIFY_CLIENT`. Corps : issue `PENDING` ou `VERIFIED`, motif obligatoire. Un dossier qui n'est pas `REJECTED` est refusé. `VERIFIED` rejoue `validateForRegistrationActivation` (E33). L'écran **Clients à vérifier** ajoute le filtre Rejetés, l'action **Rouvrir** et l'action **Accepter après revue**.
- E41, trace : table d'historique de vérification (client, acteur, date, statut avant, statut après, motif). `verify` et `reject` y écrivent aussi, pour que la revue ne soit pas la seule ligne. `client_status_history` reste l'historique d'activation ; il ne remplace pas cette trace.

**Migrations.** Prochain numéro libre après les réservations V2 (`V145` si `V135`–`V144` sont pris) : historique de vérification secrétaire. Catalogue IA si la table est interrogeable ; sinon la laisser hors whitelist, comme les journaux techniques.

**Acceptation.** Préfixe retiré du paramétrage : l'inscription espace client est refusée par le serveur, comme l'écran. Activation secrétaire d'une fiche sans pièce valide : refus. Renouvellement local refusé puis vente déjà saisie : anomalie `V112` créée. Client archivé : absent de la fiche mobile après synchro. Client rejeté, saisie avant vérification autorisée : création web, espace client et synchro mobile refusées, message de rejet. Revue sans motif : refus. Revue `VERIFIED` par un compte `ROLE_VERIFY_CLIENT` : commande à nouveau possible, ligne d'historique visible. Un commercial sans ce droit ne rouvre pas le dossier.

### G9 — Espace client tontine (E12, E13, E40)

**Objectif.** La jauge et l'estimation suivent le pack et la durée réelle de session, pas un plafond de 10 mois ni le seul calendrier.

**Écarts.** E12, E13, E40.

**Côtés.** Espace client. Le backend expose déjà la progression pack (`/api/v2/tontine/packs/tracking` côté personnel) ; ajouter la lecture client sans coût ni marge, et sans aucune part société (plan V2 §5.9, lot V2-K8).

**Acceptation.** Session du 1er janvier au 30 novembre : l'estimation d'adhésion compte 11 mois. Membre pack à mi-parcours : la jauge suit le net sur le prix du pack, pas le temps écoulé. Statut `READY` : libellé français, pas le code brut. Version bureau et téléphone.

### G10 — Tontine mobile et file d'adhésion (E15, E35, E36, E37, E38, E39)

**Objectif.** Le téléphone fait ce que le web v2 fait déjà : demander l'annulation d'une collecte, solder sans livraison, voir les rejets de synchro, lire la grille de prix. L'espace client passe par la file de demandes.

**Écarts.** E15, E35, E36, E37, E38, E39. D4 est prise.

**Côtés.** Mobile, web, espace client, backend.

**Dépend.** G16 pour afficher et encaisser le droit d'entrée de la source espace client. G10 peut livrer la file d'abord si G16 n'est pas encore là, avec un droit d'entrée à 0.

**Changements.**
- E15 : l'écran de collecte mobile affiche la date de cotisation et la date de réception, déjà stockées depuis SQLite `v48`.
- E36, E37 : actions mobile, mêmes API que le web. Livrer avec le web seulement si un écart d'écran web apparaît ; aujourd'hui le web a déjà la file et le solde.
- E38 : consultation mobile de `tontine_sync_rejection`, en plus de la liste générique.
- E39 : la commande mobile lit la grille tontine de l'agence, comme le web. Le serveur reste le contrôle à la remise.
- E35 : `CustomerPortalService.joinTontineSession` appelle `TontineMembershipRequestService.submit`, plus `registerMember`. Pour un pack, la mise est celle de l'offre (`CH-03` A) ; `proposedAmount` ne sert qu'à la formule libre. Le pack est enregistré sur la demande (colonne à ajouter si `V114` ne l'a pas). L'écran web **Demandes d'adhésion** affiche le pack, la source espace client, et le droit d'entrée G16. La décision crée le membre, recopie le pack (E03) et n'encaisse le droit d'entrée qu'une fois, selon G16. Une demande refusée ne crée pas de membre. L'adhésion directe staff (web et mobile) reste une inscription staff, hors file, avec le droit d'entrée source Staff.

**Acceptation.** Collecte saisie un jour et reçue un autre : les deux dates restent visibles sur le téléphone après synchro. Commercial hors ligne : demande d'annulation en file, visible sur le web après synchro. Membre soldé sans livraison depuis le téléphone : même statut que depuis le web. Commande mobile d'un article : prix de la grille d'agence. Parcours client : la demande apparaît dans la boîte web avec le pack choisi ; aucun membre n'est créé avant la décision.

### G16 — Droit d'entrée tontine par session et par source

**Objectif.** Chaque session porte un montant d'adhésion Staff et un montant d'adhésion espace client. Les parcours d'inscription lisent le montant de leur source. La caisse l'enregistre à part de la mise. Le métier peut rendre l'adhésion gratuite pour une session : le tarif de la source vaut `0`, et l'inscription passe sans paiement d'adhésion.

**Écarts.** Aucun numéro E. Exigence nouvelle liée à D4.

**Côtés.** Backend, web admin, inscription staff web et mobile, espace client, file de demandes, caisse.

**Décision.** Le propriétaire a confirmé que le montant de l'adhésion est ce droit d'entrée tontine, distinct de la mise et du frais d'adhésion crédit. Voir section 2.4. Il a aussi demandé que le métier puisse décider, pour une session, que l'adhésion est gratuite.

**Adhésion gratuite.** Pour une source, le tarif `0` veut dire adhésion gratuite. Les deux sources se règlent séparément : Staff peut être gratuit pendant que l'espace client paie, ou l'inverse. Quand le tarif de la source vaut `0` :
- aucun écran ne demande un paiement d'adhésion ;
- aucun contrôle ne bloque l'inscription faute de paiement d'adhésion ;
- aucune écriture de caisse d'adhésion n'est créée.
La mise, elle, reste due selon les règles de cotisation. La gratuité ne porte que sur le droit d'entrée.

**Changements.**
- Backend : sur `tontine_session`, `membership_fee_staff` et `membership_fee_customer_space`, `numeric(19,2)`, défaut `0`, `CHECK` `>= 0`. Lecture à l'inscription. Si le tarif de la source est supérieur à `0`, le serveur refuse un montant déclaré différent de ce tarif, comme `CustomerAdhesionRequestService` refuse déjà un frais crédit inexact. Si le tarif vaut `0`, le serveur accepte l'inscription sans montant d'adhésion, refuse un paiement d'adhésion non nul, et n'écrit pas de caisse d'adhésion.
- Web admin : création et modification de session, deux champs « Montant d'adhésion — inscription interne » et « Montant d'adhésion — espace client ». Saisir `0` rend cette source gratuite ; l'écran le dit (« Adhésion gratuite »). Une session déjà commencée : le gestionnaire peut encore corriger le tarif ; les membres déjà inscrits gardent le montant figé sur leur fiche.
- Inscription staff web et mobile : si le tarif Staff est supérieur à `0`, afficher ce tarif, le faire confirmer, l'enregistrer sur le membre (`membership_fee_amount`, `membership_fee_source`). Si le tarif Staff vaut `0`, l'inscription se fait sans invite de paiement, sans contrôle bloquant et sans écriture de caisse ; le membre porte un droit d'entrée à `0`. Hors ligne, le mobile copie les deux tarifs avec la session et applique la même règle gratuite sans attendre le serveur.
- Espace client : si le tarif espace client est supérieur à `0`, l'écran d'adhésion l'affiche, distinct de la mise, et la demande porte ce montant. Le paiement initial éventuel reste la première cotisation ; le droit d'entrée est une ligne à part, Mobile Money ou déclaration, selon le mode déjà ouvert pour la tontine. Si le tarif vaut `0`, l'écran ne demande aucun paiement d'adhésion, la demande part sans ce paiement, et aucun contrôle ne la bloque pour ce motif.
- File : si le tarif espace client est supérieur à `0`, la décision n'accepte que si le droit d'entrée exigé est déclaré ou encaissé. Si le tarif vaut `0`, l'approbation crée le membre sans paiement d'adhésion, sans contrôle bloquant et sans écriture de caisse. Un rejet de demande n'encaisse rien.
- Comptabilité : un tarif supérieur à `0` s'encaisse dans le registre de caisse commercial, catégorie distincte de `TONTINE` et de `ADHESION` crédit. Ne pas gonfler `FinanceDaySheet.tontineAmount` ni `adhesionAmount` (ce dernier reste le frais crédit). Ajouter `tontine_membership_fee_amount` sur la feuille de journée, web et mobile. Un tarif à `0` n'ajoute aucune ligne de caisse et laisse `tontine_membership_fee_amount` à `0`. Le reçu d'adhésion (G7 / E11) montre le droit d'entrée s'il est non nul, avec le code d'authenticité déjà prévu pour ce reçu.
- Ce montant n'augmente pas `totalContribution`, ni `availableContribution`, ni la part société.

**Migrations.** Même prochain numéro libre que G8, ou le suivant : colonnes de session, colonnes membre, colonne de feuille de journée. SQLite : prochaine version après celles de V2 et G4. Catalogue IA : colonnes de session et de membre.

**Acceptation.** Session à 0 / 0 : le web admin affiche l'adhésion gratuite pour les deux sources. L'inscription staff web, l'inscription staff mobile y compris hors ligne, la demande espace client et l'approbation de la file passent sans invite de paiement d'adhésion, sans contrôle bloquant et sans écriture de caisse. Session à 500 Staff et 300 espace client : l'écran staff exige 500, l'espace client affiche 300, la file montre 300. Un client qui déclare 500 est refusé. Après acceptation, le membre porte 300, la mise reste la mise, la feuille de journée montre 300 hors cotisation tontine et hors adhésion crédit. Session à 0 Staff et 300 espace client : l'inscription staff passe sans paiement d'adhésion ; la demande client reste soumise au tarif 300. Mobile hors ligne : le tarif Staff copié est celui de la session, y compris `0`.

### G11 — Substituts d'articles (E42, E43, E44, E45)

**Objectif.** Le téléphone a les substituts, y compris hors ligne, et la disponibilité tontine lit le stock tontine.

**Écarts.** E42, E43, E44, E45.

**Côtés.** Mobile, backend. Le web et l'espace client proposent déjà un remplaçant.

**Changements.**
- E42 : la synchro v2 remplit `article_substitutes`. `replaceLocalSubstitutes` est appelé à l'hydratation.
- E43 : le sélecteur tontine mobile propose le substitut, comme le web.
- E44 : `findTontineAvailableSubstitutes` lit le stock tontine du commercial, pas `articles.stockQuantity`.
- E45 : les JPQL de réassort et de BI qui lisent encore `stockQuantity` passent au stock d'agence ou commercial, ou sont documentés comme lecture d'historique si la colonne n'est plus la source. `ArticleStockQuantityUsageTest` ne voit pas le JPQL : ajouter le contrôle.

**Acceptation.** Après synchro, un article en rupture sur le téléphone propose le même substitut que le web. Hors ligne, la table locale n'est pas vide si la dernière synchro l'a remplie. Sélecteur tontine : la quantité proposée suit le stock tontine. Requête de réassort : plus de lecture de `articles.stock_quantity` comme disponible.

### G12 — Extourne du crédit échu (E46)

**Objectif.** Annuler une remise déjà livrée défait aussi l'imputation du crédit échu.

**Écarts.** E46. Dépend de G1a / E49 : sans annulation de remise livrée, l'extourne n'a pas de déclencheur.

**Côtés.** Backend, web, mobile.

**Acceptation.** Remise qui impute un crédit échu, puis annulation de cette remise : le crédit retrouve son reste, l'imputation est extournée une seule fois, le web et le mobile montrent le crédit de nouveau ouvert.

### G13 — Synthèse de clôture d'exercice (E47)

**Objectif.** L'écran `/finance/year-end` affiche `GET /api/v1/pilotage/insights/year-end-readiness`.

**Écarts.** E47.

**Côtés.** Web. L'API existe.

**Acceptation.** Gestionnaire : la page montre dettes du personnel, avoirs, soldes clients, compteurs archivés, pour son agence. Un profil sans droit paie ne voit pas les montants de paie.

### G14 — Mobile ventes, stock, portefeuille, synchro (E58, E59, E60, E63, E64, E65)

**Objectif.** Le téléphone suit le stock continu, le paramètre de distribution par commande, et le dossier en consultation seule. Les façades héritées et le repli de synchro v1 restent bornés.

**Écarts.** E58, E59, E60, E63, E64, E65.

**Côtés.** Mobile. Le web applique déjà `SALE_DISTRIBUTION_ORDER_ONLY` et le portefeuille.

**Changements.**
- E58 : modification de distribution mobile sur le prix enregistré et le stock continu, plus `stockQuantity` ni le seul prix catalogue.
- E63 : table locale des positions continues, appel de `GET /api/v2/commercial-stocks/positions`.
- E64 : si le paramètre est vrai, `new-distribution` est fermée sur le mobile comme sur le web.
- E65 : `assignmentStatus` synchronisé ; dossier `INACTIVE` consultable, sans nouvelle opération hors ligne.
- E59 : le mobile passe aux API v2 des demandes et retours. Les façades `/api/stock-requests` et `/api/stock-returns` ne restent pas un chemin d'écriture.
- E60 : pas de seconde écriture quand la synchro v2 répond. Le repli legacy d'initialisation est retiré au lot G17 : un serveur sans `/api/v2/mobile/sync` est une erreur, pas un second processus.

**Acceptation.** Paramètre de distribution par commande actif : le web et le mobile refusent la distribution directe. Dossier inactif : visible, vente refusée hors ligne. Stock commercial : la quantité mobile égale la position continue du serveur après synchro.

### G15 — Agence, lien OAuth2, site (E61, E62, E66)

**Objectif.** Le gestionnaire choisit l'agence de travail. La fiche utilisateur peut retirer le lien OAuth2. Le site lit la charte.

**Écarts.** E61, E62, E66.

**Côtés.** Web, site. Backend déjà présent pour le branding et `DELETE …/oauth2-link`.

**Acceptation.** Gestionnaire de deux agences : le sélecteur de coque change les listes stock et tontine. Retrait du lien OAuth2 : la fiche le propose, l'appel part, une nouvelle connexion SSO recrée le lien. Site : le nom affiché vient de `/api/public/company/branding`.

### G17 — Retrait du stock legacy mobile (catalogue, stock unique, magasin)

**Objectif.** Le téléphone n'a plus qu'un stock commercial continu, séparé par activité, et un seul disponible magasin. Le catalogue ne porte plus la quantité vendable. L'initialisation legacy ne réécrit plus les stocks.

**Écarts.** Audit mobile du 28 décembre 2026, hors E01–E66. Décision propriétaire : plus de repli legacy silencieux, plus de colonnes doubles.

**Côtés.** Mobile, et lecture serveur du stock tontine encore servie par `GET /api/v1/tontines/stock`.

**Changements.**
- L'init ne retombe plus sur `initSteps`. `initializeArticles` ne force plus `stockQuantity: 0`. `calculateAndUpdateStocks` ne réécrit plus le catalogue. `refreshCommercialStockPage` n'enregistre plus des articles à quantité 0.
- `GET /api/v2/commercial-stocks/positions` alimente `commercial_stock_items`. Chaque lecture et écriture filtre `activityType` (`CREDIT` ou `TONTINE`). Le remplacement du stock d'une activité n'efface pas l'autre.
- La tontine mobile lit et décrémente le stock continu `TONTINE`, plus `tontine_stocks`.
- Le retour de stock choisit parmi `commercial_stock_items`, pas le catalogue.
- Les demandes et retours crédit passent par `/api/v2/commercial-stock-requests` et `/api/v2/commercial-stock-returns`.
- Les écrans de vente, sélecteur, substituts et « Mon Stock » lisent `commercial_stock_items.quantityRemaining`. `articles.stockQuantity` n'est plus une source.
- Le disponible magasin est `warehouseAvailableQuantity`. `warehouseStock` n'est plus alimenté depuis le stock en main. Le refresh catalogue écrit les colonnes magasin v43. La recherche des demandes et retours ne rend que les articles `ENABLED`.

**Acceptation.** Après synchro, une vente crédit ne voit pas le stock tontine, et une remise tontine ne voit pas le stock crédit. Le catalogue Articles affiche le disponible magasin, pas une quantité commerciale. Un article désactivé n'apparaît pas dans le sélecteur de demande. Si la synchro v2 est indisponible, l'initialisation s'arrête avec une erreur.

---

## 4. Hors lots — points intentionnels ou différés

Repris de la section 4 de l'audit. Ils ne sont pas des lots.

- Doublons clients, lot 2.3, optionnel.
- Nettoyage `@Deprecated` après mise en production, sauf le stock et le catalogue mobile : le lot G17 retire ces chemins, sans repli.
- Clôture d'exercice, lots 2 à 8.
- Déploiement multi-serveurs après le lot 1.
- `UI_NAVIGATION_V2` désactivé par défaut.
- Rattrapage de cotisation après clôture : règle assumée de la refonte, différente de `main`. D1 confirme qu'on ne reporte pas ce comportement.
- Maquettes d'étape 0 non produites.
- Vérification secrétaire avant adhésion ou commande tontine : hors lot du plan d'évolutions. E41 ne l'étend pas.
- Fin de session au 31 décembre : hors lot.
- Espace client sans écran de livraison ni de crédit échu.
- Catalogue commun, multi-packs, inscription par le chef de recouvrement, base crédit / comptant, mise à 100, surplus selon la mise : plan V2, pas cet audit.
- Commission sur vente validée et non-cumul des retards : plan V2. L'absence d'assiette réelle reste E16, lot G2.
- Elykia IA, lot 3 de l'interface.
- Caisse comptant sur le mobile : hors périmètre du plan stock.
- CI, OAuth des routes publiques, pré-déploiement, Java 25, Modulith.
- Frais d'adhésion crédit (`ClientAdhesion`) : hors G16. Ce n'est pas le droit d'entrée tontine.

Le surplus espèces n'est plus « hors lot » : voir plan V2, V2-K5. Il reste hors **ce** plan d'audit.

---

## 5. Traçabilité E01–E66

| Écart | Lot | Note |
|---|---|---|
| E01 | V2-K2 | Entier |
| E02 | V2-K2 | Entier, avec le web |
| E03 | V2-K2 | Recopie du pack ; file = E35 |
| E04 | V2-K4 | Entier |
| E05 | V2-K5 | Règle V2, plus le défaut pack inférieur |
| E06 | V2-K2, V2-K5, **G7** | Changement de pack et remise V2 ; fiche, DTO, substitutions en G7 |
| E07 | **G7** | Absent des lots V2 nommés |
| E08 | **G7** | Affichage du manque, pas un refus (cahier v3.0) |
| E09 | V2-K7 | Entier |
| E10 | **G7** | Job quotidien |
| E11 | **G7** | Reçus et fiche pack ; droit d'entrée si G16 non nul |
| E12 | **G9** | |
| E13 | **G9** | |
| E14 | V2-K7, **G7** | Exports v1.0 en G7 |
| E15 | **G10** | Deux dates à l'écran de collecte mobile |
| E16 | V2-P1, **G2** | V2 porte le calcul ; G2 exige qu'il soit le véhicule |
| E17 | V2-P1, **G2** | |
| E18 | **G3** | D3 : gel à la clôture de `FinanceDay` ; guide aligné |
| E19 | **G4** | V2-P1 ne livre pas l'écran |
| E20 | **G3** | |
| E21 | **G3**, **G4** | PDF web puis mobile |
| E22 | **G5** | |
| E23 | **G5** | |
| E24 | **G3** | |
| E25 | **G3** | |
| E26 | **G3** | |
| E27 | **G3** | |
| E28 | **G5** | |
| E29 | **G5** | |
| E30 | **G8** | |
| E31 | **G8** | |
| E32 | **G8** | |
| E33 | **G8** | |
| E34 | **G8** | |
| E35 | **G10**, **G16** | D4 : file ; droit d'entrée en G16 |
| E36 | **G10** | |
| E37 | **G10** | |
| E38 | **G10** | |
| E39 | **G10** | |
| E40 | **G9** | |
| E41 | **G8** | D2 : rejet bloque la création ; revue `ROLE_VERIFY_CLIENT` |
| E42 | **G11** | |
| E43 | **G11** | |
| E44 | **G11** | |
| E45 | **G11** | |
| E46 | **G12** | Après E49 |
| E47 | **G13** | |
| E48 | **G2** | Après E16 |
| E49 | **G1a** | Réécrit, pas cherry-pick |
| E50 | **G1a** | |
| E51 | **G1a** | |
| E52 | **G1a** | |
| E53 | **G1a**, **G1b** | Board en G1a ; totaux, ancienneté, membres en manque en G1b |
| E54 | **G1a** | Consentement du jour inclus |
| E55 | **G1a** | |
| E56 | **G1a** | |
| E57 | **G1a** | |
| E58 | **G14** | |
| E59 | **G14**, **G17** | Réécriture mobile vers les API v2 |
| E60 | **G14**, **G17** | Plus de repli d'initialisation legacy |
| E61 | **G15** | |
| E62 | **G15** | |
| E63 | **G14** | |
| E64 | **G14** | |
| E65 | **G14** | |
| E66 | **G15** | |

Correctifs `main` hors E : **G1b**, selon la section 2.2. Droit d'entrée tontine : **G16**.

Ordre approuvé : **G1b** ; **L1** ; **L2** ; **L3** ; **L4** ; lots fonctionnels **G2–G16** encore ouverts ; lots **V2-C1 à V2-K8** ; **L-PURGE**.

### L1 — Caisse et journée par agence (C1, C2, C3, I12, I13)

**Objectif.** Le recouvrement et la journée suivent `FinanceDay` et `/api/v2/finance`. `AccountingDay` n'est plus unique par date, et le téléphone ne déclare plus une caisse toujours ouverte.

**Changements.** Recouvrement : `FinanceDayService.ensureWritable` sur l'agence et la date, plus d'écriture `DailyAccountancy` sur la mise. Cron `AccountingDay` arrêté. Contrainte unique globale retirée. TFJ et opération journalière ne ferment plus la caisse legacy. Mobile : lecture de l'état de journée v2.

**Acceptation.** Deux agences peuvent avoir une journée le même jour. Une mise refusée si la journée d'agence est close. Le TFJ ne appelle plus `/api/v1/cash-desks/close`.

### L2 — Stock unique, catalogue et magasin (C4, C5, C10, I2, audit stock mobile)

**Objectif.** Un seul circuit de stock commercial et un seul disponible magasin. Le catalogue ne porte plus la quantité vendable.

**Changements.** Boards et API v2 pour sorties et retours, y compris tontine. Vente web et mobile lisent `/api/v2/commercial-stocks/positions` avec `activityType`. Tontine mobile hors `TontineStock`. Plus de repli d'init `stockQuantity: 0`. `warehouseAvailableQuantity` seul. `LegacyStockShadowSync` défaut `false`.

**Acceptation.** Une vente crédit ne voit pas le stock tontine. Un article désactivé n'entre pas dans une demande. La synchro v2 indisponible arrête l'initialisation.

### L3 — Sync mobile v2 et garde-fous terrain (C6, C7, C11, I3, I4)

**Objectif.** Un seul chemin de synchro. Pas de `id_mappings` au runtime v2. Distribution directe et dossier inactif suivent le web.

**Acceptation.** Un 404 v2 ne laisse pas une partie des agrégats en v1. `SALE_DISTRIBUTION_ORDER_ONLY` ferme `new-distribution`. Un dossier `INACTIVE` reste consultable sans nouvelle opération hors ligne.

### L4 — Multi-agence, commercial client, politique V3 et espace client (I1, I8, I9, I11, C8, C9)

**Objectif.** L'agence de travail est choisie. Les lectures client utilisent les username commerciaux. La part société est V3. L'adhésion espace client passe par la file. Le JSON client ne porte plus la part société.

**Acceptation.** Une écriture sans agence est refusée. `POST /api/customer/tontine/join` crée une demande, pas un membre. Aucun DTO client ne contient `societyShare`.

### L-PURGE — Code mort et `@Deprecated forRemoval` (N1–N10)

**Objectif.** Retirer le code mort après L1–L4. Les endpoints v1 encore appelables par un ancien APK (N3, N4, I12) restent signalés pour un contrôle final avant fusion.

**Acceptation.** Plus d'appel client vers les endpoints retirés. Les endpoints APK restent listés tant que le contrôle terrain n'est pas fait.
