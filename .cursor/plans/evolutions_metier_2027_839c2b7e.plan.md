---
name: "Évolutions métier 2027"
overview: "Plan d’évolution en 4 lots indépendants, tirés de `migration-develop` et fusionnés vers cette branche : session tontine dès janvier, substitution d’articles en rupture, vérification secrétaire des nouveaux clients, et priorité du crédit échu à la livraison tontine."
todos:
  - id: "lot1-january-session"
    content: "Lot 1 : session annuelle 1er janvier → 30 novembre, contrôle carnet janvier, tests, guide, PR vers migration-develop"
    status: completed
  - id: "lot2-secretary-verification"
    content: "Lot 2 : vérification configurable (saisie commande autorisée ou non) + file secrétaire/gestionnaire/admin + garde commande/vente, V127, mobile v50, PR vers migration-develop"
    status: completed
  - id: "lot3-article-substitutes"
    content: "Lot 3 : substituts même type, proposition vente/commande/livraison, stock agence sans Articles.stockQuantity, V128, PR vers migration-develop"
    status: completed
  - id: "lot4-overdue-credit-tontine"
    content: "Lot 4 : imputation cotisation sur crédit échu à la livraison tontine, V129, récap web/mobile, PR vers migration-develop"
    status: completed
isProject: false
---

# Plan d’évolution : tontine, stock, clients, crédit

Branche de destination : **`migration-develop`**. Chaque lot part de `origin/migration-develop` et y revient par PR. Ne pas partir de `feat/customer-space-desktop-redesign`.

Versions actuelles sur cette ligne : Backend `2.48.1`, Frontend `3.31.2`, Mobile `3.9.1`, Espace client `0.25.2`. Prochaine migration Flyway libre : **`V127`**. SQLite mobile actuel : **`v49`**. Dernier paramètre `init-data` : **`[42]`**.

Les 4 demandes sont indépendantes. Les livrer en **4 PR**, dans cet ordre (du plus local au plus sensible pour l’argent) :

1. Session annuelle dès janvier
2. Vérification secrétaire des nouveaux clients
3. Substitution d’articles
4. Crédit échu prioritaire à la livraison tontine

Chaque lot qui touche vente, stock, tontine, commande, reçu ou synchro applique [`.cursor/skills/elykia-operations-rigor/SKILL.md`](.cursor/skills/elykia-operations-rigor/SKILL.md) : table des cas avant le code, un test par invariant. UI ou règle métier : guide + `python user-guide/generate_rag_index.py` + build MkDocs. DDL queryable : [`backend/src/main/resources/ai/schema-catalog.json`](backend/src/main/resources/ai/schema-catalog.json). Changelog et versions dans la même PR. Memory bank (`activeContext.md`) à rafraîchir.

**Droits.** Dans le processus métier, l’acte est confié au secrétaire. Tout acte ouvert au secrétaire l’est aussi, avec le **même droit déjà en place**, à `GESTIONNAIRE`, `ADMIN` et `SUPER_ADMIN`. En l’absence du secrétaire, le gestionnaire ou l’admin le fait directement : pas de nouvelle permission à demander, pas de délégation, pas de file d’attente distincte. Un test prouve chaque profil autorisé et le refus des autres (commercial, magasinier, chef de recouvrement).

```mermaid
flowchart LR
  subgraph lots [Lots vers migration-develop]
    L1[Lot1_SessionJanvier]
    L2[Lot2_VerifSecretaire]
    L3[Lot3_Substitution]
    L4[Lot4_CreditEchuTontine]
  end
  MD[migration-develop]
  L1 --> MD
  L2 --> MD
  L3 --> MD
  L4 --> MD
```

---

## Lot 1 — Session annuelle ouverte dès janvier

**Demande.** Ouvrir la session annuelle tontine depuis janvier par défaut.

**Décision retenue.** Nouvelles sessions : **1er janvier → 30 novembre**. La fin reste novembre (livraisons ensuite). Les sessions déjà en base gardent leurs dates.

