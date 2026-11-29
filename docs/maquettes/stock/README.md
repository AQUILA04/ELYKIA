# Maquettes — refonte du stock magasin et des inventaires

Maquettes de la proposition [`.cursor/plans/stock_redesign.plan.md`](../../../.cursor/plans/stock_redesign.plan.md). **À valider avant toute implémentation.** Les chiffres sont fictifs.

## Ouvrir les maquettes

Ce sont des pages HTML autonomes (contrairement aux `.dc.html` de `navigation-modules/`, qui demandent l'éditeur de canevas). Ouvrir `index.html` dans un navigateur, ou servir le dossier :

```powershell
python -m http.server 8765 --directory docs/maquettes/stock
```

puis <http://localhost:8765/>. Les polices viennent de Google Fonts (connexion requise pour les icônes).

Le bandeau jaune « Maquette — simuler le profil » bascule entre Magasinier, Chef magasinier et Gestionnaire (ou `?profil=MAG|CM|GES` dans l'adresse) ; il n'existe pas en production, où le profil vient des permissions `ROLE_*`.

## Écrans

| Fichier | Écran | Composants `shared/ui` |
|---|---|---|
| `01-tableau-de-bord.html` | Vue d'ensemble du module, par profil | `ely-page-header`, `ely-segmented`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel` |
| `02-stock-magasin.html` | Stock magasin de l'agence | `ely-kpi-card`, `ely-segmented`, `ely-data-table`, `ely-panel`, `ely-pill` |
| `03-fiche-article.html` | Fiche stock d'un article (agences, lots, réservations, mouvements) | `ely-segmented` (onglets), `ely-data-table` |
| `04-reappro.html` | Réapprovisionnement : suggestions, bons de commande | `ely-data-table`, `ely-kpi-card` |
| `05-reception.html` | Réception fournisseur avec écarts | formulaire, `ely-data-table`, notes |
| `06-demandes.html` | Demandes de sortie (crédit et tontine) | `ely-segmented`, `ely-data-table` |
| `07-preparation.html` | Préparation et remise | `ely-data-table`, `ely-panel` |
| `08-retours.html` | Contrôle d'un retour commercial | `ely-data-table` |
| `09-transferts.html` | Transferts et réception avec écart | `ely-kpi-card`, `ely-data-table` |
| `10-inventaires.html` | Inventaires : campagnes, planification | `ely-kpi-card`, `ely-data-table` |
| `11-comptage.html` | Comptage à l'aveugle | `ely-data-table` |
| `12-ecarts.html` | Revue des écarts et approbation | `ely-kpi-card`, `ely-data-table` |
| `13-ajustements.html` | Ajustements motivés | `ely-data-table`, `ely-panel` |
| `14-journal.html` | Journal des mouvements | `ely-data-table` |
| `15-cloture.html` | Clôture mensuelle | liste de contrôle, `ely-panel` |
| `16-parametres.html` | Paramètres du stock | `ely-segmented` (onglets), formulaires |

## Charte

Mêmes valeurs que les maquettes `navigation-modules/` : marine `#0a2472` (skill `elykia-pdf-style`), langage « rapport v2 » (`frontend/src/app/shared/report-ui/styles/_report-v2.scss`) — Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle. Les variables de `assets/stock.css` portent les noms des tokens `--ely-*` du frontend. L'interface parle de **module** et de **fonctionnalités**.

`assets/shell.js` construit la colonne des modules, l'en-tête et le menu du module (colonne de droite), pour ne pas répéter ce code dans chaque page.

## Pagination

Toutes les listes qui grossissent sont paginées côté serveur (plan, §10.6). Dans les maquettes, un tableau porte `data-paged="<total>"` (et `data-size="50"` si la taille par défaut n'est pas 20) : `shell.js` ajoute en pied le composant `ely-paginator` prévu dans `shared/ui` (« 1–20 sur 348 », lignes par page 20 / 50 / 100, pages avec ellipse). Les listes bornées (indicateurs, points d'attention, lignes d'un document, motifs, liste de contrôle de clôture) n'en ont pas. Le contrat d'API de chaque écran est au §10.4 du plan.
