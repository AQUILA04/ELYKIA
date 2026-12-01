-- Versements du guichet. Le billetage est porté par le versement.
-- cash_count et treasury_movement (lot 3) restent des liens vides, sans clé étrangère.

CREATE TABLE finance_deposit (
    id                    BIGSERIAL PRIMARY KEY,
    agency_id             BIGINT NOT NULL,
    commercial_username   VARCHAR(120) NOT NULL,
    receipt_number        VARCHAR(32),
    authenticity_code     VARCHAR(16),
    amount                NUMERIC(19, 2) NOT NULL,
    surplus_amount        NUMERIC(19, 2) NOT NULL DEFAULT 0,
    status                VARCHAR(20) NOT NULL,
    received_by           VARCHAR(120),
    business_date         DATE NOT NULL,
    received_at           TIMESTAMP NOT NULL,
    idempotency_key       VARCHAR(160) NOT NULL,
    treasury_movement_id  BIGINT,
    cash_count_id         BIGINT,
    CONSTRAINT uq_finance_deposit_key UNIQUE (idempotency_key),
    CONSTRAINT uq_finance_deposit_receipt UNIQUE (receipt_number),
    CONSTRAINT uq_finance_deposit_authenticity UNIQUE (authenticity_code)
);

CREATE INDEX idx_finance_deposit_agency_day
    ON finance_deposit (agency_id, business_date, status);
CREATE INDEX idx_finance_deposit_commercial
    ON finance_deposit (commercial_username, business_date);

CREATE TABLE finance_deposit_payment (
    id           BIGSERIAL PRIMARY KEY,
    deposit_id   BIGINT NOT NULL REFERENCES finance_deposit (id),
    mode         VARCHAR(20) NOT NULL,
    amount       NUMERIC(19, 2) NOT NULL,
    reference    VARCHAR(120)
);

CREATE TABLE finance_deposit_bill (
    id            BIGSERIAL PRIMARY KEY,
    deposit_id    BIGINT NOT NULL REFERENCES finance_deposit (id),
    face_value    INTEGER NOT NULL,
    kind          VARCHAR(10) NOT NULL,
    quantity      INTEGER NOT NULL,
    amount        NUMERIC(19, 2) NOT NULL
);

CREATE TABLE finance_deposit_allocation (
    id                   BIGSERIAL PRIMARY KEY,
    deposit_id           BIGINT NOT NULL REFERENCES finance_deposit (id),
    commercial_username  VARCHAR(120) NOT NULL,
    business_date        DATE NOT NULL,
    category             VARCHAR(32) NOT NULL,
    amount               NUMERIC(19, 2) NOT NULL
);

CREATE INDEX idx_finance_deposit_allocation_day
    ON finance_deposit_allocation (commercial_username, business_date);

CREATE TABLE finance_deposit_cancellation (
    id             BIGSERIAL PRIMARY KEY,
    deposit_id     BIGINT NOT NULL UNIQUE REFERENCES finance_deposit (id),
    reason         VARCHAR(500) NOT NULL,
    cancelled_by   VARCHAR(120) NOT NULL,
    cancelled_at   TIMESTAMP NOT NULL,
    window_days    INTEGER
);