**État actuel.** [`TontineService.ensureAnnualSession`](backend/src/main/java/com/optimize/elykia/tontine/application/TontineService.java) crée la session annuelle au premier accès avec `startDate = 1er février`, `endDate = 30 novembre`. Le contrôle carnet refuse janvier via `TONTINE_CALENDAR_MONTHS = {2..11}` dans [`TontineMemberFieldControlService`](backend/src/main/java/com/optimize/elykia/tontine/application/TontineMemberFieldControlService.java) **seulement si** les dates de session manquent. Le guide dit encore « février à novembre ».

**Changements.**

- Défaut de création : `LocalDate.of(year, 1, 1)` → `LocalDate.of(year, 11, 30)`.
- Mois de repli du contrôle carnet : `{1..11}` ; message « janvier–novembre ».
- Aligner les textes frontend / mobile / espace client / guide qui figent « février ».
- Recalcul de part société V3 : déjà basé sur les mois réellement cotisés ; ajouter un test janvier (1 jour cotisé en janvier = 1 mise société).
- Plafond prévisionnel de commande : vérifier [`TontineProjectedBalanceCalculator`](backend/src/main/java/com/optimize/elykia/tontine/domain/TontineProjectedBalanceCalculator.java) pour qu’un membre inscrit en janvier compte janvier dans les mois restants.
- **Pas de migration** des sessions existantes (ex. 2026 encore en fév.–nov.). Un gestionnaire peut avancer la date de début dans Paramètres tant que la session est ouverte.

**Branche / PR.** `feat/tontine-annual-session-january` → `migration-develop`.

**Tests.** Création annuelle = 1er janvier ; collecte et contrôle carnet acceptés en janvier ; session existante au 1er février inchangée ; V3 janvier.

**Hors lot.** Passer la fin au 31 décembre.

---

## Lot 2 — Vérification secrétaire des nouveaux clients

**Demande.** Paramètre on/off. Si activé, la commande d’un client non vérifié ne peut être ni validée ni transformée en vente. Il faut renvoyer à la vérification ; après vérification, on poursuit la vente à crédit (livraison de commande). La saisie de commande avant vérification reste possible par défaut, et un second réglage peut l’interdire.

**Décisions retenues.** Tous les **nouveaux** clients (saisie personnel web/mobile **et** inscription espace client). Acceptation, passage à prête, et vente (`POST /orders/{id}/sell`) sont bloqués tant que la vérification n’est pas faite. La **saisie** de commande avant vérification est configurable. L’acte de vérifier appartient au secrétaire au quotidien ; `GESTIONNAIRE`, `ADMIN` et `SUPER_ADMIN` le font aussi, sans permission supplémentaire. Le réglage des deux paramètres reste un droit de configuration (gestionnaire / admin), pas un acte de vérification.

**État actuel.** Les clients personnel naissent `ACTIVE`. Les inscriptions espace client naissent `PENDING` et ne peuvent pas commander (`requireActiveForNewOperation`). L’écran Inscriptions (`ROLE_VALIDATE_CLIENT_REGISTRATION`) n’est pas donné au secrétaire. Aucun paramètre ne bloque la validation de commande.

**Modèle.**

