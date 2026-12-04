# Maquettes — refonte du module Tontine

Maquettes web de la proposition [`.cursor/plans/tontine_redesign.plan.md`](../../../.cursor/plans/tontine_redesign.plan.md). **À valider avant toute implémentation**, avec les questions métier restantes du plan (§13). Les chiffres sont fictifs. Les écrans mobiles (collecte, adhésion, demande d'annulation, remise, rejets de synchronisation) sont **reportés** après validation des écrans web.

## Décisions du propriétaire reprises ici (2026-12-04)

- Le reliquat d'une remise (et le solde d'un membre soldé sans livraison) est **ajouté au compte du client**.
- La part société suit **une seule règle, V3**.
- La clôture de la collecte est **automatique**, à la date de fin de la session ; l'écran de clôture prépare, en lecture seule.
- L'annulation d'une collecte est **demandée par le commercial** et **décidée par l'administrateur seul** ; gestionnaire, chef de recouvrement et secrétaire voient la demande ; permise après versement au guichet.
- Une **session annuelle par agence** et par année.
- **Pas de litiges de synchronisation** : les rejets 400 / 500 sont seulement journalisés (historique), le commercial corrige et renvoie.

## Ouvrir les maquettes

Pages HTML autonomes, comme `docs/maquettes/stock/`, `vente/` et `finance/`. Ouvrir `index.html` dans un navigateur, ou servir le dossier :

```powershell
python -m http.server 8768 --directory docs/maquettes/tontine
```

puis <http://localhost:8768/>. Les polices et icônes viennent de Google Fonts (connexion requise).

Le bandeau jaune « Maquette — simuler le profil » bascule entre Gestionnaire, Chef de recouvrement, Secrétaire, Magasinier et Administrateur (ou `?profil=GES|CR|SEC|MAG|ADM` dans l'adresse) ; il n'existe pas en production, où l'affichage suit les permissions `ROLE_*`.

## Écrans

| Fichier | Écran | Composants `shared/ui` |
|---|---|---|
| `01-tableau-de-bord.html` | Vue d'ensemble, par profil | `ely-page-header`, `ely-kpi-card`, `ely-attention-list`, `ely-data-table`, `ely-panel` |
| `02-sessions.html` | Sessions annuelles (par agence) et extraordinaires | `ely-segmented`, `ely-kpi-card`, `ely-data-table`, `ely-paginator` |
| `03-membres.html` | Membres | `ely-data-table`, `ely-paginator`, `ely-kpi-card` |
| `04-fiche-membre.html` | Fiche membre | `ely-segmented` (onglets), `ely-data-table`, `ely-paginator` |
| `05-adhesion.html` | Nouvelle adhésion | formulaire, contrôles en direct |
| `06-collectes.html` | Collectes, demandes d'annulation | `ely-data-table`, `ely-paginator`, `ely-panel` |
| `07-saisie-collecte.html` | Saisir une collecte | formulaire, effet sur le solde et le « à verser » |
| `08-carnets.html` | Contrôle de carnet | `ely-data-table`, `ely-kpi-card` |
| `09-part-societe.html` | Part société (V3) | `ely-data-table`, `ely-paginator` |
| `10-commandes.html` | Commandes (pipeline) | pipeline, `ely-data-table`, `ely-paginator` |
| `11-remises.html` | Remises, reliquat, solde sans livraison | `ely-segmented`, `ely-data-table`, `ely-paginator` |
| `12-stock-tontine.html` | Stock tontine du commercial | `ely-segmented`, `ely-data-table` |
| `13-a-traiter.html` | Demandes d'annulation, réajustements, rejets de synchronisation | `ely-segmented`, `ely-data-table`, `ely-paginator` |
| `14-cloture-session.html` | Clôture automatique, préparation, prolongation | liste de vérification, `ely-data-table` |
| `15-parametres.html` | Paramètres de la tontine | formulaires |
| `16-outils.html` | Outils d'administration | `ely-panel`, `ely-data-table`, `ely-paginator` |

## Charte

Mêmes valeurs que `docs/maquettes/stock/`, `vente/` et `finance/` : marine `#0a2472`, langage « rapport v2 ». Les variables de `assets/tontine.css` portent les noms des tokens `--ely-*` du frontend. `assets/shell.js` construit la colonne des modules, l'en-tête et le menu du module ; les tableaux `data-paged="<total>"` reçoivent le pied `ely-paginator` (pagination serveur).
