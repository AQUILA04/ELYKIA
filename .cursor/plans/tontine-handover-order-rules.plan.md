# Commande tontine : remise, date, annulation

## Décisions

- Complément de solde accepté seulement s'il existe une commande non remise du membre, le jour de `planned_delivery_date` (fuseau `Africa/Lome`). La collecte porte `tontine_delivery_id`. Les collectes anciennes restent sans lien.
- Le reste (`remaining_balance`) d'une commande ouverte est recalculé à chaque collecte enregistrée ou annulée.
- Date de livraison obligatoire à la création, pas dans le passé. Remise et livraison directe seulement ce jour-là.
- Annulation douce (`order_status = CANCELLED`) : une seule commande OPEN par membre (index partiel). Demande de stock non livrée : réutilise `TontineOrderStockRequestSync` (annule si seule, retire la commande si groupée). Demande déjà livrée : refus, pas de restock automatique.
- Droit `ROLE_CANCEL_TONTINE_ORDER` : SUPER_ADMIN, ADMIN, GESTIONNAIRE, SECRETARY, PROMOTER.
