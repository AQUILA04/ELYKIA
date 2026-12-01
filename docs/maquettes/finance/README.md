# Maquettes — refonte du module Finance & Caisse

Maquettes web de la proposition [`.cursor/plans/finance_redesign.plan.md`](../../../.cursor/plans/finance_redesign.plan.md). **À valider avant toute implémentation**, avec les questions métier du plan (§13). Les chiffres sont fictifs. Les écrans mobiles (journée du commercial, reçus, écarts) seront alignés dans une étape ultérieure (plan, §10 et lot 8).

## Ouvrir les maquettes

Pages HTML autonomes, comme `docs/maquettes/stock/` et `docs/maquettes/vente/`. Ouvrir `index.html` dans un navigateur, ou servir le dossier :

```powershell
python -m http.server 8767 --directory docs/maquettes/finance
```

puis <http://localhost:8767/>. Les polices et icônes viennent de Google Fonts (connexion requise).

Le bandeau jaune « Maquette — simuler le profil » bascule entre Gestionnaire, Secrétaire, Caissier et Administrateur (ou `?profil=GES|SEC|CAI|ADM` dans l'adresse) ; il n'existe pas en production, où l'affichage suit les permissions `ROLE_*`.

## Écrans

| Fichier | Écran | Composants `shared/ui` |
|---|---|---|
| `01-tableau-de-bord.html` | Vue d'ensemble du module, par profil | `ely-page-header`, `ely-segmented`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel` |
| `02-journees.html` | Journées des commerciaux | `ely-segmented`, `ely-kpi-card`, `ely-data-table`, `ely-paginator`, `ely-pill` |
| `03-fiche-journee.html` | Fiche d'une journée (registre, versements) | `ely-segmented` (onglets), `ely-data-table`, `ely-paginator`, `ely-panel` |
| `04-guichet.html` | Guichet : nouveau versement | formulaire, billetage avec images des billets et pièces (`assets/monnaie/`), `ely-data-table`, `ely-panel` |
| `05-versements.html` | Versements et annulations | `ely-segmented` (onglets), `ely-data-table`, `ely-paginator` |
| `06-tresorerie.html` | Caisse, coffre et banque | cartes de compte, `ely-data-table`, `ely-paginator`, `ely-panel` |
| `07-journal.html` | Journal de trésorerie | filtres, `ely-kpi-card`, `ely-data-table`, `ely-paginator` |
| `08-remises.html` | Remises (gestionnaire, sessions de caisse) | `ely-segmented` (onglets), billetage, `ely-data-table`, `ely-paginator` |
| `09-depenses.html` | Dépenses (enregistrées après paiement, déduites à la remise) | `ely-segmented`, `ely-data-table`, `ely-paginator`, `ely-panel` |
| `10-ecarts.html` | Écarts et dettes de caisse, avoirs | `ely-segmented` (onglets), `ely-data-table`, `ely-panel` |
| `11-arrete-jour.html` | Clôture d’agence et arrêtés de caisse | caisses de l’agence, liste de contrôle, `ely-panel`, `ely-data-table` |
| `12-cloture-mois.html` | Clôture du mois | liste de contrôle, `ely-data-table`, `ely-panel` |
| `13-parametres.html` | Paramètres Finance | `ely-segmented` (onglets), formulaires, `ely-data-table` |

## Charte

Mêmes valeurs que `docs/maquettes/stock/`, `vente/` et `navigation-modules/` : marine `#0a2472`, langage « rapport v2 » — Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle. Les variables de `assets/finance.css` portent les noms des tokens `--ely-*` du frontend. L'interface parle de **module** et de **fonctionnalités**.

`assets/shell.js` construit la colonne des modules, l'en-tête et le menu du module (colonne de droite) ; les tableaux `data-paged="<total>"` reçoivent le pied `ely-paginator` (pagination serveur). Un `data-pane` vide sur un tableau paginé place ce pied à l'intérieur d'un onglet sans masquer le tableau.

## Périmètre simulé

Gestionnaire et administrateur (profils **GLOBAL**) ont le sélecteur « Toutes les agences ». Secrétaire et caissier (profils **TERRAIN**) voient leur agence, imposée par le compte, sans sélecteur ; le caissier ne voit que ses propres sessions. Un écran hors du périmètre du profil affiche « Cet écran n'est pas dans votre périmètre » (plan, §6.1). Les images des billets et des pièces de `assets/monnaie/` sont des copies réduites de `frontend/src/assets/images/money/`.
