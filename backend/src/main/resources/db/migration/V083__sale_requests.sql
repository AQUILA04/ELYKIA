-- Demandes de remise, d'annulation et retours client. La décision n'est jamais celle du demandeur.

CREATE TABLE sale_discount_request (
    id              BIGSERIAL PRIMARY KEY,
    agency_id       BIGINT,
    sale_id         BIGINT NOT NULL REFERENCES credit (id),
    amount          DOUBLE PRECISION NOT NULL,
    reason          VARCHAR(500) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    requested_by    VARCHAR(120) NOT NULL,
    requested_at    TIMESTAMP NOT NULL,
    decided_by      VARCHAR(120),
    decided_at      TIMESTAMP,
    decision_note   VARCHAR(500)
);
CREATE INDEX idx_sale_discount_request_status ON sale_discount_request (agency_id, status, id);
CREATE INDEX idx_sale_discount_request_sale ON sale_discount_request (sale_id);

CREATE TABLE sale_cancel_request (
    id              BIGSERIAL PRIMARY KEY,
    agency_id       BIGINT,
    sale_id         BIGINT NOT NULL REFERENCES credit (id),
    reason          VARCHAR(500) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    requested_by    VARCHAR(120) NOT NULL,
    requested_at    TIMESTAMP NOT NULL,
    decided_by      VARCHAR(120),
    decided_at      TIMESTAMP,
    decision_note   VARCHAR(500)
);
CREATE INDEX idx_sale_cancel_request_status ON sale_cancel_request (agency_id, status, id);
CREATE INDEX idx_sale_cancel_request_sale ON sale_cancel_request (sale_id);

CREATE TABLE sale_customer_return (
    id              BIGSERIAL PRIMARY KEY,
    agency_id       BIGINT,
    sale_id         BIGINT NOT NULL REFERENCES credit (id),
    reason          VARCHAR(500) NOT NULL,
    refund_mode     VARCHAR(20) NOT NULL,
    credit_note_amount DOUBLE PRECISION,
    status          VARCHAR(20) NOT NULL,
    requested_by    VARCHAR(120) NOT NULL,
    requested_at    TIMESTAMP NOT NULL,
    decided_by      VARCHAR(120),
    decided_at      TIMESTAMP,
    decision_note   VARCHAR(500)
);
CREATE INDEX idx_sale_customer_return_status ON sale_customer_return (agency_id, status, id);
CREATE INDEX idx_sale_customer_return_sale ON sale_customer_return (sale_id);

CREATE TABLE sale_customer_return_line (
    id              BIGSERIAL PRIMARY KEY,
    return_id       BIGINT NOT NULL REFERENCES sale_customer_return (id),
    article_id      BIGINT NOT NULL,
    quantity        INTEGER NOT NULL
);
CREATE INDEX idx_sale_customer_return_line_return ON sale_customer_return_line (return_id);
