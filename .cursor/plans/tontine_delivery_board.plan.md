# Board de pilotage des livraisons tontine (fin d'année)

Maquette validée : https://claude.ai/artifact/Uz9E43xd2VuormeLK1PmwJ (couleurs = palette `--navy #003366` des écrans tontine).

## Besoin (gestionnaire)

Suivre le déroulé des livraisons de fin d'année : combien de commandes en demande de sortie, valeur des marchandises sorties du magasin, montant livré sur le total de la session, part société acquise (membres livrés), qui est livré, qui reste. Filtre commercial toujours disponible, pas de liste complète chargée (pagination / défilement infini + recherche). Vue tableau de bord et vue Kanban au choix.

## Étapes d'un membre (une seule, la plus avancée)

| Étape | Règle |
|---|---|
| `NO_ORDER` | pas de `tontine_delivery` (le statut membre `PENDING` ne suffit pas après la clôture) |
| `ORDERED` | commande PENDING/VALIDATED sans lien actif vers une demande de sortie |
| `REQUESTED` | lien actif vers une demande `CREATED` ou `VALIDATED` |
| `WITH_COMMERCIAL` | lien actif vers une demande `DELIVERED`, commande pas remise |
| `DELIVERED` | statut membre `DELIVERED` ; **livraison directe** = aucun lien actif (stock pré-demandé du commercial) |

Lien actif = ligne `stock_tontine_request_delivery` non `DELETED` dont la demande n'est ni `CANCELLED` ni `REFUSED`. Plusieurs liens : l'état le plus avancé gagne.

## Décisions

- « Total de la session » = Σ `available_contribution` (solde après part société). Part société acquise = Σ `society_share` des membres livrés.
- Livraisons directes comptées à part (pas dans commandées / en demande).
- Marchandise sortie du magasin = Σ montant des commandes dont la demande est `DELIVERED`.
- Droit `ROLE_TONTINE_DELIVERY_BOARD` : `GESTIONNAIRE`, `ADMIN`, `SUPER_ADMIN` (V054 + `application.yml` + alignement au démarrage). Un commercial (PROMOTER) n'a pas le droit.
- Pas de DDL → `schema-catalog.json` inchangé.

## Backend

- `GET /api/v1/tontines/delivery-board/summary?year=&commercial=` : indicateurs, étapes, par commercial, demandes de sortie, articles, rythme.
- `GET /api/v1/tontines/delivery-board/members?stage=&commercial=&search=&page=&size=` : cartes paginées (`stage` = étape ou `REMAINING`).
- `TontineDeliveryBoardService` : une requête de projection des membres de la session + une requête des liens, étape calculée par `TontineDeliveryBoardStage.classify` (pur, testé).
- Tests : `TontineDeliveryBoardStageTest` (règles d'étape), `TontineDeliveryBoardServiceTest` (agrégats, filtres, pagination).

## Frontend

- Route lazy `/tontine/pilotage-livraisons` (module tontine déjà lazy), `AuthGuard` + `ROLE_TONTINE_DELIVERY_BOARD`, entrée de menu Tontines.
- Page `TontineDeliveryBoardComponent` (style ELYKIA : breadcrumb, header, KPI, toolbar) : bascule Tableau de bord / Kanban, filtre commercial (`app-commercial-selector`), recherche, liste « Qui reste » en défilement infini, 5 colonnes Kanban chargées par page de 20.

## Hors périmètre (à valider)

Comparaison stock tontine disponible vs reste à sortir ; demandes « stock pré-demandé » dans le panneau des demandes ; vue mobile.

## Livraison

Backend 1.70.0, Frontend 2.72.0, changelog, guide gestionnaire + index RAG, memory-bank.