- Paramètre `CLIENT_SECRETARY_VERIFICATION_REQUIRED`, `init-data[43]`, défaut `false`, dans `application.yml` et `application-test.yml`. Réglage : Paramètres généraux.
- Paramètre `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION`, `init-data[44]`, défaut `true`. Lu seulement si la vérification est activée. `true` : la commande peut être saisie, pas validée ni vendue. `false` : même la saisie de commande est refusée tant que le client n’est pas vérifié.
- Colonnes sur `client` (`V127`) : `secretary_verification_status` (`NOT_REQUIRED` | `PENDING` | `VERIFIED` | `REJECTED`), `secretary_verified_at`, `secretary_verified_by`, `secretary_verification_note`.
- Clients déjà en base : `NOT_REQUIRED` (pas de rattrapage).
- Vérification **off** : création inchangée (`NOT_REQUIRED`). Le second paramètre est ignoré.
- Vérification **on** :
  - Client personnel : `ACTIVE` + `PENDING` (peut cotiser).
  - Saisie autorisée (`CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION = true`) : commande staff / mobile créable ; acceptation, prête et vente bloquées.
  - Saisie interdite (`false`) : [`OrderService.createOrder`](backend/src/main/java/com/optimize/elykia/sale/application/OrderService.java), panier espace client, et sélecteurs web/mobile refusent avec un message qui renvoie à la vérification. Aucune ligne de commande n’est écrite.
  - Inscription espace client : vérification et activation (`PENDING` → `ACTIVE`) dans le même acte. Si la saisie avant vérification est autorisée, le portail peut déposer une commande encore non vérifiée (garde d’activation assouplie pour ce seul cas). Si la saisie est interdite, le client attend la vérification avant le panier, comme aujourd’hui pour un `PENDING`.
  - Une commande déjà saisie avant le passage du second paramètre à `false` reste en base, toujours non validable tant que le client n’est pas vérifié.
- File **Clients à vérifier** (réutiliser / étendre [`frontend/src/app/features/client-registrations/`](frontend/src/app/features/client-registrations/)). Droit `ROLE_VERIFY_CLIENT` posé dès l’init sur `SECRETARY`, `GESTIONNAIRE`, `ADMIN`, `SUPER_ADMIN` (yml + `*PermissionsInit` si besoin). Le gestionnaire et l’admin voient le même écran et les mêmes boutons Vérifier / Rejeter. Aucun flux « demander l’accès » ni permission distincte pour les rôles supérieurs.
- `@PreAuthorize` : uniquement `ROLE_VERIFY_CLIENT` (les autorités Spring sont les permissions, pas le nom de profil).
- Garde unique `ClientSecretaryVerificationGuard` : `assertCanCreateOrder` si saisie interdite ; `assertCanValidateOrSell` toujours si vérification on. Appelée par `OrderService.createOrder`, [`OrderService.updateOrderStatus`](backend/src/main/java/com/optimize/elykia/sale/application/OrderService.java) (acceptation / prête) et [`OrderService.soldOrder`](backend/src/main/java/com/optimize/elykia/sale/application/OrderService.java). Pas de réservation de stock si l’acceptation est refusée.
- [`CreditSaleService.distribute`](backend/src/main/java/com/optimize/elykia/sale/application/CreditSaleService.java) : même garde de vente, pour ne pas contourner par une vente directe. En saisie interdite, la vente directe est refusée comme la création de commande.
- Mobile : SQLite `v50`, champ local + cache des deux paramètres, synchro. Saisie selon le second paramètre. Validation / livraison bloquées hors ligne ; à la synchro le serveur refuse si toujours `PENDING`.
- Rejet : `REJECTED` + motif ; commande éventuelle reste en attente, non vendable. Le rejet suit la même règle de droits que la vérification.

**Branche / PR.** `feat/client-secretary-verification` → `migration-develop`. Flyway `V127`.

**Cas qui faussent l’opération (extrait).** Vérification off = aucun blocage, second paramètre ignoré. Vérification on + saisie autorisée + `PENDING` = commande créée, acceptation et vente refusées, rien n’est réservé. Vérification on + saisie interdite + `PENDING` = création refusée, aucune commande écrite. Vérifié = saisie et vente possibles. Rejeu de vente. Secrétaire vérifie. Gestionnaire vérifie sans droit ajouté. Admin vérifie sans droit ajouté. Commercial / magasinier refusés. Seul le droit de réglage change les deux paramètres. Client d’une autre agence invisible. Synchro mobile d’une vente ou d’une création refusée : la pièce reste au téléphone. Commande déjà acceptée avant activation du paramètre : la vente reste bloquée si le client est encore `PENDING`.

**Hors lot.** Vérification avant adhésion ou commande tontine (non demandé).

---

## Lot 3 — Substitution d’articles en rupture

