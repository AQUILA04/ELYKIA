# Stock magasin multi-agences et inventaires

Le module **Stock & Logistique** repose sur une source de vérité unique par agence (`WarehouseStockPosition`), un moteur de mouvement unique et un grand livre immuable (`Journal des mouvements`).

## Fonctionnalités du module

- **Stock magasin (`/stock/magasin`)** : consultation paginée par agence des quantités en stock, réservées, disponibles, en transit et en quarantaine, avec filtrage par état (rupture, à commander, réservé, surstock, gelé), par rayon et export CSV.
- **Fiche stock article (`/stock/magasin/:articleId`)** : répartition par agence, lots FIFO ouverts avec contrôle de cohérence (`lots = en stock`), et historique des mouvements de l'article.
- **Journal des mouvements (`/stock/journal`)** : grand livre unique filtrable par date, référence ou motif, avec totaux d'entrées et de sorties et export CSV.
- **Réapprovisionnement (`/stock/reappro`)** : suggestions calculées sur les seuils par agence, le stock en transit et les reliquats commerciaux (avec alerte de surstock dans une autre agence), et gestion des bons de commande fournisseur (`Brouillon → Soumis → Approuvé → Envoyé → Reçu → Soldé`).
- **Campagnes d'inventaire (`/stock/inventaires`)** : inventaires complets, tournants ou ciblés par agence, comptage à l'aveugle (quantité système masquée pendant le comptage), gel ciblé des seuls articles comptés, second comptage automatique hors tolérance, et génération automatique de l'ajustement à l'approbation.
- **Ajustements motivés (`/stock/ajustements`)** : saisie d'ajustements hors inventaire (casse, péremption, vol, perte, échantillon, don, correction) avec séparation stricte des rôles (l'auteur ne peut pas approuver).
- **Clôtures mensuelles (`/stock/clotures`)** : liste de contrôle mensuelle, instantané figé de la valorisation FIFO par agence et blocage automatique des mouvements sur une période clôturée (réouverture réservée à l'administrateur avec motif obligatoire).
- **Paramètres du stock (`/stock/parametres`)** : tolérances d'inventaire, plafonds d'approbation, référentiel des motifs d'ajustement et référentiel fournisseurs.
