-- Lots 2 & 4 : Référentiel des motifs, ajustements motivés et enrichissement du grand livre unique

CREATE TABLE IF NOT EXISTS stock_reason_code (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    label VARCHAR(150) NOT NULL,
    direction VARCHAR(10) NOT NULL DEFAULT 'BOTH',
    imputable BOOLEAN NOT NULL DEFAULT FALSE,
    approval_threshold DOUBLE PRECISION,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    system_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO stock_reason_code (code, label, direction, imputable, active, system_default) VALUES
    ('BREAKAGE', 'Casse / Détérioration', 'OUT', FALSE, TRUE, TRUE),
    ('EXPIRY', 'Péremption', 'OUT', FALSE, TRUE, TRUE),
    ('THEFT', 'Vol / Disparition', 'OUT', TRUE, TRUE, TRUE),
    ('LOSS', 'Perte inexpliquée', 'OUT', TRUE, TRUE, TRUE),
    ('SAMPLE', 'Échantillon commercial', 'OUT', FALSE, TRUE, TRUE),
    ('DONATION', 'Don / Offre promotionnelle', 'OUT', FALSE, TRUE, TRUE),
    ('ENTRY_CORRECTION', 'Correction de saisie', 'BOTH', FALSE, TRUE, TRUE),
    ('INVENTORY_GAP', 'Écart d''inventaire', 'BOTH', TRUE, TRUE, TRUE),
    ('TRANSFER_GAP', 'Écart de transfert inter-agences', 'OUT', TRUE, TRUE, TRUE),
    ('RETURN_SCRAP', 'Mise au rebut sur retour commercial', 'OUT', TRUE, TRUE, TRUE)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS stock_adjustment (
    id BIGSERIAL PRIMARY KEY,
    reference VARCHAR(60) NOT NULL UNIQUE,
    agency_id BIGINT NOT NULL REFERENCES agency(id),
    reason_code VARCHAR(40) NOT NULL REFERENCES stock_reason_code(code),
    origin_type VARCHAR(30) NOT NULL DEFAULT 'MANUAL',
    origin_id BIGINT,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    total_value DOUBLE PRECISION NOT NULL DEFAULT 0,
    notes VARCHAR(1000),
    attachment_object_key VARCHAR(500),
    created_by VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_at TIMESTAMP,
    submitted_by VARCHAR(100),
    approved_at TIMESTAMP,
    approved_by VARCHAR(100),
    posted_at TIMESTAMP,
    posted_by VARCHAR(100),
    rejected_at TIMESTAMP,
    rejected_by VARCHAR(100),
    rejection_reason VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_stock_adj_agency_status ON stock_adjustment (agency_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS stock_adjustment_line (
    id BIGSERIAL PRIMARY KEY,
    adjustment_id BIGINT NOT NULL REFERENCES stock_adjustment(id) ON DELETE CASCADE,
    article_id BIGINT NOT NULL REFERENCES articles(id),
    quantity_delta INTEGER NOT NULL,
    unit_cost DOUBLE PRECISION NOT NULL DEFAULT 0,
    total_cost DOUBLE PRECISION NOT NULL DEFAULT 0,
    impute_username VARCHAR(100),
    notes VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_stock_adj_line_adj ON stock_adjustment_line (adjustment_id);

ALTER TABLE warehouse_stock_ledger_entry
    ADD COLUMN IF NOT EXISTS lot_id BIGINT,
    ADD COLUMN IF NOT EXISTS reason_code VARCHAR(40),
    ADD COLUMN IF NOT EXISTS document_type VARCHAR(50),
    ADD COLUMN IF NOT EXISTS document_id BIGINT,
    ADD COLUMN IF NOT EXISTS period_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_wsle_agency_occurred ON warehouse_stock_ledger_entry (agency_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_wsle_agency_article_occurred ON warehouse_stock_ledger_entry (agency_id, article_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_wsle_document ON warehouse_stock_ledger_entry (document_type, document_id);