**Demande.** Un article peut avoir plusieurs substituts. En **vente, commande ou livraison**, si le stock est à 0 **ou insuffisant** pour la quantité, on propose automatiquement les substituts encore en stock. L’opérateur choisit. Chaque article garde **son** prix : le substitut est facturé à son propre prix. Un article et son substitut ont toujours le **même** `Articles.type`.

**État actuel.** Catalogue plat [`Articles`](backend/src/main/java/com/optimize/elykia/inventory/domain/Articles.java). Aucun graphe de variantes. La substitution n’existe que pour les packs tontine (`tontine_pack_substitution_request`), sans écran. Les sélecteurs masquent le stock 0 ou bloquent (`Stock manquant`, `Stock tontine insuffisant`). Les commandes n’ont pas de proposition de substitut.

**Stock : vérité par agence, plus `Articles.stockQuantity`.** Le stock magasin est `WarehouseStockPosition` de l’agence ; le stock terrain est `CommercialStockPosition`. `Articles.stockQuantity` / `reservedQuantity` peuvent rester en colonnes dépréciées, mais **aucun code métier ne doit plus les lire ni les écrire**. La règle stock l’interdit déjà hors projection moteur. Des lectures restent pourtant dans le code actuel — c’est un défaut à corriger dans ce lot, au moins sur tout chemin de disponibilité, substitution, besoin ou liste :

- [`TontinePackTrackingAndDeliveryService`](backend/src/main/java/com/optimize/elykia/tontine/application/TontinePackTrackingAndDeliveryService.java) : besoins packs et `assertReplacementStockAvailable`
- [`ArticleListItemDto`](backend/src/main/java/com/optimize/elykia/inventory/web/dto/ArticleListItemDto.java) : repli liste articles
- [`ArticlesService`](backend/src/main/java/com/optimize/elykia/inventory/application/ArticlesService.java), [`ArticleHistory`](backend/src/main/java/com/optimize/elykia/inventory/domain/ArticleHistory.java), [`StockMovementService`](backend/src/main/java/com/optimize/elykia/inventory/application/StockMovementService.java)
- [`FifoStockValuationService`](backend/src/main/java/com/optimize/elykia/inventory/application/FifoStockValuationService.java), [`FifoStockActivationService`](backend/src/main/java/com/optimize/elykia/inventory/application/FifoStockActivationService.java), [`LegacyStockValuationAdapter`](backend/src/main/java/com/optimize/elykia/inventory/application/LegacyStockValuationAdapter.java)
- [`ArticleWarehouseReservationBook`](backend/src/main/java/com/optimize/elykia/inventory/application/ArticleWarehouseReservationBook.java)
- [`BiSalesAnalyticsService`](backend/src/main/java/com/optimize/elykia/bi/application/BiSalesAnalyticsService.java)

Chaque lecture est remplacée par la position d’agence (`WarehouseStockPort` / `WarehouseStockPosition`) ou le stock commercial selon le canal. Un test (ou contrôle CI) refuse tout `article.getStockQuantity()` / `getReservedQuantity()` hors getters dépréciés de l’entité. Mobile : le champ local `stockQuantity` du catalogue ne sert plus de disponible magasin ; le disponible vient de `warehouseAvailableQuantity` ou du stock commercial.

**Modèle (`V128`).**

- Table `article_substitute` : `article_id`, `substitute_article_id`, `sort_order`, unique `(article_id, substitute_article_id)`, pas d’auto-référence.
- Contrainte métier à l’enregistrement : `original.type` égal à `substitute.type` (égalité stricte, casse et espaces normalisés comme à la saisie article). Un substitut d’un autre type est refusé. Si le type d’un article change plus tard, les liens devenus incompatibles sont retirés ou bloquent le changement, avec message métier.
- Catalogue global (comme `Articles`). Disponibilité lue uniquement sur le stock **canonique** du canal et de l’agence :
  - vente crédit / commande commercial / tontine terrain : `CommercialStockFacade.availableForSale` (`CREDIT` ou `TONTINE`)
  - caisse / démarrage crédit magasin / réservation commande magasin : `WarehouseStockPort.getAvailableQuantity(agencyId, articleId)`
