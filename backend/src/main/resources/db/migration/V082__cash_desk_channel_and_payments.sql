-- Canal de vente, client comptoir, code de reçu et paiements multiples de la caisse.

ALTER TABLE credit ADD COLUMN IF NOT EXISTS sale_channel varchar(20);
ALTER TABLE credit ADD COLUMN IF NOT EXISTS counter_customer_name varchar(200);
ALTER TABLE credit ADD COLUMN IF NOT EXISTS counter_customer_phone varchar(40);
ALTER TABLE credit ADD COLUMN IF NOT EXISTS authenticity_code varchar(13);
ALTER TABLE credit ADD COLUMN IF NOT EXISTS discount_amount double precision;

UPDATE credit SET sale_channel = 'CASH_DESK' WHERE type = 'CASH' AND sale_channel IS NULL;
UPDATE credit SET sale_channel = 'TONTINE' WHERE type = 'TONTINE' AND sale_channel IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_credit_authenticity_code
    ON credit (authenticity_code)
    WHERE authenticity_code IS NOT NULL;

CREATE TABLE IF NOT EXISTS cash_register_payment (
    id bigserial PRIMARY KEY,
    agency_id bigint,
    session_id bigint NOT NULL,
    sale_id bigint NOT NULL,
    mode varchar(20) NOT NULL,
    amount double precision NOT NULL,
    external_reference varchar(80),
    created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_cash_register_payment_sale ON cash_register_payment (sale_id);
CREATE INDEX IF NOT EXISTS idx_cash_register_payment_session ON cash_register_payment (session_id);
