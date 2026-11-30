-- Clôture des ventes d'une agence pour une date. Une journée close refuse les nouvelles ventes de cette date.

CREATE TABLE sale_day_closure (
    id              BIGSERIAL PRIMARY KEY,
    agency_id       BIGINT NOT NULL,
    business_date   DATE NOT NULL,
    status          VARCHAR(20) NOT NULL,
    closed_by       VARCHAR(120),
    closed_at       TIMESTAMP,
    waiver_note     VARCHAR(500),
    reopened_by     VARCHAR(120),
    reopened_at     TIMESTAMP,
    reopen_reason   VARCHAR(500),
    CONSTRAINT uq_sale_day_closure UNIQUE (agency_id, business_date)
);

CREATE TABLE sale_day_regularization (
    id              BIGSERIAL PRIMARY KEY,
    agency_id       BIGINT NOT NULL,
    business_date   DATE NOT NULL,
    reason          VARCHAR(500) NOT NULL,
    recorded_by     VARCHAR(120) NOT NULL,
    recorded_at     TIMESTAMP NOT NULL
);
CREATE INDEX idx_sale_day_regularization_day ON sale_day_regularization (agency_id, business_date);
