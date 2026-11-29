---
name: stock-redesign
description: >
  Règles d'implémentation de la refonte du stock magasin et des inventaires ELYKIA
  (plan .cursor/plans/stock_redesign.plan.md, maquettes docs/maquettes/stock/).
  À appliquer pour toute tâche qui touche le stock magasin, les réceptions, les
  réservations, les demandes et retours des commerciaux, les transferts entre agences,
  les inventaires, les ajustements, la valorisation FIFO, la clôture du stock, ou un
  écran / endpoint / migration du module Stock & Logistique. Fixe les invariants
  (une seule source de vérité, un seul moteur, un seul journal), le contrat API,
  la pagination et la définition de « terminé » par lot.
---

# Refonte du stock magasin et des inventaires

Ce skill complète `frontend-module-ui-migration` (navigation, vocabulaire, tokens) et `frontend-ui-style` (structure d'une page). Il ne les remplace pas.

## À lire avant d'implémenter

| Quoi | Où |
|---|---|
| Proposition validée : constats, processus, rôles, lots | `.cursor/plans/stock_redesign.plan.md` (§3 constats, §6 processus, §7 droits) |
| Contrat API écran par écran | même plan, §10.4 |
| Données calculées et pagination | même plan, §10.5 et §10.6 |
| Maquettes (référence visuelle et textes) | `docs/maquettes/stock/` (`index.html`) |
| Modèles canoniques vs dépréciés | `memory-bank/systemPatterns.md`, tableau « Modèles de Stock & Portefeuille » |

Avant de coder un lot, vérifier dans le plan que les questions métier (§14) qui le concernent ont une réponse. Sinon, demander au propriétaire.

## 1. Invariants (non négociables)

1. **Une seule vérité par agence.** Le stock d'un article dans une agence est sa `WarehouseStockPosition`. La somme des lots ouverts de l'agence (`ArticleStockLot`, `agency_id` non nul) vaut `on_hand_quantity`. Ne **jamais** lire ni écrire `Articles.stockQuantity` / `Articles.reservedQuantity` dans du nouveau code ; ne pas en ajouter de lecteur. Ces colonnes sont une projection en lecture seule (`updatable = false`), recalculée par le moteur seul (`ArticlesRepository.refreshStockProjection`) jusqu'au Lot 7.
2. **Un seul écrivain.** Seul le moteur de mouvement (`StockMovementEngine`, évolution de `WarehouseStockService`) modifie une position, un lot, une réservation ou le journal. Les autres services (réception, demandes, retours, ventes comptant, crédit magasin, tontine, transferts, inventaires, ajustements) appellent le moteur via un port (`WarehouseStockPort` pour les modules hors `inventory`), dans **la même transaction** que leur document.
3. **Un seul journal.** `WarehouseStockLedgerEntry` est l'unique historique. Ne plus écrire `ArticleHistory` ni `StockMovement` (lecture seule jusqu'à leur archivage, lot 7).
4. **Agence explicite.** Tout document porte `agency_id`. Pas de repli « agence par défaut » dans le nouveau code, pas de consommation de lots d'une autre agence.
5. **Un document par mouvement.** Chaque écriture du journal référence un document (`document_type`, `document_id`) et, pour une correction, un motif (`reason_code`).
6. **Séparation des rôles.** Celui qui saisit un document ne l'approuve pas (réception, ajustement, écart d'inventaire, clôture). Les droits se contrôlent par permission `ROLE_*` dans `@PreAuthorize`, jamais par le nom du profil (`currentUser.is(...)`).
7. **Gel ciblé.** Un inventaire gèle les seules positions comptées (`frozen_by_count_id`) ; le moteur refuse toute sortie sur une position gelée, quel que soit l'appelant (y compris `commercialstock` et transferts).
8. **Périodes closes.** Le moteur refuse un mouvement daté dans une `StockPeriod` close.
9. **Vocabulaire.** Jamais « domaine » dans l'interface : « module », « fonctionnalités ».

## 2. Cycle de vie d'un document

Chaque document (bon de commande, réception, demande, retour, transfert, ajustement, inventaire, période) suit ce schéma :

- statut en énumération fermée, transitions dans une méthode de l'entité (`submit()`, `approve(actor)`…) qui lève une `CustomValidationException` si la transition est interdite ;
- colonnes d'étape horodatées en GMT (`created_at`, `submitted_at`, `approved_at`… + auteur) pour les délais du tableau de bord ;
- verrou pessimiste du document (`findByIdForUpdate`) puis des positions dans l'ordre croissant de `article_id` (évite les interblocages) ;
- idempotence : une transition déjà faite ne rejoue pas le mouvement (le mobile peut renvoyer une requête).

## 3. Contrat API

- Préfixe `/api/v2/stock/**` pour le magasin ; `/api/v2/commercial-stock-requests/**` pour demandes et retours. Pas de nouvel endpoint sous `/api/v1` ni sous `/api/v2/warehouse-stocks` (déplacé).
- Réponse enveloppée par `ResponseUtil.successResponse(...)` comme le reste de l'application.
- Les endpoints hérités (`/api/stock-requests`, `/api/stock-returns`, `/api/v1/stock-tontine-*`, `/api/v1/inventories`, `/api/v1/inventory-reconciliation`) ne reçoivent plus de fonctionnalité : au lot 1 ils **délèguent** au service canonique, au lot 7 ils disparaissent.
- Un écran = les endpoints listés au §10.4 du plan. Si une maquette montre une donnée absente du contrat, compléter le plan avant de coder.

## 4. Pagination

Toute liste qui grossit avec le temps ou le catalogue est **paginée côté serveur** (liste exhaustive au §10.6 du plan). Recette :

