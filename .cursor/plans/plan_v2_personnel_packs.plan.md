---
name: Plan V2 — Personnel & Packs (delta revue du 28 décembre 2026 + écart packs v1.0 → v3.0)
overview: Plan complémentaire au plan d'implémentation 2027. Il couvre le delta de la revue métier du 28 décembre 2026 et, parce que le plan d'origine a été écrit sur le cahier packs tontine v1.0, tout ce que les cahiers packs v2.x ont ajouté et que la v3.0 conserve. Les choix encore ouverts gardent les défauts du plan d'origine.
status: Proposition — plan seulement, aucun code d'implémentation dans cette livraison.
branch: cursor/plan-v2-personnel-packs-d351
base_commit: f0a05d160d35d2bae297ed80d059a125a824c964
source_plans:
  - .cursor/plans/plan_implementation_migration_2027.plan.md
  - .cursor/plans/ordre_migration_frontend_2027.plan.md
specs_before_review:
  - personnel v1.0 — 8 décembre 2026 (identique au PDF du dépôt)
  - packs tontine v1.0 — 9 décembre 2026 (PDF du dépôt, base du plan d'origine)
  - packs v2.1 — 10 décembre 2026 (Gestion des packs ; absent du dépôt)
specs_after_review:
  - personnel v2.0 — 28 décembre 2026
  - packs v3.0 — 28 décembre 2026
---

# Plan V2 — Personnel & Packs

> **Base vérifiée dans le code (`migration-develop`, commit `f0a05d160`, 2026-12-27 GMT) :**
> - **Backend** `2.52.1` (dernière migration Flyway : **`V134__mobile_sync_engine_v2.sql`**, prochaine libre : **`V135`**).
> - **Frontend admin** `3.33.2`.
> - **Mobile terrain** `3.12.0` (SQLite **`v53`**, prochaine libre : **`v54`**).
> - **Espace client** `0.26.2`.
>
> **Règles transverses non négociables** (reprises du plan d'origine) :
> 1. **Rigueur opérationnelle :** aucun lot touchant argent, stock, dette, statut, droit, reçu ou synchro n'est livré sans sa table « Cas qui faussent l'opération » et un test d'exécution par ligne.
> 2. **Architecture Frontend :** 100 % standalone Angular 21, `AlertService`, jetons `--ely-*`.
> 3. **Code en anglais, écran en français.**
> 4. **Mobile local-first :** écritures métier sur SQLite, filtrage `commercialUsername`, incrément simultané des 3 fichiers de version.
> 5. **Documentation :** `schema-catalog.json` si DDL queryable, guide + index RAG + `frontend/src/user-guide/`, `docs/CHANGELOG.md`, `memory-bank/`, plans `.cursor/plans/`.
> 6. **Droits :** tout droit nouveau donné au profil `GESTIONNAIRE` est aussi donné à `ADMIN` et `SUPER_ADMIN`. Les documents destinés au métier ne nomment pas ces profils.
> 7. **Client et part société prévue :** aucun écran, reçu, SMS ou push destiné au membre n'affiche la part société **prévue** (projection, « il vous restera », surplus prévu calculé avant prélèvement). La part **déjà prélevée**, aujourd'hui visible sur certains reçus et relevés, n'est pas retirée par ce plan : voir §5.9.

Ce document **ne remplace pas** le plan d'origine. Il décrit l'écart, ce que le code fait aujourd'hui, et l'ordre des lots.

---

## Sommaire

1. [Plans d'origine et cahiers lus](#1-plans-dorigine-et-cahiers-lus)
2. [Ce que le plan d'origine a retenu par défaut](#2-ce-que-le-plan-dorigine-a-retenu-par-défaut)
3. [État d'implémentation sur migration-develop](#3-état-dimplémentation-sur-migration-develop)
4. [Delta Personnel](#4-delta-personnel)
5. [Delta Packs — revue du 28 décembre 2026](#5-delta-packs--revue-du-28-décembre-2026)
6. [Écart packs v1.0 → v3.0, absent du plan d'origine](#6-écart-packs-v10--v30-absent-du-plan-dorigine)
7. [Points encore ouverts — défauts conservés](#7-points-encore-ouverts--défauts-conservés)
8. [Proposition par défaut — collecte insuffisante multi-packs](#8-proposition-par-défaut--collecte-insuffisante-multi-packs)
9. [Feuille de route des lots V2](#9-feuille-de-route-des-lots-v2)
10. [Réservation Flyway & SQLite](#10-réservation-flyway--sqlite)
11. [Table « Cas qui faussent l'opération »](#11-table--cas-qui-faussent-lopération-)
12. [Checklist de validation](#12-checklist-de-validation)

---

## 1. Plans d'origine et cahiers lus

| Document | Rôle |
|---|---|
| [`.cursor/plans/plan_implementation_migration_2027.plan.md`](.cursor/plans/plan_implementation_migration_2027.plan.md) | Plan exécutable. Étape 3 = packs tontine, Étape 4 = personnel & paie. Matrice §8 : options par défaut. |
| [`.cursor/plans/ordre_migration_frontend_2027.plan.md`](.cursor/plans/ordre_migration_frontend_2027.plan.md) | Ordre des modules. Cahiers cités : packs tontine **v1.0**, personnel **v1.0**. |
| `docs/cahiers-des-charges/cahier-des-charges-gestion-personnel-elykia.pdf` | Personnel **v1.0**. |
| `docs/cahiers-des-charges/cahier-des-charges-packs-tontine-elykia.pdf` | Packs tontine **v1.0**. Catalogue **rattaché à chaque édition**. Pas de catalogue commun, pas d'inscription par le chef de recouvrement après clôture, pas de base crédit / comptant. |
| Packs v2.1 puis v3.0 | Catalogue commun Stock > Packs, offres par opération, inscription par le chef de recouvrement, « Acceptation directe ». La revue du 28 décembre 2026 a confirmé `CH-18` B, `CH-19` B, `CH-22` A, `CH-23` A, `CH-24` A. |

Le plan d'origine (14 décembre 2026) et le code livré (Backend `2.39.0` / `2.40.0`) suivent le cahier packs **v1.0**. Le complément doit donc ajouter deux couches : le delta de la revue, et l'écart v1.0 → v3.0 que la revue a confirmé.

---

## 2. Ce que le plan d'origine a retenu par défaut

### 2.1 Personnel (§8.3 du plan d'origine)

| Code v1.0 | Défaut retenu | Devenu en v2.0 |
|---|---|---|
| `CH-05` | **B** — commission sur ventes calculée sur les montants **encaissés** | **Changé** : pourcentage du montant de la vente à crédit **validée**, plus un pourcentage distinct sur le recouvrement (`RG-24` v2.0) |
| `CH-06` | **A** — prix de vente, pas la marge | Conservé |
| `CH-07` | **B** — recouvrement acquis au versement guichet, affiché « en attente » dès la synchro | Conservé (`RG-25`) |
| `CH-10` | **A** — le chef de recouvrement touche seul la commission de retard | **Précisé** : il touche aussi la commission de recouvrement sur ses propres encaissements ; « Commission retards » seulement si un taux distinct est fixé ; jamais les deux sur le même encaissement (`RG-28`, `RG-29`) |
| Autres `CH-01`…`CH-22` | Recommandations du cahier v1.0 | Conservées |

### 2.2 Packs — défauts du plan d'origine (cahier v1.0) et revue v3.0

| Code | Défaut du plan d'origine | Revue v3.0 |
|---|---|---|
| `CH-01` | **B** — formule libre maintenue | Conservé, **et** plusieurs packs (`CH-17`) |
| `CH-03` | **A** — le pack fixe la mise | **Encore ouvert** — défaut A conservé |
| `CH-04` | **A** — 200 FCFA/jour pour les membres en pack | **Changé** : 100 FCFA/jour pour tous (`RG-26`) |
| `CH-06` | **A** — surplus au compte client | **Changé** : espèces, sortie de caisse tracée, **seulement si la mise journalière du pack est d’au moins 200** (précision métier, §5.5). Un pack à 100 ne donne pas d’espèces |
| `CH-07` | **A** — complément, sinon pack inférieur | **Changé** : complément, sinon articles du pack seulement, prix tontine normal |
| `CH-08` | **A** — changement jusqu'à une date limite | Conservé, **plus** régularisation pour monter de pack |
| `CH-13` | **A** — commande créée à la clôture | Conservé. **Non livré** dans le code (§3.4, §6.6) |
| `CH-16` | **B** — pas d'articles en plus | Conservé, ouvrable plus tard |
| `CH-17` | **A** dans la reco v2.1 ; le plan v1.0 parlait d'un pack | **Changé** : plusieurs packs |
| `CH-18` | Absent du cahier v1.0 | **B confirmé** : l'offre reprend la composition du catalogue |
| `CH-19` | Absent du cahier v1.0 | **B confirmé** : le magasinier prépare le brouillon, le gestionnaire active et fixe les prix |
| `CH-22` | Absent du cahier v1.0 | **A confirmé** : relance puis remontée au gestionnaire |
| `CH-23` | Absent du cahier v1.0 | **A confirmé** : acceptation directe désactivée = toutes les inscriptions du chef demandent l'accusé |
| `CH-24` | Absent du cahier v1.0 | **A confirmé** : pack possible après clôture, même offre fermée, sous réserve de solde et de stock |
| `CH-02`, `CH-14` | **A** | **Encore ouverts** — défaut A conservé |
| `CH-20`, `CH-21` | Hors cahier v1.0 | Ouverts, phase ultérieure ; aucun écran |

---

## 3. État d'implémentation sur migration-develop

Constat de lecture au commit `f0a05d160`.

### 3.1 Personnel — livré

- Annuaire, contrats, alertes : `V116`, `V117`, `/api/v2/staff/**`, écrans `/equipe/personnel`, `/equipe/contracts`.
- Module `payroll` : barèmes `V118`, gains `V119`, retenues `V120`, campagnes `V121`.
- Écrans `/equipe/remuneration/scales`, `/equipe/payroll`, `/my-remuneration`.
- Mobile : tables miroir SQLite `v49`. Pas d'écran de rémunération trouvé sous `mobile/src/app/features`.

### 3.2 Personnel — écarts déjà présents

- `DailyEarningsCalculator.computeForDay` ne lit pas les ventes ni les mises. L'appelant fournit `activityVolumes`.
- `CHECK` `chk_payroll_rule_activity` : `CREDIT_RECOVERY`, `TONTINE_COLLECTION`, `CASH_SALE`, `CREDIT_SALE`, `FIXED_BONUS`. Pas d'adhésions, pas de retards.
- Pas de colonnes « en attente de versement » / « acquis ».
- L'écran barèmes ne crée que `CREDIT_RECOVERY` et `TONTINE_COLLECTION`.
- Pas d'unicité `(scale_id, activity_type)`.
- Le gel `FROZEN` est posé à la validation de campagne, pas à la clôture de `FinanceDay`.

### 3.3 Packs — livré (modèle v1.0)

- `tontine_pack` appartient à **une** session (`tontine_session_id NOT NULL`, `V113`). Composition, prix, mise et quota sont sur cette même ligne. `duplicatePack` recopie un pack d'édition ; il ne crée pas une offre à partir d'un pack de catalogue.
- Pas de `ProductPack`, pas d'écran Stock > Packs. Le menu **Packs prédéfinis** est sous Tontine (`/tontine/packs`, suivi, besoins, tableau de bord).
- Un `tontine_pack_id` par membre. Droits `ROLE_TONTINE_PACK_MANAGE` et `ROLE_TONTINE_PACK_CHANGE_APPROVE` : gestionnaire, et les profils d'administration.
- Paramètres : minimum pack `200`, surplus `ACCOUNT`, insuffisance `TOPUP_OR_LOWER_PACK`.
- Espace client : liste des packs publiés et sélecteur sur `TontineJoinPage`. `joinTontineSession` transmet `tontinePackId`.
- Mobile : tables `tontine_packs` / `tontine_pack_items` (SQLite `v48`, toujours en `v53`).
- Remise : surplus enregistré, puis reliquat **toujours** versé au compte client. `TONTINE_SURPLUS_REFUND` existe et n'est pas appelé. `surplus_treasury_movement_id` n'a pas de clé étrangère.
- Répartition prorata et `allocated_line_amount` : présentes pour la tontine seulement.

### 3.4 Packs — manques, y compris ceux déjà dans le plan v1.0

- `registerMember` refuse une session qui n'est pas `ACTIVE`. Aucune inscription après clôture.
- Le chef de recouvrement est confiné à `/rm/*` sur le mobile. Aucun écran d'inscription. Pas d'état de prise en charge. Pas de paramètre `TONTINE_RM_ENROLMENT_DIRECT_ACCEPTANCE`.
- `POST .../membership-requests/{id}/decision` : `EDIT_TONTINE`, `TONTINE_SESSION_MANAGE` ou `ADMIN`. Pas d'habilitation commerciale limitée à ses clients. Le chef de recouvrement n'est pas le décideur décrit, mais le droit d'édition tontine n'est pas retiré ici par un contrôle de profil dédié : à vérifier au lot droits.
- `decide` ne recopie pas `tontine_pack_id` sur le membre créé.
- Adhésion web `tontine-enroll` : client, fréquence, mise, note. **Aucun sélecteur de pack.** Le champ mise a `min="100"` et `step="100"` ; le serveur n'applique pas ce plancher à la formule libre.
- Adhésion mobile `member-registration` : aucun sélecteur de pack. Le champ mise a aussi `min="100"`. Les deux écrans inscrivent aujourd’hui sans pack : les livrer l’un sans l’autre laisserait deux parcours différents.
- `TontineSessionClosureService` ne crée aucune commande de pack. `CH-13` A du plan d'origine n'est pas livré.
- Aucune notification pack trouvée dans les services pack. Le centre client n'a pas de rappel de cotisation ni de push.
- Rapports : tableau de bord packs tontine présent. Pas de « vie d'un pack », pas de filtre par opération, pas de rapport « Inscriptions au contrôle ».
- Reçu de collecte : ligne « Part société prélevée sur cette collecte » (part **déjà prélevée**). `getClientStatement` renvoie `societyShare` / `societyShareAmount`.

---

## 4. Delta Personnel

Les autres choix personnel suivent la recommandation déjà retenue. Les lots rendent le calcul capable d'appliquer `CH-05` et `CH-10` revus.

### 4.1 `CH-05` — commission sur ventes = pourcentage de la vente validée

**Plan d'origine.** `CH-05 = B` : assiette = montants encaissés.

**Code.** Rubrique `CREDIT_SALE` autorisée en base. Aucune lecture de `Credit.totalAmount`.

**Cible v2.0 (`RG-24`).**
- « com » = pourcentage × montant facturé, dès la validation de la vente à crédit.
- « recov » = pourcentage distinct × mises, acquis au versement guichet, « en attente » avant (`RG-25`).
- Les deux se cumulent. Arrondi au franc inférieur (`RG-31` v2.0). Annulation : ligne négative si le mois est payé (`RG-30`).

**Impacts.** Extracteur d'assiettes dans `payroll` (lecture `sale`). Attribution par `CommercialAccountAssignment`. Web : deux taux, cumul séparé. Mobile : miroir des taux et estimation hors ligne (`CH-11` B).

**Données.** `V138` : élargir les `CHECK` de rubrique, `UNIQUE (scale_id, activity_type)`, colonnes `pending_amount` et `acquisition_status`, index unique de ligne par pièce source.

**Tests.** Vente validée 100 000 à 2 % → 2 000 sans mise. Mise 10 000 à 1 % → 100, en attente puis acquis. Vente non validée → 0. Rejeu → une ligne. Annulation après paie → ajustement, bulletin inchangé.

### 4.2 Chef de recouvrement — « recov » et « retards » non cumulées

**Cible (`RG-28`, `RG-29`).** Le chef touche la commission de recouvrement sur ce qu'il encaisse. « Commission retards » seulement si un taux distinct est fixé. Jamais les deux sur le même encaissement.

**Règle d'application proposée :**
- Retard encaissé par le chef et taux retards > 0 → retards seulement.
- Même encaissement, taux retards = 0 → recouvrement.
- Encaissement du commercial → recouvrement du commercial.

**Données.** Rubrique `RM_LATE_RECOVERY`. Table `payroll_commission_source` avec `UNIQUE (source_kind, source_id)`.

**Tests.** 20 000, recouvrement 1 %, retards 2 % → 400, pas 600. Taux retards 0 % → 200. Rejeu du même `source_id` → une seule ligne.

### 4.3 Prérequis

Le calcul automatique des assiettes et le statut « en attente » font partie du défaut déjà retenu. Les taux chiffrés restent `Q-03` : le code pose 0 %.

---

## 5. Delta Packs — revue du 28 décembre 2026

Ces points dépendent du catalogue commun du §6. Ils ne se livrent pas sur le `tontine_pack` actuel comme s'il était déjà une offre.

### 5.1 Mise minimale 100 FCFA/jour pour tous

**Code.** Minimum 200, packs seulement. L'écran web d'adhésion affiche déjà `min="100"`, sans contrôle serveur équivalent pour la formule libre.

**Cible (`RG-26`).** 100 FCFA/jour, pack ou formule libre. Hebdomadaire : équivalent sur la semaine.

**Contraintes.** `CHECK (associated_daily_stake >= 100)` sur l'offre, après reprise des brouillons. Le plancher membre reste un contrôle de service (la fréquence change l'équivalent journalier).

**Tests.** Libre 100 accepté, 99 refusé. Pack 100 accepté. Hebdo 700 accepté.

### 5.2 Adhésion tardive — mise normale

**Cible (`RG-28`).** Mise normale du pack. Le manque prévisionnel reste une information. Pas de hausse imposée, pas de pack moins cher imposé.

### 5.3 Montée de pack — régularisation

**Code.** `changeMemberPack` ne demande aucun versement et ne réaligne pas la mise.

**Cible (`RG-32`).** Montée : versement direct de la période écoulée avant effet. Descente : mise ajustée à partir du changement. Collectes passées inchangées.

**Données.** Historique : `regularization_amount`, `regularization_collection_id`, statut `PENDING_REGULARIZATION`. Une seule demande non terminée par membre.

### 5.4 Plusieurs packs par membre

**Code.** Un pack par membre. `uk_tontine_member_client_session_enabled` et `uk_tontine_delivery_open_member` restent : une adhésion, une commande ouverte.

**Cible (`RG-22` à `RG-25`).** Mise cumulée si même début ; mises séparées si débuts différents ; versement non multiple → choix des packs couverts ; une commande pour tous les packs.

**Données.** `tontine_member_pack` (`UNIQUE` membre + pack tant que actif), `tontine_collection_pack_allocation`, `tontine_delivery_pack`. `tontine_pack_id` reste le pack principal pour les lectures actuelles ; la liaison porte le multi-pack. Les identifiants pointent vers l'**offre** d'édition, pas vers le pack du catalogue.

### 5.5 Surplus en espèces — seulement à partir d’une mise de 200

**Code.** Le reliquat part au compte client. `UNIQUE (tontine_delivery_id)` sur `client_account_movement`. Aucune distinction selon la mise du pack.

**Précision métier (hors texte v3.0, qui verse le surplus dès que le net dépasse le prix, `RG-58`).**
- Pack dont la mise journalière est **100** : en fin de session le membre reçoit **obligatoirement le pack**. Il ne reçoit **pas** d’espèces.
- À partir d’une mise journalière de **200** : articles du pack **et** la somme en argent, si le net dépasse le prix.

**Cible retenue pour le plan.**
- Mise du pack = 100 : remise des articles du pack. Aucune sortie d’espèces. Le reçu ne porte pas de « surplus remis ».
- Mise du pack ≥ 200, collecte normale : surplus = net − prix, remis en espèces, sortie de caisse tracée (`CH-06`).
- Formule libre : pas de pack, donc pas de « pack + argent ». Le reliquat de commande libre reste au compte client, comme aujourd’hui.
- Remises pack déjà versées au compte avant ce lot : pas de reprise automatique.

**Point non dit, à ne pas trancher dans le code avant réponse.** Si un pack à 100 a un net **supérieur** au prix du pack, la précision interdit les espèces et impose le pack. Elle ne dit pas où va l’écart. Défaut proposé, à confirmer : l’écart n’est pas versé en espèces ; il reste au compte client comme un reliquat, pour ne pas le perdre. L’autre lecture est de refuser la remise tant que le net dépasse le prix, ce qui bloquerait le membre. Le lot V2-K5 n’invente pas une troisième destination.

**Mises entre 101 et 199.** La précision ne parle que de 100 et de « à partir de 200 ». Défaut proposé : pas d’espèces en dessous de 200. À confirmer avec le point ci-dessus.

**Plusieurs packs.** Si les mises sont cumulées, la mise comparée au seuil est la **mise cumulée**. Exemple v3.0 : 300 + 200 + 100 = 600, donc au moins 200, espèces possibles sur le surplus global. Un seul pack à 100 : pas d’espèces. Mises séparées : chaque pack suit sa propre mise ; le pack à 100 ne produit pas d’espèces, le pack à 200 peut en produire. Ce rattachement multi-packs est un défaut proposé, aligné sur le §8.

**Contrôle.** Le seuil se lit sur la mise journalière de l’offre (équivalent journalier si la fréquence n’est pas quotidienne), pas sur un libellé d’écran. `CHECK` possible sur l’offre : pas de colonne « cash autorisé » séparée tant que la règle est entièrement déduite de la mise. Le service de remise refuse une sortie d’espèces si la mise est inférieure à 200.

### 5.6 Collecte insuffisante

**Cible (`CH-07`).** Complément à la remise, sinon articles du pack seulement, quantités ajustées, prix tontine normal, dans le solde net. Plus de pack inférieur. `CH-16` B : rien hors pack.

Le cas multi-packs est au §8.

### 5.7 Rappels push

**Cible (`RG-82`).** Push dans l'application client, calendrier paramétrable, mise simple ou cumulée. Le texte ne cite ni coût, ni marge, ni part société prévue (`RG-83`).

**Données.** `customer_device_token` (`UNIQUE (token)`), type `TONTINE_CONTRIBUTION_REMINDER`, unicité du rappel par membre et par date.

### 5.8 Base crédit et comptant — Module 10 de la v3.0

**Code.** Rien de cette base. Le pack actuel est une ligne d'édition tontine, avec sa propre composition et son prix.

**Cible v3.0 §15, sans aucun écran de vente ni de caisse.**

| Composant | Ce qui est posé |
|---|---|
| Catalogue commun | Les packs du §6 portent les usages `TONTINE`, `CREDIT`, `CASH`. Le pack ne dépend pas de l'opération. |
| Offres par opération | Même structure que l'offre tontine : agences, période, prix du pack. Tables d'offre crédit et comptant créées, statut brouillon seulement, aucune publication vendable dans cette phase. |
| Répartition et marges | Le service de répartition (`RG-69` à `RG-71`) prend une valeur de référence selon l'opération : grille tontine, prix à crédit, prix au comptant. Il rend des lignes (article, quantité, montant alloué, et plus tard coût réel et marge). Somme des montants = prix du pack, écart d'arrondi sur la plus forte ligne. |
| Rapports | Les requêtes de bilan packs acceptent un filtre d'opération dès maintenant. Tant qu'aucune vente crédit ou comptant n'existe, ces filtres renvoient zéro, sans compter la valeur de référence dans le chiffre d'affaires (`RG-78`). |

**Règles posées, non exécutées faute d'écran.** `RG-84` : une vente future passe par une offre, sans recréer le pack. `RG-85` : le pack se déploie en lignes ordinaires. `RG-86` : le prix crédit se fige au passage « En cours ». `RG-87` : une remise commerciale se répartit au prorata des lignes. `RG-88` : le retour d'un article suit `CH-20`, encore ouvert.

**Hors de ce lot.** Écrans Ventes et Caisse, panier, ticket, stock de la vente. `CH-20` et `CH-21` restent ouverts ; le défaut technique en attendant est celui de la recommandation v3.0 (`CH-21` A : prix par offre, agence et période), sans l'activer.

**Contraintes.** `pack_offer` : `UNIQUE (catalog_pack_version_id, operation, session_or_period_key, agency scope)` à préciser par opération. `CHECK (operation IN ('TONTINE','CREDIT','CASH'))`. Garde d'écriture : `CREDIT` et `CASH` refusés à la publication et à toute vente tant que la phase ultérieure n'est pas ouverte. `CHECK (pack_price > 0)`.

**Tests.** Répartition crédit et comptant sur un pack de catalogue : somme = prix, sans créer de vente. Publication d'une offre `CREDIT` : refus. Rapport filtré `CREDIT` : zéro ligne, pas d'erreur. Usage `CREDIT` coché sur le pack : autorisé au catalogue, inutilisable en vente.

### 5.9 Part société prévue — le client ne la voit pas

**Exigence.** Le client ne voit jamais la part société **prévue** : projection de fin d'édition, part encore à prélever, net ou surplus « prévu » qui laisserait deviner cette part.

**Ce que ce plan ne fait pas.** Il ne retire pas la part **déjà prélevée**, aujourd'hui affichée :
- reçu de collecte `tontine-collection-receipt.html` : « Part société prélevée sur cette collecte » ;
- relevé `getClientStatement` : `societyShare` et `societyShareAmount` ;
- exports internes de membres, qui ne sont pas des documents client.

**Question à poser au métier, sans la trancher ici.** Ces affichages de la part déjà prélevée restent-ils sur les reçus et relevés remis au membre, ou faut-il les retirer aussi ? Tant que la réponse n'est pas donnée, les écrans nouveaux (choix de pack, surplus prévu, push, espace client) montrent le net disponible, la mise, le prix du pack et le surplus, sans montant de part prévue. Ils ne modifient pas la ligne de part déjà prélevée des reçus existants.

**Tests des écrans nouveaux.** Aperçu d'adhésion et push : aucun champ de part prévue. Reçu de collecte existant : la ligne actuelle n'est pas supprimée par ce lot.

### 5.10 `CH-16` B

Inchangé pour la 5ᵉ édition. Le lot insuffisance refuse tout article hors pack.

---

## 6. Écart packs v1.0 → v3.0, absent du plan d'origine

Comparaison du PDF dépôt (packs tontine v1.0) et du cahier v3.0. Tout ce qui suit est exigé par la v3.0 et absent du code livré sur le modèle v1.0.

### 6.1 Catalogue commun réutilisable (Modules 1 et 2, `CH-18` B, `CH-19` B)

**v1.0.** « Un catalogue de packs rattaché à chaque édition. » Le gestionnaire compose, chiffre et publie. Duplication vers une nouvelle édition = recopie.

**v3.0.** Deux niveaux (`RG-01` à `RG-13`) :
- **Pack du catalogue**, Stock > Packs : nom, code, visuel, catégorie, composition (articles, conditionnement, quantité), usages autorisés, version, statut Brouillon / Actif / Archivé. Pas de prix de vente.
- **Offre d'édition**, Tontine > Packs de l'édition : pack et version, agences, prix, mise, dates, quota. La composition est reprise, pas ressaisie (`RG-02`, `RG-12`, `CH-18` B). Prix, mise, agences, dates et quota restent propres à l'offre.
- Modifier un pack déjà utilisé crée une **nouvelle version**. Les offres publiées gardent leur version (`RG-09`). Un pack utilisé ne se supprime pas (`RG-10`).
- Reprise d'édition : nouvelles offres en brouillon, liées aux mêmes packs, avec les prix tontine du moment (`RG-19`). L'édition terminée reste consultable telle quelle (`RG-20`).
- Photo figée à l'adhésion : composition, prix, valeur de référence, répartition (`RG-04`).
- `CH-19` B : le magasinier habilité prépare le brouillon ; seul le gestionnaire active le pack et fixe les prix des offres (`RG-13`).
- Article désactivé : reste dans les packs déjà utilisés, bloque la publication d'une nouvelle offre (`RG-07`).

**Code.** `tontine_pack` mélange catalogue et offre. Pas de version. Pas de droit magasinier sur le catalogue. `ROLE_TONTINE_PACK_MANAGE` couvre création et publication.

**Reprise des données déjà en base.** Chaque `tontine_pack` existant devient une offre. On crée un pack de catalogue et une version 1 à partir de sa composition, puis on lie l'offre. Les membres, historiques et livraisons gardent l'identifiant d'offre. Aucune offre publiée n'est recalculée.

**Données.**
- `catalog_pack` : `UNIQUE (code)`, `CHECK (status IN ('DRAFT','ACTIVE','ARCHIVED'))`.
- `catalog_pack_version` : `UNIQUE (catalog_pack_id, version_number)`.
- `catalog_pack_item` : `UNIQUE (version_id, article_id)`, `CHECK (quantity > 0)`, FK article.
- `catalog_pack_usage` : `UNIQUE (catalog_pack_id, usage)`, `CHECK (usage IN ('TONTINE','CREDIT','CASH'))`.
- `catalog_pack_history` : auteur, date, avant / après.
- Offre : la table `tontine_pack` reçoit `catalog_pack_version_id NOT NULL` après reprise, FK vers la version. `UNIQUE (tontine_session_id, catalog_pack_id)` pour une offre par pack et par édition, sauf reprise versionnée à trancher dans le lot : une édition ne propose pas deux fois le même pack de catalogue.
- Les lignes `tontine_pack_item` restent la photo figée de l'offre.

**Droits.** `ROLE_CATALOG_PACK_DRAFT` (magasinier habilité, gestionnaire). `ROLE_CATALOG_PACK_ACTIVATE` et publication d'offre : gestionnaire. Les deux vont aussi aux profils d'administration. Coût et marge : gestionnaire seulement.

**Écrans.** Stock > Packs (liste, brouillon, activation, versions, archivage). Tontine > Packs de l'édition : « Ajouter depuis le catalogue », plus de saisie libre de composition. Les écrans `/tontine/packs` actuels deviennent l'écran d'offre.

**Tests.** Deux éditions, même pack de catalogue, prix différents : deux offres, une composition. Nouvelle version : l'offre publiée garde l'ancienne. Magasinier sans habilitation : brouillon refusé. Magasinier habilité : brouillon accepté, activation refusée. Reprise d'un pack déjà en base : membre toujours lié, composition identique.

**Valeurs indicatives.** La v3.0 les décrit sur la fiche catalogue. Le retour métier est encore attendu : le lot affiche la valeur de référence calculée avec les prix du moment seulement si cette ligne est confirmée ; sinon le champ reste absent. Aucun chiffre indicatif n'est inventé.

### 6.2 Inscription par le chef de recouvrement (`CH-22` A, `CH-23` A, `CH-24` A)

**v1.0.** Le chef « inscrit les membres ». Le code actuel ne le permet pas en pratique : session `ACTIVE` obligatoire, mobile RM sans inscription.

**v3.0 (`RG-33` à `RG-47`).**
- Inscription pendant la collecte et après sa clôture, jusqu'à l'édition soldée, web et mobile, y compris hors ligne (`RG-33`).
- Après clôture : seulement le chef de recouvrement et le gestionnaire ; contrôle de carnet obligatoire (`RG-43`).
- Paramètre **Acceptation directe**, `TONTINE_RM_ENROLMENT_DIRECT_ACCEPTANCE`, défaut **false**, toutes agences (`Q-15` encore ouvert sur la portée). Réglage : gestionnaire.
- Désactivé (`CH-23` A) : toute inscription du chef est « En attente de prise en charge ». Le commercial confirme ou refuse.
- Activé : prise en charge automatique, commercial notifié pour information.
- Pack choisi à l'inscription s'il est connu ; sinon « à choisir », complété par le commercial dans le délai `CH-02`. Le chef ne change plus le pack ensuite (`RG-35`).
- Pendant l'attente, les collectes continuent (`RG-36`). Commande, remise et solde sans livraison sont bloqués (`RG-38`).
- Cotisations du carnet absentes du système : procédure d'écarts de carnet, pas de collectes en double (`RG-37`).
- Refus motivé → gestionnaire : réattribution ou annulation (`RG-40`).
- Sans réponse dans le délai `Q-14` : relance, puis gestionnaire (`RG-41`, `CH-22` A). `Q-14` n'a pas de nombre de jours : le lot pose le mécanisme et laisse le délai en paramètre vide, sans inventer une valeur métier. Tant que le paramètre est vide, pas de relance automatique ; le dossier reste visible.
- Après clôture : pas de collecte ordinaire ; le solde vient des écarts acceptés (`RG-44`). La commande de pack est créée à la prise en charge, ou à l'acceptation des écarts si elle est plus tardive (`RG-45`), pas par la génération de clôture.
- `CH-24` A : pack de l'édition possible même si l'offre est fermée, si le net (ou un complément) couvre le prix et si le stock le permet ; sinon formule libre dans le net (`RG-46`).

**Données.** Sur `tontine_member` : `enrolled_by`, `enrolment_origin` (`CONTROL` / `OTHER`), `late_enrolment`, `acknowledgement_status` (`PENDING` / `ACKNOWLEDGED` / `REJECTED` / `NOT_REQUIRED`), `acknowledged_by`, `acknowledged_at`, `rejected_reason`, `reassigned_by`. `CHECK` sur ces statuts. Index `(acknowledgement_status, commercial)` pour la file « Prises en charge ».

**Mobile.** Le garde RM autorise l'écran d'inscription RM, hors du parcours commercial. SQLite : colonnes de prise en charge, file locale.

**Tests.** Session `CLOSED`, chef, sans contrôle de carnet : refus. Avec contrôle : membre tardif, pas de collecte ordinaire. Acceptation directe false : commande refusée tant que non pris en charge. true : commande possible après écarts acceptés. Commercial d'un autre client : confirmation refusée. Offre fermée, solde et stock suffisants : pack accepté (`CH-24`).

### 6.3 Droits ajoutés en v2.x / v3.0

| Action | Cible v3.0 | Code actuel |
|---|---|---|
| Brouillon catalogue | Magasinier habilité | Pas de catalogue |
| Activer, prix, publier l'offre | Gestionnaire | `ROLE_TONTINE_PACK_MANAGE` |
| Inscrire après clôture | Gestionnaire, chef de recouvrement | Refus pour tous |
| Régler « Acceptation directe » | Gestionnaire | Paramètre absent |
| Prise en charge | Commercial du client ; gestionnaire si refus ou délai | Absent |
| Valider une demande espace client | Secrétariat, gestionnaire, commercial habilité pour **ses** clients. Jamais le chef de recouvrement | `EDIT_TONTINE` / `TONTINE_SESSION_MANAGE` / `ADMIN` ; `Q-12` (quels commerciaux) encore ouvert : défaut = aucun commercial habilité tant que la liste n'est pas fournie |
| Changer le pack | Chef de recouvrement : à l'inscription seulement | Pas de distinction |

`Q-12` reste ouvert. Le lot droits crée l'habilitation, désactivée pour tous les commerciaux, jusqu'à la réponse.

### 6.4 Rapports ajoutés

**v1.0.** Tableau de bord, besoins, remises, comparaison packs / formule libre. En partie livré.

**v3.0, en plus.**
- Filtre par opération (tontine, crédit, comptant), même si crédit et comptant sont vides (`RG-80`).
- **Vie d'un pack** : versions, éditions et opérations qui l'ont utilisé.
- **Inscriptions au contrôle** : en attente, pris en charge, refusés, tardifs, délai de confirmation, écarts liés (`RG-47`).
- Nombre de packs par membre, dans la comparaison packs / formule libre.
- Exports PDF et Excel. Marge réservée au gestionnaire.

### 6.5 Notifications ajoutées

La v1.0 demandait déjà des notifications packs. Aucune n'a été trouvée dans les services pack. La v3.0 ajoute les événements de prise en charge, d'inscription après clôture, d'article désactivé, et le push client (§5.7).

Événements à brancher sur les notifications in-app existantes, chacun avec un lien vers l'écran (`RG-81`) : publication d'offre, quota 90 % et 100 %, demande d'adhésion avec pack, prise en charge attendue / automatique / refusée / délai dépassé, inscription après clôture, membre en retard, synthèse hebdo, marge sous le seuil, besoin non couvert, article désactivé, changement hors délai, substitution, pack prêt. Destinataires : tableau du module 9 de la v3.0. Pas de coût ni de marge dans un message client (`RG-83`).

### 6.6 Commandes automatiques à la clôture (`CH-13` A) et inscription avec pack, web et mobile

Ces points étaient déjà dans le cahier v1.0 et dans le plan d'origine. Ils ne sont **pas** livrés.

**`CH-13` A.** À la clôture de la collecte, une commande « en attente » par membre en pack, validable par lot. Membres en attente de prise en charge : exclus (`RG-38`). Membres inscrits après clôture : commande à la prise en charge, pas à cette génération (`RG-45`). Multi-packs : une seule commande, lignes de tous les packs (`CH-17`). Idempotence : `uk_tontine_delivery_open_member` ; un rejeu de clôture ne crée pas une seconde commande. `CH-16` B : lignes = articles des packs, rien d'autre.

**Inscription avec pack, web et mobile ensemble.** Aujourd’hui ni `/tontine/enroll` ni `member-registration` ne proposent de pack. Les deux parcours doivent être livrés dans le **même lot** (V2-K2). Un membre inscrit au guichet et un membre inscrit sur le terrain suivent la même règle : formule libre ou pack, un ou plusieurs packs publiés, mise (cumulée si même début), net prévu. Le surplus prévu en espèces ne s’affiche que si la mise du pack est d’au moins 200 (§5.5). Aucune part société prévue. Même règle sur les fiches membre web et mobile pour le changement de pack. Le serveur reste la référence : un pack refusé sur le web est refusé sur le mobile, et l’inverse. L’espace client a déjà le sélecteur ; la décision de demande doit recopier le pack. Si `CH-14` passe à B, le sélecteur client devient consultation seule ; web et mobile gardent le choix.

**Tests.** Clôture rejouée : une commande par membre. Membre en attente de prise en charge : pas de commande. Adhésion web sans pack : formule libre. Adhésion mobile sans pack : formule libre. Même client, même pack, web puis mobile : même mise, même refus si le pack est fermé. Pack à mise 100 : l’écran d’adhésion n’annonce pas d’espèces. Pack à mise 200 : l’écran peut annoncer le surplus en espèces, sans part société prévue.

### 6.7 Autres écarts v1.0 → v3.0 déjà couverts ailleurs

Minimum 100, multi-packs, surplus espèces, insuffisance, push : §5. Ils s'appuient sur l'offre d'édition, donc après le §6.1.

---

## 7. Points encore ouverts — défauts conservés

| Point | Défaut conservé | Effet |
|---|---|---|
| Packs `CH-02` | A — choix jusqu'à une date limite | Délai actuel 30 jours jusqu'à `Q-04` |
| Packs `CH-03` | A — le pack fixe la mise | Le code ne l'impose pas encore ; à brancher si `CH-03` A est confirmé |
| Packs `CH-14` | A — le client choisit le pack | Sélecteur client conservé |
| Packs `CH-20`, `CH-21` | Ouverts | Aucun écran ; base §5.8 seulement |
| Packs `Q-01`…`Q-16` | Valeurs déjà en paramètres, ou vides | `Q-12` : aucun commercial habilité. `Q-14` : délai vide, pas de relance inventée. `Q-15` : paramètre global, défaut désactivé |
| « Valeurs indicatives » | En attente | Pas de chiffres inventés |
| Part déjà prélevée sur reçus et relevés client | Question §5.9 | Affichage actuel conservé |
| Personnel `Q-01`…`Q-09` | Taux 0 % | Le moteur accepte les taux |

---

## 8. Proposition par défaut — collecte insuffisante multi-packs

**Question non tranchée.** Pack par pack, ou solde entier ?

**Défaut proposé : pack par pack, dans une seule commande.** Un pack couvert est remis au prix pack. Un pack non couvert suit `CH-07` sur ses propres articles, sans dépasser le net restant. Le surplus d'un pack ne comble pas un autre pack, sauf choix explicite du membre à la remise.

**Autre option.** Somme des prix contre le solde net entier.

À confirmer avant le lot de remise multi-packs. Le catalogue, l'inscription et la clôture n'en dépendent pas.

---

## 9. Feuille de route des lots V2

Le catalogue passe en premier : offres, adhésion, clôture, remise, rapports et base crédit / comptant en dépendent. Pas d'estimation de charge.

| Lot | Contenu | Dépend de |
|---|---|---|
| **V2-C1** | Catalogue commun Stock > Packs, versions, usages, brouillon magasinier, activation gestionnaire. Reprise des `tontine_pack` existants en offres liées | Rien |
| **V2-C2** | Offres d'édition : ajout depuis le catalogue, ajustements prix / mise / agences / dates / quota, reprise d'édition, historique figé (`CH-18` B) | V2-C1 |
| **V2-C3** | Base Module 10 : offres crédit / comptant non publiables, répartition par opération, filtre de rapport par opération, sans écran | V2-C1, V2-C2 |
| **V2-P1** | Personnel : assiettes « com » et « recov » | Rien |
| **V2-P2** | Personnel : chef de recouvrement, non-cumul retards | V2-P1 |
| **V2-K1** | Minimum 100 pour tous ; adhésion tardive sans hausse | V2-C2 |
| **V2-K2** | Inscription avec pack **web et mobile dans le même lot**, conservation du pack à la décision espace client. Multi-packs, mise cumulée ou séparée, versement non multiple | V2-K1 |
| **V2-K3** | Montée de pack avec régularisation | V2-K2 |
| **V2-R1** | Inscription chef de recouvrement, après clôture, prise en charge, paramètre Acceptation directe, `CH-22` à `CH-24` | V2-K2 |
| **V2-K4** | `CH-13` A : commandes de pack à la clôture, une par membre, hors attentes de prise en charge | V2-K2, V2-R1 |
| **V2-K5** | Remise : pack obligatoire et **aucune espèce si la mise est 100** ; espèces seulement si la mise est d’au moins 200. Collecte insuffisante, un pack | V2-K4 |
| **V2-K6** | Insuffisance multi-packs, après confirmation du §8 | V2-K5, confirmation |
| **V2-K7** | Droits v3.0, notifications packs et prise en charge, rapports vie du pack / inscriptions au contrôle / filtre opération, push client. Écrans nouveaux sans part société prévue | V2-C3, V2-R1, V2-K4 |
| **V2-D** | Guide, index RAG, HTML, changelog, catalogue IA, memory-bank | Chaque lot d'écran ou de règle |

Les lots personnel peuvent avancer en parallèle du catalogue.

---

## 10. Réservation Flyway & SQLite

`V134` est la dernière migration. SQLite `v53`.

| Version | Lot | Contenu |
|---|---|---|
| `V135` | V2-C1 | `catalog_pack`, versions, articles, usages, historique, droits catalogue |
| `V136` | V2-C2 | `tontine_pack.catalog_pack_version_id`, reprise des packs existants, unicité offre / édition / pack |
| `V137` | V2-C3 | Offres `CREDIT` / `CASH` non publiables, `CHECK` d'opération |
| `V138` | V2-P1 / V2-P2 | Rubriques paie, unicités, sources de commission |
| `V139` | V2-K1 | Minimum 100, `CHECK` de mise d'offre, `CHECK` `formula_type` |
| `V140` | V2-K2 | `tontine_member_pack`, allocations de collecte, packs de la commande |
| `V141` | V2-K3 | Régularisation de changement de pack |
| `V142` | V2-R1 | Prise en charge, inscription tardive, paramètre Acceptation directe |
| `V143` | V2-K5 | Unicité de la sortie d'espèces par livraison ; FK du mouvement si la pièce de trésorerie est retenue |
| `V144` | V2-K7 | Jetons appareil, types de notification, habilitation commerciale d'adhésion |

| SQLite | Lot | Contenu |
|---|---|---|
| `v54` | V2-K2 / V2-R1 | Offres publiées, packs du membre, allocations, inscription RM et prise en charge |
| `v55` | V2-P2 | Taux « com », « recov », retards |

Tables paie hors catalogue IA. Tables catalogue, offres, liaison membre-pack et prise en charge : `schema-catalog.json` dans le même lot que la migration. Coût et marge du catalogue : hors exposition IA large, comme les marges pack actuelles.

---

## 11. Table « Cas qui faussent l'opération »

| Lot | Cas | Invariant | Test |
|---|---|---|---|
| V2-C1 | Reprise d'un pack d'édition déjà choisi | Offre liée à une version ; membre toujours sur la même offre ; composition inchangée | IT migration |
| V2-C1 | Magasinier active un pack | Refus ; statut brouillon | IT droit |
| V2-C2 | Nouvelle version après publication | L'offre publiée garde l'ancienne version | IT |
| V2-C3 | Publication d'une offre crédit | Refus ; aucune vente | IT |
| V2-P1 | Vente validée non recouvrée | « com » acquise ; « recov » absente | IT |
| V2-P2 | Retard du chef, taux retards > 0 | Une seule commission | IT |
| V2-K2 | Adhésion web, deux packs | Une adhésion, mise cumulée, deux liaisons | IT |
| V2-K2 | Même pack choisi sur le web et sur le mobile | Même mise, même refus si le pack est fermé ; aucun des deux écrans n’inscrit en pack sans l’autre parcours livré | IT + spec mobile |
| V2-K2 | Versement 400 sur mise 600 sans choix | Collecte refusée | IT |
| V2-R1 | Inscription après clôture sans contrôle de carnet | Refus | IT |
| V2-R1 | Prise en charge en attente | Commande et remise refusées ; collectes acceptées | IT |
| V2-K4 | Clôture rejouée | Une commande ouverte par membre | IT |
| V2-K4 | Membre en attente de prise en charge à la clôture | Pas de commande | IT |
| V2-K5 | Pack à mise 100, net au moins égal au prix | Articles du pack remis ; aucune sortie d’espèces | IT |
| V2-K5 | Pack à mise 200, net supérieur au prix | Articles remis et sortie d’espèces du surplus | IT |
| V2-K5 | Surplus pack à mise ≥ 200, échec de la sortie d'espèces | Ni stock, ni vente, ni statut livré | IT |
| V2-K5 | Formule libre avec reliquat | Dépôt compte inchangé | IT |
| V2-K5 | Pack à mise 100, net supérieur au prix | Pas d’espèces ; destination de l’écart selon la réponse au §5.5 | IT après confirmation |
| V2-K7 | Push ou aperçu d'adhésion | Pas de part société prévue | IT |
| V2-K7 | Reçu de collecte existant | Ligne de part déjà prélevée inchangée tant que la question §5.9 est ouverte | Contrôle HTML |

---

## 12. Checklist de validation

- [ ] Backend : tests du lot, `ModularityTests`, montée Flyway sur PostgreSQL 15.
- [ ] Unicités et `CHECK` du §10 posés en base.
- [ ] Catalogue livré avant tout lot d'offre, d'adhésion pack ou de base crédit / comptant.
- [ ] `CH-13` A couvert par V2-K4. Inscription avec pack livrée ensemble sur le web et le mobile (V2-K2).
- [ ] Pack à mise 100 : remise du pack, aucune espèce. Espèces seulement à partir d’une mise de 200. Écart d’un pack à 100 au-dessus du prix : question §5.5 non tranchée au-delà du défaut proposé.
- [ ] Client : pas de part société prévue sur les écrans nouveaux. Part déjà prélevée : question §5.9 non tranchée dans le code.
- [ ] Guide, index RAG, HTML, changelog, catalogue IA si DDL.
- [ ] Points ouverts du §7 non tranchés au-delà des défauts.
- [ ] Défaut multi-packs du §8 confirmé avant V2-K6.

---

## Sources de lecture

- Plans : `.cursor/plans/plan_implementation_migration_2027.plan.md`, `.cursor/plans/ordre_migration_frontend_2027.plan.md`.
- Cahier dépôt packs tontine v1.0 ; cahiers joints packs v2.1 et v3.0 ; personnel v1.0 et v2.0.
- Code : `TontinePack`, `TontinePackCatalogService`, `V113`, `V114`, `TontineService.registerMember`, `tontine-enroll.component.ts`, `TontineSessionClosureService`, `TontineMembershipRequestService`, `TontineV2OrderAndSelfServiceController`, `DailyEarningsCalculator`, `V118`.
