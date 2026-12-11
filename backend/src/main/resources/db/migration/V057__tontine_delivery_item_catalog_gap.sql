ALTER TABLE tontine_delivery_item
    ADD COLUMN IF NOT EXISTS catalog_price double precision;

ALTER TABLE tontine_delivery_item
    ADD COLUMN IF NOT EXISTS catalog_price_gap double precision;

COMMENT ON COLUMN tontine_delivery_item.catalog_price IS
    'Prix catalogue du conditionnement au moment de la synchro. Le montant de la ligne reste le prix du téléphone.';

COMMENT ON COLUMN tontine_delivery_item.catalog_price_gap IS
    'Prix catalogue moins le prix du téléphone. Nul ou zéro quand les deux sont identiques.';
