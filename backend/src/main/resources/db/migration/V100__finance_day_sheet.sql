-- Récapitulatif signé par le commercial en fin de journée. Le guichet le consulte.

CREATE TABLE finance_day_sheet (
    id                  BIGSERIAL PRIMARY KEY,
    agency_id           BIGINT NOT NULL,
    commercial_username VARCHAR(120) NOT NULL,
    business_date       DATE NOT NULL,
    credit_amount       NUMERIC(19, 2) NOT NULL,
    tontine_amount      NUMERIC(19, 2) NOT NULL,
    adhesion_amount     NUMERIC(19, 2) NOT NULL,
    field_control_amount NUMERIC(19, 2) NOT NULL,
    note                VARCHAR(500),
    signed_at           TIMESTAMP NOT NULL,
    CONSTRAINT uq_finance_day_sheet UNIQUE (agency_id, commercial_username, business_date)
);
