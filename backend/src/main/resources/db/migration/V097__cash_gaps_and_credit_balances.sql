-- Écarts de caisse à décider et avoir unique du commercial.

CREATE TABLE commercial_credit_balance (
    id                   BIGSERIAL PRIMARY KEY,
    agency_id            BIGINT NOT NULL,
    commercial_username  VARCHAR(120) NOT NULL,
    balance              NUMERIC(19, 2) NOT NULL DEFAULT 0,
    CONSTRAINT uq_commercial_credit_balance UNIQUE (agency_id, commercial_username)
);

CREATE TABLE credit_balance_movement (
    id                   BIGSERIAL PRIMARY KEY,
    balance_id           BIGINT NOT NULL REFERENCES commercial_credit_balance (id),
    agency_id            BIGINT NOT NULL,
    commercial_username  VARCHAR(120) NOT NULL,
    business_date        DATE NOT NULL,
    amount               NUMERIC(19, 2) NOT NULL,
    nature               VARCHAR(40) NOT NULL,
    source_type          VARCHAR(40),
    source_id            VARCHAR(80),
    note                 VARCHAR(500),
    created_by           VARCHAR(120),
    created_at           TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX uq_credit_balance_movement_source
    ON credit_balance_movement (source_type, source_id)
    WHERE source_type IS NOT NULL AND source_id IS NOT NULL;

CREATE TABLE cash_gap (
    id                   BIGSERIAL PRIMARY KEY,
    agency_id            BIGINT NOT NULL,
    commercial_username  VARCHAR(120) NOT NULL,
    business_date        DATE NOT NULL,
    amount               NUMERIC(19, 2) NOT NULL,
    covered_amount       NUMERIC(19, 2) NOT NULL DEFAULT 0,
    status               VARCHAR(20) NOT NULL,
    decision             VARCHAR(20),
    defer_until          DATE,
    debt_reference       VARCHAR(40),
    note                 VARCHAR(500),
    decided_by           VARCHAR(120),
    decided_at           TIMESTAMP,
    CONSTRAINT uq_cash_gap UNIQUE (agency_id, commercial_username, business_date)
);

CREATE INDEX idx_cash_gap_agency_status
    ON cash_gap (agency_id, status, business_date);
