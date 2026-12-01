-- Remise d'une session de caisse vers le guichet, puis remise du guichet vers le coffre.
-- Les anciennes tables de remise de période ne sont pas reprises.

CREATE TABLE finance_session_remittance (
    id                 BIGSERIAL PRIMARY KEY,
    agency_id          BIGINT NOT NULL,
    session_id         BIGINT NOT NULL,
    cashier_username   VARCHAR(120) NOT NULL,
    business_date      DATE NOT NULL,
    expected_cash      NUMERIC(19, 2) NOT NULL,
    expected_flooz     NUMERIC(19, 2) NOT NULL,
    expected_mixx      NUMERIC(19, 2) NOT NULL,
    recounted_cash     NUMERIC(19, 2),
    recounted_flooz    NUMERIC(19, 2),
    recounted_mixx     NUMERIC(19, 2),
    gap_amount         NUMERIC(19, 2),
    gap_note           VARCHAR(500),
    status             VARCHAR(20) NOT NULL,
    received_by        VARCHAR(120),
    received_at        TIMESTAMP,
    CONSTRAINT uq_finance_session_remittance UNIQUE (session_id),
    CONSTRAINT ck_finance_session_remittance_status CHECK (status IN ('PENDING', 'RECEIVED'))
);

CREATE INDEX idx_finance_session_remittance_agency
    ON finance_session_remittance (agency_id, status, business_date);

CREATE TABLE finance_manager_remittance (
    id                    BIGSERIAL PRIMARY KEY,
    agency_id             BIGINT NOT NULL,
    period_start          DATE NOT NULL,
    period_end            DATE NOT NULL,
    calculated_amount     NUMERIC(19, 2) NOT NULL,
    counted_amount        NUMERIC(19, 2) NOT NULL,
    recounted_amount      NUMERIC(19, 2),
    gap_note              VARCHAR(500),
    status                VARCHAR(20) NOT NULL,
    declared_by_manager   BOOLEAN NOT NULL DEFAULT FALSE,
    submitted_by          VARCHAR(120) NOT NULL,
    received_by           VARCHAR(120),
    movement_id           BIGINT REFERENCES treasury_movement (id),
    submitted_at          TIMESTAMP NOT NULL,
    received_at           TIMESTAMP,
    CONSTRAINT ck_finance_manager_remittance_period CHECK (period_end >= period_start),
    CONSTRAINT ck_finance_manager_remittance_status CHECK (status IN ('PENDING', 'RECEIVED'))
);

CREATE INDEX idx_finance_manager_remittance_agency
    ON finance_manager_remittance (agency_id, status, period_start, period_end);
