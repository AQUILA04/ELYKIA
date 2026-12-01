-- Comptes et journal de trésorerie par agence.
-- Le solde d'un compte est la somme des entrées moins les sorties : il n'est pas stocké.
-- treasury_account_closure est posée pour la clôture du soir (lot 4).

CREATE TABLE treasury_account (
    id                  BIGSERIAL PRIMARY KEY,
    agency_id           BIGINT NOT NULL,
    kind                VARCHAR(20) NOT NULL,
    label               VARCHAR(120) NOT NULL,
    external_reference  VARCHAR(120),
    cash_limit          NUMERIC(19, 2),
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_treasury_account_kind CHECK (kind IN ('GUICHET', 'COFFRE', 'BANQUE', 'FLOOZ', 'MIXX_BY_YAS'))
);

CREATE UNIQUE INDEX uq_treasury_account_singleton
    ON treasury_account (agency_id, kind)
    WHERE kind <> 'BANQUE';

CREATE INDEX idx_treasury_account_agency
    ON treasury_account (agency_id, active);

CREATE TABLE treasury_movement (
    id               BIGSERIAL PRIMARY KEY,
    agency_id        BIGINT NOT NULL,
    business_date    DATE NOT NULL,
    from_account_id  BIGINT REFERENCES treasury_account (id),
    to_account_id    BIGINT REFERENCES treasury_account (id),
    amount           NUMERIC(19, 2) NOT NULL,
    nature           VARCHAR(40) NOT NULL,
    source_type      VARCHAR(64),
    source_id        VARCHAR(120),
    reference        VARCHAR(120),
    note             VARCHAR(500),
    recorded_by      VARCHAR(120),
    recorded_at      TIMESTAMP NOT NULL,
    CONSTRAINT ck_treasury_movement_amount CHECK (amount > 0),
    CONSTRAINT ck_treasury_movement_accounts CHECK (from_account_id IS NOT NULL OR to_account_id IS NOT NULL),
    CONSTRAINT ck_treasury_movement_distinct CHECK (from_account_id IS DISTINCT FROM to_account_id)
);

CREATE INDEX idx_treasury_movement_agency_day
    ON treasury_movement (agency_id, business_date);

CREATE UNIQUE INDEX uq_treasury_movement_source
    ON treasury_movement (source_type, source_id)
    WHERE source_type IS NOT NULL AND source_id IS NOT NULL;

CREATE TABLE cash_count (
    id                  BIGSERIAL PRIMARY KEY,
    agency_id           BIGINT NOT NULL,
    account_id          BIGINT NOT NULL REFERENCES treasury_account (id),
    business_date       DATE NOT NULL,
    calculated_amount   NUMERIC(19, 2) NOT NULL,
    counted_amount      NUMERIC(19, 2) NOT NULL,
    gap_amount          NUMERIC(19, 2) NOT NULL,
    note                VARCHAR(500),
    counted_by          VARCHAR(120) NOT NULL,
    counted_at          TIMESTAMP NOT NULL
);

CREATE INDEX idx_cash_count_account
    ON cash_count (account_id, business_date);

CREATE TABLE cash_count_line (
    id             BIGSERIAL PRIMARY KEY,
    cash_count_id  BIGINT NOT NULL REFERENCES cash_count (id),
    face_value     INTEGER NOT NULL,
    kind           VARCHAR(10) NOT NULL,
    quantity       INTEGER NOT NULL,
    amount         NUMERIC(19, 2) NOT NULL
);

CREATE TABLE treasury_account_closure (
    id              BIGSERIAL PRIMARY KEY,
    account_id      BIGINT NOT NULL REFERENCES treasury_account (id),
    business_date   DATE NOT NULL,
    calculated_amount NUMERIC(19, 2) NOT NULL,
    counted_amount  NUMERIC(19, 2) NOT NULL,
    gap_amount      NUMERIC(19, 2) NOT NULL,
    note            VARCHAR(500),
    closed_by       VARCHAR(120),
    closed_at       TIMESTAMP,
    CONSTRAINT uq_treasury_account_closure UNIQUE (account_id, business_date)
);

ALTER TABLE finance_deposit
    ADD CONSTRAINT fk_finance_deposit_movement
        FOREIGN KEY (treasury_movement_id) REFERENCES treasury_movement (id);
