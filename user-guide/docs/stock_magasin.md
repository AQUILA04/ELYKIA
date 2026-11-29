# Stock magasin multi-agences et inventaires

Le module **Stock & Logistique** repose sur une source de vérité unique par agence (`WarehouseStockPosition`), un moteur de mouvement unique et un grand livre immuable (`Journal des mouvements`).

## Fonctionnalités du module

- **Stock magasin (`/stock/magasin`)** : consultation paginée par agence des quantités en stock, réservées, disponibles, en transit et en quarantaine, avec filtrage par état (rupture, à commander, réservé, surstock, gelé), par rayon et export CSV.
- **Fiche stock article (`/stock/magasin/:articleId`)** : répartition par agence, lots FIFO ouverts avec contrôle de cohérence (`lots = en stock`), et historique des mouvements de l'article.
- **Journal des mouvements (`/stock/journal`)** : grand livre unique filtrable par date, référence ou motif, avec totaux d'entrées et de sorties et export CSV.
- **Réapprovisionnement (`/stock/reappro`)** : suggestions calculées sur les seuils par agence, le stock en transit et les reliquats commerciaux (avec alerte de surstock dans une autre agence), et gestion des bons de commande fournisseur (`Brouillon → Soumis → Approuvé → Envoyé → Reçu → Soldé`).
- **Campagnes d'inventaire (`/stock/inventaires`)** : inventaires complets, tournants ou ciblés par agence, comptage à l'aveugle (quantité système masquée pendant le comptage), gel ciblé des seuls articles comptés, second comptage automatique hors tolérance, décision motivée sur chaque écart, et génération automatique de l'ajustement à l'approbation.
- **Ajustements motivés (`/stock/ajustements`)** : saisie d'ajustements hors inventaire (casse, péremption, vol, perte, échantillon, don, correction) avec séparation stricte des rôles (l'auteur ne peut pas approuver).
- **Clôtures mensuelles (`/stock/clotures`)** : liste de contrôle mensuelle, instantané figé de la valorisation FIFO par agence et blocage automatique des mouvements sur une période clôturée (réouverture réservée à l'administrateur avec motif obligatoire).
- **Paramètres du stock (`/stock/parametres`)** : tolérances d'inventaire, plafonds d'approbation, référentiel des motifs d'ajustement et référentiel fournisseurs.

## Revue des écarts d'inventaire

Quand le comptage est terminé, la campagne passe en **revue**. Le tableau **Écarts à décider** liste les lignes dont l'écart dépasse la tolérance réglée dans les paramètres (en quantité, en pourcentage ou en valeur).

Pour chaque écart, saisissez un **motif** (obligatoire), puis choisissez :

- **Accepter** : l'écart sera passé en stock à l'approbation.
- **Recompter** : la ligne repasse en saisie ; un second comptage est attendu dans la colonne **2e comptage**.
- **Imputer** : l'écart est mis à la charge d'un magasinier, dont vous indiquez l'identifiant.

La campagne ne peut être ni soumise ni approuvée tant qu'une ligne reste à recompter ou qu'un écart hors tolérance n'a pas de décision.

Pendant le comptage, seuls les articles comptés sont gelés dans l'agence : leurs sorties sont bloquées, mais les réceptions fournisseur restent possibles.

## Écart à la réception d'un transfert

Si l'agence reçoit moins que ce qui a été expédié, la quantité manquante est mise **en litige** : elle reste réservée et un ajustement « Écart de transfert » est soumis à approbation. Approuvé, l'écart sort du stock ; refusé, la quantité redevient disponible.

## Imprimer et exporter les documents

Chaque document du stock se télécharge depuis son écran, au format PDF aux couleurs de l'entreprise. Les longues listes se téléchargent aussi au format Excel.

| Document | Où le trouver | Formats |
|---|---|---|
| Bon de commande fournisseur | Réapprovisionnement, onglet Commandes, bouton **PDF** | PDF |
| Bon de transfert | Transferts inter-agences, bouton **Bon PDF** | PDF |
| Bon d'ajustement | Ajustements, bouton **PDF** | PDF |
| Feuille de comptage | Inventaires, bouton **Feuille PDF** | PDF |
| Rapport d'inventaire | Inventaires, à partir de la revue des écarts | PDF, Excel |
| Rapport de clôture | Clôtures, période close | PDF, Excel |
| État du stock | Stock magasin, **Exporter Excel** (avec les filtres affichés) | Excel |
| Journal du stock | Journal, **Exporter Excel** (avec la recherche et la période affichées) | Excel |

À savoir :

- La **feuille de comptage** sert au comptage sur papier : elle liste les articles par rayon avec des cases vides pour le premier et le second comptage. Elle n'imprime jamais la quantité attendue.
- Le **bon de transfert** accompagne la marchandise : il ne montre aucun prix. Après la réception, il indique les quantités reçues et les écarts mis en litige.
- Le **rapport de clôture** reprend la valorisation figée à la clôture : il est identique à chaque téléchargement.
- Chaque document demande la même permission que l'écran qui le montre.

## Qui peut faire quoi

| Action | Permission |
|---|---|
| Créer et envoyer un bon de commande | Bons de commande fournisseur |
| Valider une réception saisie par un magasinier (jamais la sienne) | Validation des réceptions |
| Créer un ajustement motivé | Ajustements de stock |
| Approuver ou refuser un ajustement (jamais le sien) | Approbation des ajustements |
| Planifier, lancer ou annuler un inventaire | Planification des inventaires |
| Saisir les comptages | Comptage d'inventaire |
| Décider des écarts et approuver un inventaire | Approbation des inventaires |
| Clôturer une période | Clôture du stock |
| Rouvrir une période close | Réouverture du stock (administrateur) |
| Régler seuils, tolérances, motifs et fournisseurs | Paramètres du stock |

Les listes du module gardent leur page, leur taille et leurs filtres dans l'adresse : un rechargement ou un lien partagé rouvre la même vue.