**Backend**

```java
@GetMapping("/positions")
@PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT')")
public ResponseEntity<Response> positions(
        @RequestParam(required = false) Long agencyId,
        @RequestParam(required = false) String q,
        @RequestParam(required = false) StockState state,
        @PageableDefault(size = 20, sort = "articleName") Pageable pageable) {
    Pageable safe = SortWhitelist.of("articleName", "available", "coverageDays", "fifoValue").apply(pageable);
    return ResponseEntity.ok(ResponseUtil.successResponse(
            PageResponse.of(positionQueryService.search(agencyId, q, state, safe))));
}
```

- taille par défaut 20, maximum 100 (`spring.data.web.pageable.max-page-size: 100`) ;
- tri sur liste blanche (propriété inconnue → 400) ;
- `PageResponse<T>` (module `shared`, `web/`) : `{ content, page: { size, number, totalElements, totalPages } }`, même forme que le mode `VIA_DTO` déjà actif ;
- filtres dans la requête JPQL / SQL (paramètre facultatif typé `CAST(:q AS String)`), `countQuery` écrite à la main dès qu'il y a une jointure ; jamais de `findAll()` filtré en Java ;
- totaux, compteurs d'onglets, indicateurs : endpoint `/summary` ou `/counters` avec **les mêmes filtres** ;
- valeur triable ou filtrable = colonne en base (état, couverture : §10.5 du plan) ;
- export : endpoint en flux (`StreamingResponseBody`) ;
- index de la requête créés dans la migration du lot.

**Frontend**

- type `ElyPage<T>` (`shared/models`) aligné sur `PageResponse` ;
- `ely-paginator` (`shared/ui`) dans le pied de `ely-data-table` (`[elyTableFooter]`) : « 1–20 sur 348 », 20 / 50 / 100, pages avec ellipse ;
- page, taille, tri et filtres dans les paramètres d'URL ; filtre modifié → page 0 ; recherche avec `debounceTime(300)` ;
- pas de pagination côté client sur une liste serveur, pas de chargement « tout » puis découpe.

**Listes bornées non paginées** : agrégats du tableau de bord, points d'attention (10 + « tout voir »), positions d'un article par agence, lignes d'un document (plafond 200 contrôlé à la création), motifs, liste de contrôle de clôture.

**Mobile** : SQLite paginé localement (`LIMIT` / `OFFSET`, défilement infini) ; synchronisation descendante par curseur `updatedSince` + page.

## 5. Migrations

- Numéros à partir de `V079` (`V072`–`V078` pris par la refonte, `V079`–`V080` prévus pour le Lot 7, plage `V052`–`V061` réservée à `main`) ; vérifier le dernier numéro de `backend/src/main/resources/db/migration/` et `.github/scripts/check-flyway-versions.py` avant d'en créer une.
- Toute DDL met à jour `backend/src/main/resources/ai/schema-catalog.json` (règle `update-ai-schema-catalog-on-ddl-change`).
- Les colonnes héritées (`articles.stock_quantity`, `reserved_quantity`, tables `article_history`, `stock_movement`) ne sont supprimées qu'au lot 7, après observation en production.

## 6. Tests attendus

- Unitaires : transitions de chaque document, calcul des suggestions, tolérances d'inventaire, choix des lots FIFO.
- Intégration (Testcontainers PostgreSQL) sur chaque chemin de mouvement : après l'opération, `on_hand` = somme des lots ouverts de l'agence = solde du journal, et `Articles.stock_quantity` **n'a pas bougé**.
- Gel : une sortie sur une position gelée échoue, depuis chaque appelant.
- Pagination : taille max respectée, tri hors liste blanche refusé, `summary` cohérent avec la somme de toutes les pages.
- Droits : un profil sans la permission reçoit 403 ; l'auteur ne peut pas approuver.

## 7. Définition de « terminé » pour un lot

- [ ] Endpoints du §10.4 concernés livrés, paginés selon §10.6
- [ ] Écrans conformes aux maquettes (textes, ordre, composants `shared/ui`), routes enregistrées dans `core/navigation/app-modules.registry.ts`
- [ ] Tests §6 verts, `ModularityTests` vert
- [ ] Changelog par composant (skill `keep-changelog`), versions alignées (mobile : skill `mobile-version-bump`)
- [ ] Guide utilisateur (pages magasinier, chef magasinier, gestionnaire) + index RAG régénéré (règles `update-user-guide-on-ui-or-business-change`, `user-guide-rag-index-sync`)
- [ ] `schema-catalog.json` à jour si DDL
- [ ] `memory-bank/` à jour (`activeContext.md`, `progress.md`, `decisions.md` si décision)
- [ ] Plan `.cursor/plans/stock_redesign.plan.md` : lot coché, écarts au plan notés

## Documents imprimables

- Un document du stock = un `StockDocument` construit par `StockDocumentService`, rendu par `StockDocumentRenderer` (PDF : gabarit unique `templates/stock-document.html` ; Excel : même contenu). Ne pas créer de gabarit Thymeleaf par document.
- Endpoint `GET …/{id}/pdf` (ou `.xlsx`) avec **la même** `@PreAuthorize` que la lecture du document ; réponse via `StockFileResponses`.
- Pas de prix sur les documents de terrain (feuille de comptage, bon de transfert, bon de préparation) ; jamais la quantité système sur la feuille de comptage.
- Listes volumineuses : Excel en flux avec `StockSheetWriter` (SXSSF), jamais un PDF.
- Côté web : `StockV2Service.download(path, nom)`, jamais un lien `href` (le jeton ne part pas).