- API : CRUD sur la fiche article (liste des candidats filtrée sur le même `type`) ; `GET /api/v1/articles/{id}/substitutes?channel=&commercial=&quantity=` ne renvoie que les substituts de même type dont le disponible d’agence / commercial couvre au moins 1.

**Parcours.**

- Fiche article web : liste ordonnée des substituts, uniquement parmi les articles du même type. Saisie par qui a déjà `ROLE_EDIT_ARTICLE` (secrétaire inclus) ; gestionnaire et admin conservent ce droit, sans permission nouvelle.
- Sélecteurs : [`article-selector`](frontend/src/app/shared/components/article-selector/) (ventes **et** commandes), POS [`sale-pos`](frontend/src/app/features/sale/pages/sale-pos.component.ts), formulaire de commande web, panier espace client, modale livraison tontine, mobile distribution crédit, commande mobile, [`tontine-article-picker-modal`](mobile/src/app/features/tontine/).
- Déclenchement : disponible `<` quantité demandée (y compris 0), y compris à la saisie, l’acceptation et le passage à prête d’une commande. Proposition, pas de remplacement silencieux.
- Ligne enregistrée = article substitut, quantité choisie, **prix du substitut**. Traçabilité : `substituted_from_article_id` sur les lignes de vente, **commande** et livraison tontine (la colonne pack existe déjà sur `tontine_delivery_item`).
- Stock débité / réservé = stock du substitut, sur la position de l’agence ou du commercial. Reliquat de l’article d’origine non créé automatiquement.
- Packs tontine : le flux manuel magasinier/gestionnaire reste ; le contrôle de stock du remplaçant et le calcul des besoins passent sur `WarehouseStockPosition` de l’agence, plus `Articles.stockQuantity`.

**Branche / PR.** `feat/article-substitutes` → `migration-develop`. Flyway `V128`. Mobile SQLite `v51` (table locale des substituts, filtrée ensuite par stock local d’agence / commercial).

**Cas.** Substitut d’un autre type : refusé à l’enregistrement. Substitut lui-même à 0 sur l’agence : non proposé. Deux substituts de même type : les deux listés. Prix distincts. Commande : proposition si stock insuffisant, ligne enregistrée = substitut. Rejeu de vente ou de commande. Stock commercial vs magasin d’agence selon le canal. Aucune décision de stock ne lit `Articles.stockQuantity`. Annulation : le stock rendu est celui du substitut livré.

---

## Lot 4 — Crédit échu prioritaire à la livraison tontine

**Demande.** Un membre tontine dont le crédit a dépassé la date de fin et n’est pas soldé ne peut pas être livré sans traiter ce crédit. La cotisation tontine solde d’abord le crédit. S’il reste un disponible, il prend des articles à hauteur de ce reste. Si la cotisation ne suffit pas, tout part au crédit et il n’a rien pour la tontine.

**Décisions retenues.** Retard = crédit `INPROGRESS` de type vente crédit, `expected_end_date < aujourd’hui`, reste > 0. Les mises en retard **avant** la date de fin ne déclenchent pas la règle. Le traitement a lieu **à la livraison**, pas à la commande.

**État actuel.** [`TontineDeliveryService.deliverDelivery`](backend/src/main/java/com/optimize/elykia/tontine/application/TontineDeliveryService.java) ne lit pas les crédits du client. Un client peut avoir crédit en cours et tontine en même temps. Aucun virement cotisation → crédit.

**Règle à la remise (session `CLOSED`, livraison directe comprise).**

```mermaid
flowchart TD
  start[DemandeDeLivraison]
  late{CreditEchuNonSolde}
  start --> late
  late -->|non| normal[Livraison habituelle]
  late -->|oui| settle[Imputer availableContribution sur le reste du credit]
  settle --> leftover{Reste cotisation apres imputation}
  leftover -->|0| none[Aucune marchandise tontine]
  leftover -->|positif| cap[Plafond articles = reste]
  cap --> deliver[Livrer au plus ce plafond]
```

