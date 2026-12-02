-- Dépense payée : compte, reçu, lien vers la remise, charges de l'agence.

ALTER TABLE expense
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PAID',
    ADD COLUMN beneficiary VARCHAR(160),
    ADD COLUMN paid_by VARCHAR(120),
    ADD COLUMN paid_from_account_id BIGINT,
    ADD COLUMN paid_from_kind VARCHAR(20),
    ADD COLUMN receipt_reference VARCHAR(160),
    ADD COLUMN receipt_file_name VARCHAR(255),
    ADD COLUMN receipt_content_type VARCHAR(80),
    ADD COLUMN receipt_object_key VARCHAR(255),
    ADD COLUMN remittance_id BIGINT,
    ADD COLUMN cancel_reason VARCHAR(500),
    ADD COLUMN movement_id BIGINT;

ALTER TABLE expense_type
    ADD COLUMN category VARCHAR(40) NOT NULL DEFAULT 'FONCTIONNEMENT',
    ADD COLUMN monthly_budget NUMERIC(19, 2),
    ADD COLUMN attachment_required_above NUMERIC(19, 2),
    ADD COLUMN counts_as_agency_charge BOOLEAN NOT NULL DEFAULT TRUE;

UPDATE expense_type
SET counts_as_agency_charge = FALSE
WHERE LOWER(name) LIKE '%approvisionnement%'
   OR LOWER(name) LIKE '%marchandise%'
   OR UPPER(code) LIKE '%ACHAT%';

ALTER TABLE treasury_movement
    ADD COLUMN slip_file_name VARCHAR(255),
    ADD COLUMN slip_content_type VARCHAR(80),
    ADD COLUMN slip_object_key VARCHAR(255);

CREATE TABLE finance_document_outbox (
    id BIGSERIAL PRIMARY KEY,
    object_key VARCHAR(255) NOT NULL,
    content_type VARCHAR(80) NOT NULL,
    local_file_path VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL,
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_attempt_at TIMESTAMP,
    error_message VARCHAR(500),
    CONSTRAINT uq_finance_document_outbox_key UNIQUE (object_key)
);
