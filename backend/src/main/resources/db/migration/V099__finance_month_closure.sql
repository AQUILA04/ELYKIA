-- Clôture mensuelle d'une agence. Un mois clos refuse toute écriture de ce mois.

CREATE TABLE finance_month_closure (
    id                 BIGSERIAL PRIMARY KEY,
    agency_id          BIGINT NOT NULL,
    month_start        DATE NOT NULL,
    status             VARCHAR(20) NOT NULL,
    statement_balance  NUMERIC(19, 2),
    bank_balance       NUMERIC(19, 2),
    gap_amount         NUMERIC(19, 2),
    gap_note           VARCHAR(500),
    closed_by          VARCHAR(120),
    closed_at          TIMESTAMP,
    reopen_reason      VARCHAR(500),
    CONSTRAINT uq_finance_month_closure UNIQUE (agency_id, month_start)
);
