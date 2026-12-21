# Demande de sortie tontine : anti-doublon

## Contexte

Le 2026-12-20, COM011 a créé deux demandes manuelles identiques (`TRQ-2026-12-0000006B` et `TRQ-2026-12-0000006C`) à 32 secondes d'intervalle via `POST /api/v1/stock-tontine-request/create`.

## Correctif

1. Clé `clientRequestId` (`V062`, index unique partiel). Rejeu = même demande. Relecture après violation d'unicité dans une transaction neuve.
2. Garde métier 5 minutes, création manuelle seulement, verrou `pg_advisory_xact_lock` namespace `62062`. Annulée / Refusée ne bloquent pas. Demandes liées à des commandes exclues.
3. `SELECT … FOR UPDATE` ordonné sur `tontine_delivery` avant `existsActiveForDelivery`. Pas d'index unique sur `tontine_delivery_id`. Référence TRQ dérivée de l'id IDENTITY, sans `nextval` supplémentaire.
