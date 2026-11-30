# Maquettes — refonte du module Ventes & Recouvrement

Maquettes web de la proposition [`.cursor/plans/sale_redesign.plan.md`](../../../.cursor/plans/sale_redesign.plan.md). **À valider avant toute implémentation.** Les chiffres sont fictifs. Les écrans mobiles (distribution, fin de journée) seront alignés dans une étape ultérieure (plan, §10 et lot 8).

## Ouvrir les maquettes

Pages HTML autonomes, comme `docs/maquettes/stock/`. Ouvrir `index.html` dans un navigateur, ou servir le dossier :

```powershell
python -m http.server 8766 --directory docs/maquettes/vente
```

puis <http://localhost:8766/>. Les polices et icônes viennent de Google Fonts (connexion requise).

Le bandeau jaune « Maquette — simuler le profil » bascule entre Gestionnaire, Chef de recouvrement, Caissier et Secrétaire (ou `?profil=GES|CR|CAI|SEC` dans l'adresse) ; il n'existe pas en production, où le profil vient des permissions `ROLE_*`.

## Écrans

| Fichier | Écran | Composants `shared/ui` |
|---|---|---|
| `01-tableau-de-bord.html` | Vue d'ensemble du module, par profil | `ely-page-header`, `ely-segmented`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel` |
| `02-ventes.html` | Liste des ventes (tous canaux) | `ely-segmented`, `ely-kpi-card`, `ely-data-table`, `ely-paginator`, `ely-panel`, `ely-pill` |
| `03-fiche-vente.html` | Fiche d'une vente | `ely-segmented` (onglets), `ely-data-table`, `ely-panel` |
| `04-nouvelle-vente.html` | Nouvelle vente à crédit (magasin) | formulaire, `ely-data-table`, notes de contrôle |
| `05-caisse.html` | Point de vente | tuiles articles, panier, modes de paiement |
| `06-sessions-caisse.html` | Sessions et Z de caisse | `ely-data-table`, `ely-paginator`, `ely-panel` |
| `07-commandes.html` | Commandes clients (pipeline) | `ely-kpi-card`, colonnes par étape |
| `08-a-traiter.html` | Remises, annulations, retours, litiges | `ely-segmented` (onglets), `ely-data-table`, `ely-panel` |
| `09-portefeuille.html` | Portefeuille et balance âgée | `ely-data-table`, `ely-paginator` |
| `10-retards.html` | Retards et relances | `ely-segmented`, `ely-data-table`, formulaire de relance |
| `11-cloture.html` | Clôture du jour | liste de contrôle, `ely-panel`, `ely-data-table` |
| `12-parametres.html` | Paramètres des ventes | `ely-segmented` (onglets), formulaires |
| `13-distribution.html` | Suivi de la distribution | `ely-kpi-card`, `ely-data-table`, `ely-panel` |

## Charte

Mêmes valeurs que `docs/maquettes/stock/` et `navigation-modules/` : marine `#0a2472` (skill `elykia-pdf-style`), langage « rapport v2 » — Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle. Les variables de `assets/vente.css` portent les noms des tokens `--ely-*` du frontend. L'interface parle de **module** et de **fonctionnalités**.

`assets/shell.js` construit la colonne des modules, l'en-tête et le menu du module (colonne de droite) ; les tableaux `data-paged="<total>"` reçoivent le pied `ely-paginator` (pagination serveur).
