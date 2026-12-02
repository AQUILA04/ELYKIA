-- Registre « à verser » : une ligne par encaissement terrain, une synthèse par commercial et par jour.

CREATE TABLE commercial_cash_entry (
    id                    BIGSERIAL PRIMARY KEY,
    agency_id             BIGINT NOT NULL,
    commercial_username   VARCHAR(120) NOT NULL,
    business_date         DATE NOT NULL,
    category              VARCHAR(32) NOT NULL,
    amount                NUMERIC(19, 2) NOT NULL,
    source_type           VARCHAR(64) NOT NULL,
    source_id             VARCHAR(120) NOT NULL,
    idempotency_key       VARCHAR(160) NOT NULL,
    recorded_by           VARCHAR(120),
    created_at            TIMESTAMP NOT NULL,
    CONSTRAINT uq_commercial_cash_entry_key UNIQUE (idempotency_key)
);

CREATE INDEX idx_commercial_cash_entry_day
    ON commercial_cash_entry (commercial_username, business_date);
CREATE INDEX idx_commercial_cash_entry_agency_day
    ON commercial_cash_entry (agency_id, business_date);

CREATE TABLE commercial_cash_day (
    id                      BIGSERIAL PRIMARY KEY,
    agency_id               BIGINT NOT NULL,
    commercial_username     VARCHAR(120) NOT NULL,
    business_date           DATE NOT NULL,
    state                   VARCHAR(20) NOT NULL,
    amount_due              NUMERIC(19, 2) NOT NULL DEFAULT 0,
    amount_deposited        NUMERIC(19, 2) NOT NULL DEFAULT 0,
    gap_amount              NUMERIC(19, 2) NOT NULL DEFAULT 0,
    end_of_day_signature    TEXT,
    signed_at               TIMESTAMP,
    CONSTRAINT uq_commercial_cash_day UNIQUE (commercial_username, business_date)
);

CREATE INDEX idx_commercial_cash_day_agency
    ON commercial_cash_day (agency_id, business_date, state);