- Plusieurs crédits échus : imputer du plus ancien (`expected_end_date`, puis id).
- Montant imputé = `min(availableContribution, somme des restes échus)`.
- Écriture crédit : [`CreditRecoveryUseCase`](backend/src/main/java/com/optimize/elykia/sale/api/CreditRecoveryUseCase.java) avec une nouvelle origine `TONTINE_CONTRIBUTION` (`publishesCollectionEventImmediately = false`) : l’argent a déjà été encaissé en cotisation, il ne doit pas compter une seconde fois dans le « à verser ».
- Journal `V129` `tontine_credit_settlement` : membre, crédit, montant, livraison, auteur. Annulation de livraison : extourne du recouvrement encore en vie + restitution de la cotisation imputée.
- Si imputation partielle du crédit (cotisation insuffisante) : crédit réduit mais encore ouvert ; membre `SETTLED_NO_DELIVERY` ; pas de vente tontine.
- Si reste cotisation > 0 : plafond articles = ce reste (après part société déjà appliquée). Commande trop élevée : réduire avant remise, comme le plafond actuel.
- Commande tontine **avant** clôture : toujours autorisée ; le récap **Livrer** (web + mobile) affiche crédit échu, imputation, reste livrable.
- Port Modulith : `tontine` → `sale :: api` (déjà unidirectionnel). Pas d’accès direct de `tontine` aux repositories `sale`.

**Branche / PR.** `feat/tontine-delivery-overdue-credit` → `migration-develop`. Flyway `V129`. Mobile : le récap de livraison lit le crédit local / serveur ; hors ligne, si le téléphone ne peut pas connaître le reste crédit à jour, la remise est refusée jusqu’à synchro (évite de livrer sans imputer).

**Cas.** Date de fin = aujourd’hui : pas encore échu. Crédit soldé le matin : livraison normale. Cotisation 10 000, crédit 12 000 : 10 000 au crédit, 0 article. Cotisation 10 000, crédit 3 000, commande 8 000 : 3 000 au crédit, livraison plafonnée à 7 000. Deux livraisons simultanées : un seul règlement. Rejeu de remise. Session encore `ACTIVE` : pas de remise, donc pas d’imputation. Annulation après imputation partielle.

---

## Commun à chaque PR

- Partir de `origin/migration-develop`, PR vers `migration-develop`.
- Backend : tests d’intégration des gardes + `ModularityTests`.
- Frontend / mobile : tests unitaires des nouveaux écrans et sélecteurs.
- Guide métier (libellés d’écran), index RAG, HTML `frontend/src/user-guide/`. Page secrétaire : son parcours de vérification. Pages gestionnaire et admin : le même acte, décrit comme une action qu’ils peuvent faire, sans comparer les profils.
- Tests de droits : secrétaire, gestionnaire et admin passent ; les autres profils sont refusés.
- `schema-catalog.json` dès `V127`/`V128`/`V129`.
- Incrément SemVer **mineur** (fonction visible) des composants touchés.

## Hypothèses déjà tranchées

- Session : 1er janvier → 30 novembre ; sessions déjà créées inchangées.
- Substituts : proposition en vente, **commande** et livraison si stock 0 ou insuffisant ; choix opérateur ; prix du substitut ; même `Articles.type` ; disponible lu sur le stock d’agence / commercial, jamais `Articles.stockQuantity`.
- Vérification : tous les nouveaux clients ; validation et vente bloquées tant que non vérifié. Saisie de commande avant vérification : autorisée par défaut (`CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION = true`), interdite si le paramètre passe à `false`.
- Droits : tout acte du secrétaire est aussi possible pour gestionnaire, admin et super-admin, avec le même droit, sans demande supplémentaire.
- Crédit : seulement date de fin dépassée ; règlement à la livraison tontine.