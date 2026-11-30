-- Commandes : état « Prête » (marchandise dans le stock du commercial) et réservation magasin d'une commande acceptée.
-- Plafond d'encours par commercial (aucune ligne = pas de plafond).

ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check
    CHECK (status IN ('PENDING', 'ACCEPTED', 'READY', 'DENIED', 'CANCEL', 'SOLD'));

ALTER TABLE order_status_history DROP CONSTRAINT IF EXISTS order_status_history_new_status_check;
ALTER TABLE order_status_history ADD CONSTRAINT order_status_history_new_status_check
    CHECK (new_status IN ('PENDING', 'ACCEPTED', 'READY', 'DENIED', 'CANCEL', 'SOLD'));
ALTER TABLE order_status_history DROP CONSTRAINT IF EXISTS order_status_history_old_status_check;
ALTER TABLE order_status_history ADD CONSTRAINT order_status_history_old_status_check
    CHECK (old_status IN ('PENDING', 'ACCEPTED', 'READY', 'DENIED', 'CANCEL', 'SOLD'));

ALTER TABLE warehouse_stock_reservation DROP CONSTRAINT IF EXISTS ck_wsr_type;
ALTER TABLE warehouse_stock_reservation ADD CONSTRAINT ck_wsr_type
    CHECK (reservation_type IN ('CASH_SALE', 'COMMERCIAL_STOCK_REQUEST', 'TRANSFER', 'CUSTOMER_ORDER'));

CREATE TABLE IF NOT EXISTS commercial_sale_limit (
    id                   BIGSERIAL PRIMARY KEY,
    commercial_username  VARCHAR(120) NOT NULL,
    max_outstanding      DOUBLE PRECISION NOT NULL,
    note                 VARCHAR(300),
    updated_by           VARCHAR(120),
    updated_at           TIMESTAMP,
    CONSTRAINT uq_commercial_sale_limit UNIQUE (commercial_username),
    CONSTRAINT ck_commercial_sale_limit_positive CHECK (max_outstanding > 0)
);
