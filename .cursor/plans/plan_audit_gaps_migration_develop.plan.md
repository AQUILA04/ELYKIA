---
name: Plan des écarts d'audit — migration-develop face à main
overview: Plan d'implémentation des 66 écarts E01–E66 relevés par l'audit du 28 décembre 2026 sur migration-develop f0a05d160. Les écarts déjà couverts par le plan V2 personnel et packs sont renvoyés à ce plan. Les correctifs de main absents sont isolés pour que le propriétaire décide d'un report ciblé ou d'un report de tout main.
status: Proposition — plan seulement, aucun code d'implémentation.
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
> Ce plan **ne remplace pas** [`.cursor/plans/plan_v2_personnel_packs.plan.md`](plan_v2_personnel_packs.plan.md). Quand un écart est déjà entièrement dans un lot V2, ce plan le cite et ne le redécrit pas.

---

## Sommaire

1. [Relecture de l'audit contre le code](#1-relecture-de-laudit-contre-le-code)
2. [Décisions préalables](#2-décisions-préalables)
3. [Lots](#3-lots)
4. [Hors lots — points intentionnels ou différés](#4-hors-lots--points-intentionnels-ou-différés)
5. [Traçabilité E01–E66](#5-traçabilité-e01e66)

---

## 1. Relecture de l'audit contre le code

Contrôles refaits sur l'arbre de la branche (code applicatif identique à `f0a05d160`). Les constats suivants tiennent :

- E20 : `staff.routes.ts` envoie `/equipe/contracts` vers `StaffDirectoryComponent`, et `/equipe/remuneration/daily` ainsi que `/equipe/deductions` vers `PayrollRunsComponent`.
- E41 : `ClientSecretaryVerificationGuard.assertCanCreateOrder` sort dès que `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION` est vrai, sans regarder le rejet. `assertCanValidateOrSell` bloque bien `PENDING` et `REJECTED`.
- E49 : `V061` pose le droit ; aucun contrôleur `cancel-delivered`.
- E50 : `TontineSaleService.recordInitialRecovery` enregistre `RecoverySource.INITIAL_SALE`. Le troisième indicateur vaut `true`, donc `publishesCommercialDailyReport` est vrai hors vente comptant, et `CreditRecoveryApplicationService` publie `CreditCollectionEvent`.
- E51 : `TontineDeliveryService` ligne 382 pose `client.getCollector()`.
- E16 / E19 : `PayrollMirrorRepository` n'est injecté que dans son spec.
- E05 : `packInsufficientMode()` n'a pas d'appelant hors de sa définition.
- E27 : `PayrollRunService.prepare` ne lit ni `FinanceDay` ni `CashGap`.
- E33 : `ClientSecretaryVerificationService` passe le statut à `VERIFIED` sans appeler `validateForRegistrationActivation`, alors que `ClientRegistrationAdminService` l'appelle.
- E40 : `tontine-join.page.ts` plafonne `remainingSessionMonths` à 10 ; `tontine-detail.page.ts` divise encore par 10.
- E42 : `replaceLocalSubstitutes` n'est appelé nulle part.
- E57 : le mobile appelle `refreshTontineStocksPage`, pas une relecture de toutes les pages.
- `origin/main` a bien **134** commits absents de `migration-develop`, dont 84 hors fusions.

**Écart de formulation, pas de fond.** L'audit dit que `INITIAL_SALE(false, false, true)` « publie l'événement » et que `publishesCommercialDailyReport` « renvoie vrai dès que la vente n'est pas au comptant ». La seconde phrase est juste seulement parce que le troisième indicateur est vrai. Le correctif de `main` (`2141292c5`) reste le bon report : la remise tontine ne doit plus publier ce recouvrement.

**Non rejugé un par un.** Les équivalences citées par l'audit (verrou de remise, demi-gros, articles à l'initialisation, JWT de renouvellement) n'ont pas été rouvertes. Si un lot G1 constate qu'une équivalence est fausse, le correctif de `main` correspondant rejoint G1.

**V2 et l'audit.** L'audit classe le surplus espèces en section 4, parce que le défaut du plan d'origine était le compte client. Le plan V2 a depuis retenu les espèces à partir d'une mise de 200. Ce n'est pas un 67ᵉ écart : c'est le lot **V2-K5**.

---

## 2. Décisions préalables

| Décision | Pourquoi elle bloque | Défaut proposé tant qu'elle n'est pas prise |
|---|---|---|
| **D1 — Report de `main`.** Reporter seulement E49–E57, ou les 84 commits hors fusion de `main` absents de `migration-develop`. | Un report total mélange des correctifs utiles (tournée, reçus, filtres) et des règles que la refonte a volontairement changées (rattrapage après clôture). Un report ciblé laisse ces autres correctifs hors de la branche. | Le lot G1 décrit le report **ciblé** E49–E57. La liste de la section 2.1 est jointe pour que le propriétaire tranche. Rien n'est fusionné depuis `main` dans cette PR de plan. |
| **D2 — E41.** Un client rejeté par le secrétariat peut-il encore faire créer une commande quand la saisie avant vérification est autorisée ? | Le code de création et le message de rejet se contredisent. | Aucun défaut d'implémentation. Le lot G8 attend la décision. |
| **D3 — E18.** Gel des gains à la clôture de `FinanceDay` (plan d'origine) ou à la validation de campagne (guide et code actuels) ? | Les deux textes ne disent pas la même chose. | Le lot G3 suit le **plan d'origine** : gel à la clôture de journée, la validation de campagne figeant ensuite le mois. Si le propriétaire retient le guide, E18 sort du lot. |
| **D4 — E35.** L'espace client doit-il repasser par la file de demandes, ou l'adhésion directe actuelle est-elle conservée ? | Le plan de refonte lot 10 décrit la file ; le code adhère directement et transmet déjà le pack. | Le lot G10 rétablit la file, parce que c'est le parcours écrit. Si le propriétaire conserve l'adhésion directe, E35 se réduit à l'écran web de file, qui peut rester vide. |

### 2.1 Correctifs de `main` hors E49–E57, pour la décision D1

Présents sur `main`, absents de `migration-develop`, non retenus comme cassant une évolution de la migration. Le propriétaire dit s'ils entrent dans un report complet.

- Reçus mobile : nom complet des articles, colonnes fixes, une seule taille de caractères.
- Consentement du jour avant changement de date de livraison.
- Feuille de tournée tontine et reliquat imprimé.
- Filtres du tableau de bord tontine mobile après clôture.
- Commandes sans date prévue, prix de commande conservé, collectes envoyées avant la commande, plafond après complément.
- Annulation d'une commande dont la sortie est déjà livrée (distinct de E52, qui est l'annulation elle-même).
- Manque magasin : séparation du total et des demandes non livrées, ancienneté, membres en manque (le board et le calcul par date sont E53).
- Fiches PDF de sortie tontine, commandes liées au détail, tri des membres livrés.
- Sérialisation d'une collecte liée à une commande.
- Stock tontine paginé à l'initialisation, tri stable.
- JWT de renouvellement : l'audit le compte comme déjà équivalent sur la migration ; à revérifier si D1 est un report complet.
- CI Maven / 429, commits de version, skills.

Les règles que l'audit dit déjà équivalentes sur la migration (verrou de remise concurrente, demi-gros, articles de commande à l'initialisation, livraison partielle des sources, réservations magasin) ne sont pas dans cette liste.

---

## 3. Lots

Ordre : d'abord ce qui bloque la remise, la caisse et la paie, puis les parcours packs déjà planifiés en V2, puis le reste. Un lot qui touche le web et le mobile les livre ensemble.

### G1 — Correctifs de `main` qui cassent la migration (E49–E57)

**Objectif.** Remettre sur `migration-develop` les comportements de production dont l'absence casse la remise tontine, la caisse, le stock ou le crédit. Ne pas rejouer les fichiers Flyway de `main` : `V054`, `V055`, `V058`, `V059`, `V061` et `V062` sont déjà sur la migration. Reporter le **code** et les écrans.

**Écarts.** E49, E50, E51, E52, E53, E54, E55, E56, E57.

**Côtés.** Backend, web, mobile.

**Changements.**
- E51 d'abord : la commande et la remise lisent `delivery.commercialUsername`, puis `client.tontineCollector`, puis `client.collector` seulement si les deux premiers sont vides. Même résolution à la création de la vente tontine.
- E50 : la remise tontine n'émet plus `CreditCollectionEvent`. La vente comptant continue. L'annulation ne retire un recouvrement du rapport que s'il y figure encore.
- E49 : `POST …/cancel-delivered`, droit déjà en `V061`, extourne vente, stock, reliquat, rapport. Écran web. Le mobile réaligne la remise locale si le serveur n'a plus de commande ouverte.
- E52 : annulation d'une commande non remise, droit `V055`, détachement de la demande de stock, web et mobile.
- E54 : `PATCH` de la seule date prévue, trace `V059`, web et mobile. Le consentement du jour avant ce changement, présent sur `main`, part avec ce lot parce que l'écran mobile de date en dépend.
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
- Si D1 devient « tout main », ce lot s'élargit à la section 2.1, en écartant les règles que la refonte a volontairement changées (section 4).

### G2 — Paie : volumes réels, reste du calcul (E16, E17, E48, et la part V2)

**Objectif.** Les gains du jour viennent des ventes et des mises. La rentabilité par agent ne lit plus un coût variable toujours vide.

**Écarts.** E16, E17, E48. Couverture V2 : **V2-P1** porte déjà l'assiette « com » sur la vente validée, « recov » sur la mise, et le statut en attente / acquis. **V2-P2** porte le chef de recouvrement. Ce lot ne refait pas ces règles. Il exige que V2-P1 soit le véhicule de E16 et E17, et ajoute E48 : `BiAgentProfitabilityService` et `/bi/insights` n'affichent un coût variable que si des gains existent ; un mois sans calcul affiche « gains non calculés », pas zéro silencieux.

**Côtés.** Backend, web. Le mobile suit en G4.

**Migrations.** Celles de V2-P1 (`V138` dans le plan V2). Pas de seconde table de gains.

**Acceptation.** Une vente validée alimente le gain du jour sans appel manuel à `/daily-earnings/compute`. `/bi/insights` montre le même coût variable que le cumul du jour. Sans vente, le coût variable n'est pas présenté comme une marge réelle.

### G3 — Paie : gel, préparation, paiement, écrans web (E18, E20, E21, E24, E25, E26, E27)

**Objectif.** Les routes web ouvrent l'écran annoncé. La préparation refuse un mois dont les journées ou les écarts ne sont pas tranchés. Le paiement écrit la dépense salaire. Les bulletins, le livre et le solde de sortie ont un PDF vérifiable.

**Écarts.** E18 (sous réserve de D3), E20, E21, E24, E25, E26, E27.

**Côtés.** Backend, web. Le PDF mobile est dans G4.

**Changements.**
- E20 : `/equipe/contracts`, `/equipe/remuneration/daily` et `/equipe/deductions` chargent chacun leur écran.
- E27 : `prepare` liste les `FinanceDay` non arrêtées et les `CashGap` non décidés, et refuse.
- E18 : si D3 retient le plan, le passage de `FinanceDay` à clos fige les gains du jour. La validation de campagne continue de figer le mois.
- E26 : le paiement crée la dépense du type salaire semé par `V127`, liée à l'agent et au mois, en plus du mouvement de trésorerie déjà écrit.
- E25 : l'écran des dettes propose « Retenue sur salaire », branché sur `DebtService.settleFromPayroll`.
- E24 : pages avances, prêts, retenues, et assistant `/equipe/exit/:contractId` qui exécute la checklist au lieu de seulement la déclarer.
- E21 : PDF bulletin, livre de paie, solde de tout compte, code `ELY-PAY-…` déjà calculé, contrôle d'authenticité.

**Migrations.** Aucune si les tables `V119`–`V121` suffisent. Une colonne de lien dépense sur `payroll_payment` seulement si `expense_id` manque vraiment : le plan V2 la prévoyait ; vérifier `V121` avant d'ajouter une migration.

**Acceptation.** Ouvrir `/equipe/contracts` montre les contrats, pas l'annuaire. Préparer un mois avec une journée ouverte : refus et liste. Payer un bulletin : une dépense salaire et un mouvement. Télécharger le bulletin : PDF avec le code, vérifiable. Dette retenue sur salaire : le reste de la dette baisse, sans second règlement en espèces.

### G4 — Paie mobile (E19, et la part mobile de E21)

**Objectif.** Le téléphone synchronise le miroir de paie et ouvre « Ma rémunération » et « Mon dossier ».

**Écarts.** E19. Reste de E21 côté mobile : consultation du bulletin PDF déjà produit par G3.

**Côtés.** Mobile. Dépend de G2 pour que le miroir ait des montants réels.

**Changements.** Brancher `PayrollMirrorRepository` sur la synchro. Écrans rémunération et dossier. Estimation hors ligne selon V2-P1. Pas de second calcul divergent du serveur.

**Migrations.** SQLite : `v55` du plan V2 si les taux V2 ne sont pas encore là ; sinon la version suivante.

**Acceptation.** Après synchro, le commercial voit le même gain du jour que le web. Hors ligne, l'estimation est marquée comme telle. Le bulletin d'un mois validé s'ouvre.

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
| E05 | **V2-K5** | La règle a changé : plus de pack inférieur. V2-K5 livre le complément ou les articles du pack. Rien à ajouter ici. |
| E09 | **V2-K7** | Entière pour les notifications packs et le push client. |
| E14 | **V2-K7** | Partielle. V2-K7 ajoute vie du pack, inscriptions au contrôle, filtre d'opération. Le reste est en G7. |

E06, E07, E11 sont seulement partiels dans V2 : le reliquat est en G7.

### G7 — Packs : reste du parcours v1.0 (E06, E07, E08, E10, E11, E14)

**Objectif.** Ce que le plan d'origine demandait et que ni le code ni un lot V2 ne ferment entièrement.

**Écarts.** E06 (reste), E07, E08, E10, E11, E14 (reste).

**Côtés.** Backend, web, mobile. Dépend de V2-C2 (offre d'édition) et de V2-K2 (adhésion). La remise mobile dépend aussi de G1 (commercial tontine, stock relu) et de V2-K5.

**Changements.**
- E08 : à l'adhésion pack, comparer le solde prévisionnel au prix. Le plan d'origine (`RG-12`) refusait ou alertait ; le cahier v3.0 (`RG-28`) dit qu'une adhésion tardive garde la mise normale et que l'écart se comble plus tard. **Retenir v3.0** : ne pas bloquer, afficher le manque. E08 se ferme par cet affichage, pas par un refus.
- E06 reste : la fiche membre, les commandes et les remises web montrent le pack. `TontineMemberRespDto` expose le pack. L'écran de changement de pack appelle l'API déjà présente. Écran des substitutions.
- E07 : écran mobile « Mes packs », membres en retard d'abord. Remise pack sur la fiche mobile, avec la règle V2-K5 (pas d'espèces sous une mise de 200).
- E10 : job quotidien ShedLock qui enregistre `tontine_pack_need_snapshot`. L'écran de besoins peut continuer à recalculer à la demande.
- E11 : reçu d'adhésion, reçu de commande et reçu de remise citent le pack, l'économie, et le surplus seulement quand V2-K5 autorise les espèces. Fiche pack PDF.
- E14 reste : export Excel et PDF du tableau de bord packs v1.0, en plus des rapports V2-K7.

**Migrations.** Pas de nouvelle table si `V114` suffit. Le job écrit dans `tontine_pack_need_snapshot`.

**Acceptation.** Adhésion tardive : membre créé, manque visible, mise inchangée. Fiche web et fiche mobile montrent le même pack. « Mes packs » liste d'abord un membre en retard. Reçu de remise d'un pack à mise 100 : pack cité, pas de ligne d'espèces. Job du lendemain : une ligne de besoin par article, rejeu sans doublon (`uq_tontine_pack_need_snapshot`, en tenant compte de `V115` sur les nuls).

### G8 — Clients, secrétaire, saisie web (E30, E31, E32, E33, E34, E41)

**Objectif.** Les mêmes règles de validation s'appliquent à l'inscription espace client, à l'activation et à la vérification secrétaire. Le téléphone signale un renouvellement local refusé.

**Écarts.** E30, E31, E32, E33, E34. **E41 attend D2** et n'est pas codé avant.

**Côtés.** Backend, web, mobile, espace client.

**Changements.**
- E30 : `CustomerRegistrationService` appelle `ClientValidationRulesService` (âge, préfixes, numéros génériques paramétrés), plus seulement `requireTogoMobile` et l'âge figé à 18.
- E33 : la vérification secrétaire qui active un client rejoue `validateForRegistrationActivation`.
- E32 : le mobile envoie `X-Local-Renewal-Attempt-Id` quand un renouvellement local est suivi d'une opération.
- E31 : un client `ARCHIVED` déjà en SQLite est retiré, pas seulement ignoré à l'upsert.
- E34 : l'adhésion web ne garde pas un `clientId` numérique libre ; la recherche reste le seul choix. Le serveur refuse déjà un client non actif.

**Acceptation.** Préfixe retiré du paramétrage : l'inscription espace client est refusée par le serveur, comme l'écran. Activation secrétaire d'une fiche sans pièce valide : refus. Renouvellement local refusé puis vente déjà saisie : anomalie `V112` créée. Client archivé : absent de la fiche mobile après synchro.

**E41.** Si D2 dit que le rejet ferme aussi la création : `assertCanCreateOrder` refuse `REJECTED` même quand la saisie avant vérification est autorisée. Si D2 dit que la création reste ouverte et que seule la vente est bloquée : aligner le message de rejet, sans changer le garde. Ne pas livrer l'un des deux avant la décision.

### G9 — Espace client tontine (E12, E13, E40)

**Objectif.** La jauge et l'estimation suivent le pack et la durée réelle de session, pas un plafond de 10 mois ni le seul calendrier.

**Écarts.** E12, E13, E40.

**Côtés.** Espace client. Le backend expose déjà la progression pack (`/api/v2/tontine/packs/tracking` côté personnel) ; ajouter la lecture client sans coût ni marge, et sans part société prévue (plan V2 §5.9).

**Acceptation.** Session du 1er janvier au 30 novembre : l'estimation d'adhésion compte 11 mois. Membre pack à mi-parcours : la jauge suit le net sur le prix du pack, pas le temps écoulé. Statut `READY` : libellé français, pas le code brut. Version bureau et téléphone.

### G10 — Tontine mobile et file d'adhésion (E35, E36, E37, E38, E39)

**Objectif.** Le téléphone fait ce que le web v2 fait déjà : demander l'annulation d'une collecte, solder sans livraison, voir les rejets de synchro, lire la grille de prix. L'espace client suit D4.

**Écarts.** E15, E35, E36, E37, E38, E39.

**Côtés.** Mobile, web, espace client, backend.

**Changements.**
- E15 : l'écran de collecte mobile affiche la date de cotisation et la date de réception, déjà stockées depuis SQLite `v48`.
- E36, E37 : actions mobile, mêmes API que le web. Livrer avec le web seulement si un écart d'écran web apparaît ; aujourd'hui le web a déjà la file et le solde.
- E38 : consultation mobile de `tontine_sync_rejection`, en plus de la liste générique.
- E39 : la commande mobile lit la grille tontine de l'agence, comme le web. Le serveur reste le contrôle à la remise.
- E35 : si D4 retient la file, `join` crée une demande, le pack est enregistré sur la demande, l'écran web de validation l'affiche, et la décision recopie le pack (E03). Si D4 conserve l'adhésion directe, documenter que la file ne sert qu'aux demandes qui y entrent encore.

**Acceptation.** Collecte saisie un jour et reçue un autre : les deux dates restent visibles sur le téléphone après synchro. Commercial hors ligne : demande d'annulation en file, visible sur le web après synchro. Membre soldé sans livraison depuis le téléphone : même statut que depuis le web. Commande mobile d'un article : prix de la grille d'agence. Parcours client, si D4 = file : la demande apparaît dans la boîte web avec le pack choisi.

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

**Écarts.** E46. Dépend de G1 / E49 : sans annulation de remise livrée, l'extourne n'a pas de déclencheur.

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
- E59 : les appels `/api/stock-requests` restent tant que la façade délègue ; le lot note l'écart et ne réécrit pas le mobile stock avant le nettoyage différé (section 4).
- E60 : pas de seconde écriture quand la synchro v2 répond. Le repli 404 reste. Le retrait complet du legacy est le lot sync déjà annoncé ; ce lot ajoute seulement un test qui échoue si une opération part sur les deux chemins.

**Acceptation.** Paramètre de distribution par commande actif : le web et le mobile refusent la distribution directe. Dossier inactif : visible, vente refusée hors ligne. Stock commercial : la quantité mobile égale la position continue du serveur après synchro.

### G15 — Agence, lien OAuth2, site (E61, E62, E66)

**Objectif.** Le gestionnaire choisit l'agence de travail. La fiche utilisateur peut retirer le lien OAuth2. Le site lit la charte.

**Écarts.** E61, E62, E66.

**Côtés.** Web, site. Backend déjà présent pour le branding et `DELETE …/oauth2-link`.

**Acceptation.** Gestionnaire de deux agences : le sélecteur de coque change les listes stock et tontine. Retrait du lien OAuth2 : la fiche le propose, l'appel part, une nouvelle connexion SSO recrée le lien. Site : le nom affiché vient de `/api/public/company/branding`.

---

## 4. Hors lots — points intentionnels ou différés

Repris de la section 4 de l'audit. Ils ne sont pas des lots.

- Doublons clients, lot 2.3, optionnel.
- Nettoyage `@Deprecated` après mise en production.
- Clôture d'exercice, lots 2 à 8.
- Déploiement multi-serveurs après le lot 1.
- `UI_NAVIGATION_V2` désactivé par défaut.
- Rattrapage de cotisation après clôture : règle assumée de la refonte, différente de `main`.
- Maquettes d'étape 0 non produites.
- Vérification secrétaire avant adhésion ou commande tontine : hors lot du plan d'évolutions.
- Fin de session au 31 décembre : hors lot.
- Espace client sans écran de livraison ni de crédit échu.
- Catalogue commun, multi-packs, inscription par le chef de recouvrement, base crédit / comptant, mise à 100, surplus selon la mise : plan V2, pas cet audit.
- Commission sur vente validée et non-cumul des retards : plan V2. L'absence d'assiette réelle reste E16, lot G2.
- Elykia IA, lot 3 de l'interface.
- Caisse comptant sur le mobile : hors périmètre du plan stock.
- CI, OAuth des routes publiques, pré-déploiement, Java 25, Modulith.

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
| E11 | **G7** | Reçus et fiche pack |
| E12 | **G9** | |
| E13 | **G9** | |
| E14 | V2-K7, **G7** | Exports v1.0 en G7 |
| E15 | **G10** | Deux dates à l'écran de collecte mobile |
| E16 | V2-P1, **G2** | V2 porte le calcul ; G2 exige qu'il soit le véhicule |
| E17 | V2-P1, **G2** | |
| E18 | **G3** | Sous réserve de D3 |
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
| E35 | **G10** | Sous réserve de D4 |
| E36 | **G10** | |
| E37 | **G10** | |
| E38 | **G10** | |
| E39 | **G10** | |
| E40 | **G9** | |
| E41 | **G8** | Bloqué par D2 |
| E42 | **G11** | |
| E43 | **G11** | |
| E44 | **G11** | |
| E45 | **G11** | |
| E46 | **G12** | Après E49 |
| E47 | **G13** | |
| E48 | **G2** | Après E16 |
| E49 | **G1** | |
| E50 | **G1** | |
| E51 | **G1** | |
| E52 | **G1** | |
| E53 | **G1** | |
| E54 | **G1** | |
| E55 | **G1** | |
| E56 | **G1** | |
| E57 | **G1** | |
| E58 | **G14** | |
| E59 | **G14** | Constat, pas de réécriture avant le nettoyage différé |
| E60 | **G14** | Test anti double écriture ; retrait legacy différé |
| E61 | **G15** | |
| E62 | **G15** | |
| E63 | **G14** | |
| E64 | **G14** | |
| E65 | **G14** | |
| E66 | **G15** | |

Ordre conseillé : D1 puis **G1** ; **G2** puis G3 puis G4 ; G5 en parallèle de G3 ; lots V2 packs selon leur propre ordre, **G7** après V2-K2 et V2-K5 ; G8 après D2 pour E41 seulement ; G9 ; G10 après D4 ; G11 ; G12 après G1 ; G13 ; G14 ; G15.
