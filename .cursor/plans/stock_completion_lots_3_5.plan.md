# Plan — Compléter les lots 3, 5 et 6 de la refonte du stock

**Statut : implémenté sur la PR 310 (lots T, R, P, Q et D, migration `V078`).** Décisions retenues : préparation obligatoire à l'écran (l'ancien endpoint et le mobile préparent implicitement), « reçu par » à l'écran et code de remise mobile reporté, manquant d'un retour imputé au commercial par un ajustement soumis à approbation.

Écarts avec le plan, assumés à l'implémentation :

- **Demandes.** La liste par étape est `GET /api/v2/commercial-stock-requests/board?stage=` (et non `GET ?stage=`, déjà pris par la recherche historique) ; la remise est `POST /{id}/hand-over {receivedBy}` (et non `deliver`, qui reste la livraison historique sans préparation). Les demandes miroirs d'une demande v1 sont validées et remises par le flux v1 (`LegacyStockRequestGateway`), plafonné par le préparé.
- **Retours.** Les endpoints sont sous `/api/v2/commercial-stock-returns` : `board`, `counters`, `{id}`, `{id}/inspect`, `{id}/validate`, `{id}/refuse` (motif obligatoire) et `commercials/{username}/stats?days=90`. Le bon revient au stock par un nouveau lot au coût du retour (le lot d'origine n'est pas tracé chez le commercial) ; la décision par ligne est fixe (abîmé et périmé en quarantaine puis rebut, manquant imputé), sans revente à prix réduit. Les retours miroirs passent par le flux v1 (`LegacyStockReturnGateway`), qui n'entre au magasin que le non manquant. La quarantaine est un compteur de la position, hors stock physique et hors lots FIFO : l'ajustement d'origine `RETURN_QUARANTINE` la sort à l'approbation et la remet en stock au refus ; celui d'origine `RETURN_MISSING` ne bouge aucun stock.
- **Tableau de bord.** `GET /api/v2/stock/dashboard` porte la partie magasin. Les demandes et les retours (module `commercialstock`, dont l'inventaire ne dépend pas) sont lus par l'écran sur leurs compteurs. L'écran est `/stock/tableau-de-bord`, en tête du menu Magasin ; la page d'accueil générique du module reste en place.
- **Base.** `V078` corrige aussi les contraintes `ck_csr_status` et `ck_csret_status` posées en `V070`, qui refusaient `PREPARED` et `INSPECTED`.

Complète `stock_redesign.plan.md` (§6.1, 6.2, 6.5, 6.6, 6.8 et contrat des écrans 01, 05 à 09). Livraison prévue sur la PR 310.

## 1. Constat

La PR 310 annonce les « Lots 1 à 6 implémentés ». Un audit du code contre le plan montre que plusieurs éléments des lots 3, 5 et 6 manquent ou s'arrêtent à la base de données.

| Élément du plan | Lot | État réel |
|---|---|---|
| Réception depuis un bon de commande, n° de BL, quantités reçues et refusées (§6.2, écran 05) | 3 | **Base seule.** `V072` ajoute fournisseur, bon de commande, BL, facture, quantités commandées, reçues, acceptées, refusées et motif. Mais l'entité `StockReception` ne les reprend pas, la saisie passe toujours par `ArticlesController.makeStockEntries`, et l'API reste en `/api/v1/stock-receptions`. |
| Bon de commande mis à jour par les réceptions (`PARTIALLY_RECEIVED`, `RECEIVED`) | 3 | **Absent.** Rien n'alimente `PurchaseOrderLine.quantityReceived` : un bon reste « Envoyé » jusqu'à ce qu'on le solde à la main. |
| Préparation : bon de préparation, quantités prélevées, lots proposés, `PREPARED` (§6.5, écran 07) | 5 | **Absent.** Le statut `PREPARED` et les endpoints `preparation`, `prepare` et `picking-list.pdf` n'existent pas. |
| Remise avec « reçu par » ou code de remise | 5 | **Absent.** La remise est un simple `deliver`. |
| File des demandes par étape, couverture, compteurs, validation en lot, priorité (écran 06) | 5 | **Absent.** L'écran des demandes est l'ancien, sur l'API v1 ; l'API unifiée n'a ni étape, ni couverture, ni compteurs. |
| Retours contrôlés ligne par ligne, quarantaine, lot d'origine, imputation (§6.6, écran 08) | 5 | **Absent.** Un retour validé est réintégré en bloc, sans contrôle ; le moteur ne gère pas la quarantaine. |
| Réception d'un transfert avec quantités comptées et écart (§6.8, écran 09) | 5 | **Inaccessible.** Le service sait mettre l'écart en litige (`receiveTransferWithCounts`), mais l'endpoint `POST /transfers/{id}/receive` n'accepte pas les quantités : il reçoit toujours tout. Pas de filtre entrants / sortants, et l'écran affiche « Agence #id ». |
| Tableau de bord du stock (écran 01) | 6 | **Absent.** Seul l'ancien tableau de bord (`/api/v1/stock/dashboard`) existe. |

## 2. Principes

- **Une seule vérité.** Toutes les quantités passent par le moteur (`WarehouseStockService`) : positions, lots FIFO de l'agence et journal restent égaux après chaque étape. Le test d'invariant est étendu à la remise et aux retours.
- **La sortie physique a lieu à la remise.** On ne sort rien à la préparation : elle fixe les quantités prélevées et la décision d'écart. C'est la règle actuelle (« la sortie à la remise »).
- **Compatibilité.** Les anciens endpoints v1 et l'application mobile continuent de fonctionner. Ils délèguent au nouveau circuit et ne sont pas supprimés avant le Lot 7. Le statut des anciennes demandes reste `VALIDATED` pendant la préparation : l'ancien modèle ne connaît pas `PREPARED`.
- **Même socle que la PR.** Pagination serveur (`PageResponse`, `SortWhitelist`), état de la liste dans l'URL, permissions fines `V077`, documents via `StockDocument`, charte marine `#0a2472`, maquettes `docs/maquettes/stock/` 01 et 05 à 09.
- **Flyway.** Une seule migration, `V078`. Le Lot 7 est renuméroté `V079`–`V080` dans le plan, la règle et le skill.

## 3. Lots

### Lot R — Réception fournisseur v2 (écran 05)

**Serveur**
- **Entités.** Reprendre dans `StockReception` les colonnes de `V072` déjà en base : fournisseur, bon de commande, BL, facture, date et auteur de soumission. Dans `StockReceptionItem` : commandé, reçu, accepté, refusé, motif du refus.
- **API `/api/v2/stock/receptions`**, conforme au contrat :
  - liste filtrée et paginée ;
  - création depuis un bon de commande, lignes préremplies avec le reliquat, ou création libre avec un fournisseur ;
  - lecture et mise à jour des lignes ;
  - `submit`, `validate`, `refuse`, `cancel` ;
  - `validation-preview` : lots qui seront créés, reliquats de demandes servis, dépense.
- **Validation.**
  - Le moteur fait entrer la seule quantité **acceptée** dans les lots de l'agence. Il réalloue ensuite aux reliquats, écrit le journal et enregistre la dépense avec la référence de la réception et du fournisseur.
  - Il ajoute la quantité acceptée à `PurchaseOrderLine.quantityReceived`. Le bon passe seul en `PARTIALLY_RECEIVED` ou `RECEIVED`.
- **Contrôles.**
  - Un écart entre commandé et reçu est signalé.
  - Un prix hors tolérance par rapport au dernier prix d'achat exige un commentaire (nouveau paramètre `price_tolerance_percent`, 20 % par défaut).
  - Un magasinier ne valide jamais sa propre réception (règle existante).
  - Une réception validée ne peut être annulée que par un administrateur, et seulement si le disponible **de l'agence** suffit.
- **Ancien circuit.** `makeStockEntries` et l'API v1 délèguent au même service : une réception sans bon de commande reste possible.
- **Document.** Bon de réception v2 : commandé, reçu, refusé, motif, prix facturé, références BL et facture. Il remplace `stock-reception-sheet` pour les nouvelles réceptions.

**Web.** Écran Réception (maquette 05) :
- liste par statut, avec l'état dans l'URL ;
- création depuis un bon de commande ou libre ;
- saisie des lignes (reçu, refusé, motif, prix) ;
- panneau « À la validation » ;
- historique et bouton PDF.

Le bouton « Réceptionner » de l'onglet Commandes ouvre la réception préremplie.

### Lot P — Demandes de sortie, préparation, remise (écrans 06 et 07)

**Serveur** (`/api/v2/commercial-stock-requests`)
- **Statut.** Nouveau statut `PREPARED`. `V078` ajoute :
  - sur la demande : `prepared_at`, `prepared_by`, `handed_over_to`, `handed_over_at` ;
  - sur les lignes : `quantity_prepared` et `preparation_note`.
- **Liste par étape.** `GET ?stage=TO_VALIDATE|TO_PREPARE|READY|BACKORDER|DELIVERED|CLOSED`, avec la **couverture** de chaque demande (complète, partielle, plafond dépassé). S'y ajoutent `GET /counters` pour les onglets et `GET /kpis` : taux de service, délai entre validation et remise, reliquats ouverts.
- **Validation en lot.** `POST /bulk-validate { ids[] }` renvoie un résultat par demande. `PATCH /{id}/priority` change la priorité d'un reliquat, avec un motif obligatoire.
- **Bon de préparation.** `GET /{id}/preparation` renvoie les lignes triées par rayon, avec la quantité réservée et les lots proposés dans l'ordre FIFO de l'agence. `GET /{id}/picking-list.pdf` en donne la version imprimée, sans prix.
- **Préparation.** `POST /{id}/prepare { lines[{ itemId, quantityPrepared, gapDecision }] }` : aucune sortie de stock. Si moins est prélevé que réservé, deux décisions sont possibles :
  - `BACKORDER` : l'écart reste en reliquat ;
  - `TARGETED_COUNT` : l'écart reste en reliquat et un comptage ponctuel de l'article est créé.
- **Remise.** `POST /{id}/deliver { receivedBy }` sort par le moteur la quantité **préparée**, puis clôt les réservations consommées.
- **Compatibilité.** Un `deliver` sans préparation, appelé par l'ancien endpoint ou le mobile, prépare implicitement toute la quantité réservée.

**Web.**
- **Écran Demandes (maquette 06)** : onglets À valider, À préparer, Prêtes, Reliquats, Remises, Refusées ou annulées ; colonne couverture ; validation en lot ; indicateurs de service. Il remplace la liste actuelle, mais la création reste l'écran existant.
- **Écran Préparation (maquette 07)** : saisie des quantités prélevées et décision d'écart, bon de préparation PDF, remise avec « reçu par ».

### Lot T — Transferts : réception comptée (écran 09)

- `POST /transfers/{id}/receive` accepte en option `{ lines[{ itemId, quantityReceived, reason }] }` et appelle `receiveTransferWithCounts`. Sans corps, il reçoit tout, comme aujourd'hui.
- Côté liste : `direction=IN|OUT|ALL`, nom des agences dans les lignes, indicateurs transit et écarts.
- **Écran.** Onglets Entrants et Sortants, fenêtre « Compter ce qui est arrivé » avec motif par ligne, noms d'agences.

### Lot Q — Retours contrôlés (écran 08)

**Serveur**
- **Statut.** Nouveau statut `INSPECTED`. `V078` ajoute sur les lignes de retour : quantités bonne, abîmée, périmée et manquante, lot d'origine, décision. Sur le retour : date et auteur du contrôle.
- **Contrôle.** `POST /returns/{id}/inspect { lines[] }` : la somme des quatre quantités doit égaler la quantité déclarée.
- **Validation** par le moteur :
  - **bon** : réintégré dans le lot d'origine s'il est connu, sinon dans un lot au coût d'origine ;
  - **abîmé ou périmé** : entrée en **quarantaine** de la position (nouvelle méthode du moteur, hors disponible), puis ajustement de rebut créé et soumis à approbation ;
  - **manquant** : ajustement imputé au commercial, soumis à approbation, comme l'imputation d'inventaire.
- **Statistiques.** `GET /commercials/{username}/return-stats?days=90`.

**Web.** Écran Retours (maquette 08) : onglets À contrôler, À valider, Validés, Refusés ; contrôle ligne par ligne ; effet affiché avant validation ; statistiques du commercial.

### Lot D — Tableau de bord du stock (écran 01)

- `GET /api/v2/stock/dashboard?agencyId&period` :
  - points d'attention : ruptures, réceptions en attente, retours à contrôler, transferts en transit, inventaire en cours, clôture à faire ;
  - entrées et sorties sur six mois ;
  - demandes à servir ;
  - répartition du stock et comparaison des agences.
- **Écran** selon la maquette 01, avec le sélecteur de période. Il devient l'entrée du module Stock.

## 4. Ordre et volume

| Ordre | Lot | Dépend de | Volume estimé |
|---|---|---|---|
| 1 | T — transferts comptés | — | petit |
| 2 | R — réception v2 | — | moyen |
| 3 | P — demandes, préparation, remise | — | gros |
| 4 | Q — retours contrôlés et quarantaine | moteur (quarantaine) | moyen |
| 5 | D — tableau de bord | R, P, Q | moyen |

Chaque lot est livré par un commit séparé, avec ses tests, sur la PR 310.

## 5. Tests

- **Serveur.**
  - Tests unitaires de chaque service : réception (accepté, refusé, mise à jour du bon de commande, prix hors tolérance), préparation (décisions d'écart, préparation implicite), retours (répartition, quarantaine, imputation), transferts comptés.
  - Tests d'intégration PostgreSQL : l'invariant position = lots = journal est étendu à la remise après préparation, au retour avec quarantaine et au transfert reçu avec écart. Le bon de commande passe en `RECEIVED`.
  - Tests de sécurité des nouveaux endpoints.
- **Web.** Vitest sur les services et les décisions d'écran ; `ng build` ; contrôles `lazy-loading`, `architecture` et `design-tokens`.
- **Application.** Parcours complet dans l'application lancée : bon de commande, réception, demande, préparation, remise, retour, transfert.

## 6. Documentation

- Plan principal :
  - corriger le statut et ne déclarer un lot terminé qu'après vérification point par point ;
  - renuméroter le Lot 7 en `V079`–`V080`.
- Règle, skill, CHANGELOG.
- Guide utilisateur `stock_magasin.md`, sections réception, préparation, retours et transferts, puis régénération de l'index RAG.
- Catalogue IA pour les nouvelles colonnes.
- memory-bank.

## 7. Décisions demandées

1. **Préparation obligatoire avant la remise à l'écran ?** Recommandé : oui à l'écran. L'ancien endpoint et le mobile préparent implicitement toute la quantité réservée.
2. **Code de remise saisi sur le mobile du commercial** (`handover-confirm`) : maintenant, ou dans une version mobile ultérieure ? Recommandé : plus tard. « Reçu par » à l'écran suffit d'abord, et le code demande une publication mobile.
3. **Quantité manquante sur un retour** : imputation au commercial par un ajustement soumis à approbation, comme pour l'inventaire ? Recommandé : oui. Il n'existe pas aujourd'hui de « dette de stock » du commercial.
4. **Périmètre** : les cinq lots sur la PR 310, ou seulement T, R et P d'abord ?
