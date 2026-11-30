-- Promesses de paiement et index de lecture de la balance âgée.

CREATE TABLE recovery_promise (
    id              BIGSERIAL PRIMARY KEY,
    agency_id       BIGINT,
    sale_id         BIGINT NOT NULL REFERENCES credit (id),
    amount          DOUBLE PRECISION NOT NULL,
    promised_on     DATE NOT NULL,
    channel         VARCHAR(20) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    note            VARCHAR(500),
    created_by      VARCHAR(120) NOT NULL,
    created_at      TIMESTAMP NOT NULL
);
CREATE INDEX idx_recovery_promise_sale ON recovery_promise (sale_id, id);
CREATE INDEX idx_recovery_promise_status ON recovery_promise (agency_id, status, promised_on);

CREATE INDEX IF NOT EXISTS idx_credit_aging
    ON credit (agency_id, status, expected_end_date);
