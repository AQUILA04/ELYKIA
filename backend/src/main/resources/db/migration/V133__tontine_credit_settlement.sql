-- Lot 4 : Imputation prioritaire du crédit échu à la livraison tontine
CREATE TABLE IF NOT EXISTS tontine_credit_settlement (
    id BIGSERIAL PRIMARY KEY,
    tontine_member_id BIGINT NOT NULL REFERENCES tontine_member(id),
    credit_id BIGINT NOT NULL,
    tontine_delivery_id BIGINT,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    recovery_timeline_id BIGINT,
    settled_at TIMESTAMP NOT NULL,
    settled_by VARCHAR(120),
    reversed BOOLEAN NOT NULL DEFAULT FALSE,
    reversed_at TIMESTAMP,
    reversed_by VARCHAR(120),
    idempotency_key VARCHAR(160) UNIQUE
);

CREATE INDEX IF NOT EXISTS idx_tontine_credit_settlement_member
    ON tontine_credit_settlement (tontine_member_id, reversed);

CREATE INDEX IF NOT EXISTS idx_tontine_credit_settlement_delivery
    ON tontine_credit_settlement (tontine_delivery_id, reversed);
