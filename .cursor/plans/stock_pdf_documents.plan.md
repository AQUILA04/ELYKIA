# Plan — Documents PDF du stock magasin (refonte v2)

**Statut : Lots A et B livrés, avec les exports Excel (Backend `2.20.0`, Frontend `3.8.0`, PR 310).** Lot C à faire avec les écrans manquants ; Lot D livré en Excel (positions, journal) plutôt qu'en PDF. Complète le plan `stock_redesign.plan.md` (principe n° 2 : « un document par opération »). Pas de migration Flyway.

## 1. Constat

La refonte (PR 310) a créé les documents métier du stock v2, mais aucun ne se télécharge en PDF.

| Document | PDF aujourd'hui |
|---|---|
| Réception (ancienne), réceptions du jour | ✅ `stock-reception-sheet`, `stock-receptions-daily-sheet` (couleur historique `#003366`) |
| Demandes de sortie, retours (anciens écrans) | ✅ fiche par période, sélection ou unité |
| Bon de commande « calculé » (`/api/v2/warehouse-stocks/restock-order/pdf`) | ✅ backend, mais aucun bouton ; calculé sur les seules demandes en attente |
| Fiche de contrôle de l'ancien inventaire global | ✅ ancien écran seulement |
| **Bon de commande fournisseur v2** (`PurchaseOrder`) | ❌ |
| **Bon de transfert inter-agences** | ❌ |
| **Bon d'ajustement** | ❌ |
| **Feuille de comptage** et **rapport d'inventaire** (campagne v2) | ❌ |
| **Rapport de clôture mensuelle** | ❌ |
| **Bon de préparation** | ❌ (l'étape de préparation n'existe pas encore côté backend) |
| État des positions, journal | export CSV seulement |

## 2. Principes communs

- **Un seul gabarit.** Nouveau fragment Thymeleaf `templates/pdf/stock-document.html` conforme aux skills `elykia-pdf-style` et `elykia-document-design` : mode clair, bande de marque 10 px, marine `#0a2472`, en-tête de tableau sur fond pâle, pagination n/N par `PdfHtmlRenderer`, identité par `PdfDocumentIdentity`. Jamais `#003366`. Les anciens gabarits ne sont pas migrés.
- **Structure identique pour tous les bons.** Titre et numéro du document, statut, agence, dates, auteur et validateur ; tableau des lignes ; totaux ; motif ou commentaire ; cadres de signature (« Établi par », « Validé par », « Reçu par » selon le document).
- **Généré à la demande**, à partir des données en base, sans stockage. Le rapport de clôture lit l'instantané de valorisation figé : il est donc identique à chaque téléchargement.
- **Prix.** Les montants (coût FIFO, prix convenu) figurent sur les documents de gestion (bon de commande, ajustement, rapport d'inventaire, clôture). Ils sont absents des documents de terrain (feuille de comptage, bon de transfert, bon de préparation).
- **Feuille de comptage à l'aveugle** : la quantité système n'est jamais imprimée, comme à l'écran.
- **Droits.** Chaque PDF reprend exactement la permission de lecture du document (`@PreAuthorize`) et le contrôle d'agence du service. Aucune nouvelle permission.
- **Nom de fichier** : `<TYPE>-<référence>.pdf` (ex. `BC-2026-00042.pdf`), en-tête `Content-Disposition: attachment`.
- **Code** : un service `StockDocumentPdfService` dans `inventory/application` (un modèle de contexte par document), des endpoints `GET …/{id}/pdf` dans les contrôleurs v2 existants. Côté web : une méthode `downloadPdf` dans `StockV2Service` et un utilitaire `downloadBlob` partagé, réutilisé par les écrans.

## 3. Lots

### Lot A — Bons de gestion (priorité 1)

| Document | Endpoint | Contenu | Bouton |
|---|---|---|---|
| Bon de commande fournisseur | `GET /api/v2/stock/purchase-orders/{id}/pdf` | Fournisseur, agence de livraison, lignes (commandé, reçu, reliquat, prix convenu), total, statut | Réapprovisionnement → onglet Commandes (ligne et détail) |
| Bon de transfert | `GET /api/v2/warehouse-stocks/transfers/{id}/pdf` | Agences d'origine et de destination, lignes (expédié, reçu, écart), litige éventuel, cadres « Expédié par » et « Reçu par » | Transferts (ligne et détail) |
| Bon d'ajustement | `GET /api/v2/stock/adjustments/{id}/pdf` | Motif, lignes (quantité, coût FIFO, valeur), demandeur, approbateur et date d'approbation, origine (inventaire, transfert) | Ajustements (ligne et détail) |

### Lot B — Contrôle (priorité 1)

| Document | Endpoint | Contenu | Bouton |
|---|---|---|---|
| Feuille de comptage | `GET /api/v2/stock/counts/{id}/count-sheet.pdf` | Lignes triées par rayon, colonnes vides « 1er comptage » et « 2e comptage », sans quantité système | Inventaires, dès l'état `COUNTING` |
| Rapport d'inventaire | `GET /api/v2/stock/counts/{id}/pdf` | Périmètre, quantité système, comptages, écarts en quantité et en valeur, décision et motif par ligne, ajustement généré, signatures | Inventaires, à partir de `REVIEW` |
| Rapport de clôture | `GET /api/v2/stock/periods/{id}/report.pdf` | Liste de contrôle, valorisation figée par article (quantité, valeur FIFO), totaux, clôturé par / le, réouvertures éventuelles | Clôtures, période `CLOSED` |

### Lot C — Dépend des écrans manquants

- **Bon de préparation** (`GET …/{id}/picking-list.pdf`) : à faire avec l'étape de préparation (session des écrans manquants), pas avant.
- **Réception v2 avec écarts** (référence du bon de commande, BL, reçu, refusé) : enrichir ou remplacer `stock-reception-sheet` quand l'écran de réception v2 sera livré.
- Le bouton de l'ancien bon de commande calculé n'est pas rebranché : le bon de commande v2 le remplace.

### Lot D — Optionnel

PDF de l'état des positions et du journal, avec les filtres courants. L'export CSV existe déjà ; un export Excel serait probablement plus utile qu'un PDF. **À trancher.**

## 4. Tests

- Backend :
  - un test unitaire par document (rendu non vide, en-tête `%PDF`, référence présente dans le texte extrait) ;
  - absence de quantité système sur la feuille de comptage ;
  - absence de prix sur le bon de transfert ;
  - un test de sécurité par endpoint (403 sans la permission).
- Web : Vitest pour `downloadBlob` et pour l'appel de chaque bouton.
- Contrôles habituels : `ng build`, `lazy-loading`, `architecture`, `design-tokens`.

## 5. Documentation

- `stock_redesign.plan.md` : statut des PDF du §10 mis à jour.
- CHANGELOG.
- Guide utilisateur `stock_magasin.md`, section « Imprimer les documents », puis régénération de l'index RAG.
- `memory-bank/activeContext.md`.

## 6. Décisions demandées

1. **Où livrer.** Sur la PR 310, encore ouverte (même version Backend `2.20.0` et Frontend `3.8.0`), ou dans une PR séparée après sa fusion ?
2. **Périmètre.** Lots A et B maintenant, C avec les écrans manquants. Faut-il inclure le Lot D, et sous quelle forme (PDF ou Excel) ?
