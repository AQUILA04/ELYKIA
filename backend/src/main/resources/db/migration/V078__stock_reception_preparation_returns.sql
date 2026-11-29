-- Refonte du stock v2 : achèvement des écrans (plan stock_completion_lots_3_5.plan.md).

-- Lot R : réception fournisseur v2 (les colonnes de quantité et de références existent depuis V072).
ALTER TABLE stock_reception_item
    ADD COLUMN IF NOT EXISTS purchase_order_line_id BIGINT REFERENCES purchase_order_line(id),
    ADD COLUMN IF NOT EXISTS price_comment VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_sri_po_line ON stock_reception_item (purchase_order_line_id);
CREATE INDEX IF NOT EXISTS idx_stock_reception_po ON stock_reception (purchase_order_id);
CREATE INDEX IF NOT EXISTS idx_stock_reception_status ON stock_reception (status);

ALTER TABLE stock_settings
    ADD COLUMN IF NOT EXISTS price_tolerance_percent DOUBLE PRECISION NOT NULL DEFAULT 20;

-- Lot P : préparation et remise des demandes de sortie (statut PREPARED).
ALTER TABLE commercial_stock_request
    ADD COLUMN IF NOT EXISTS prepared_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS prepared_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS handed_over_to VARCHAR(150),
    ADD COLUMN IF NOT EXISTS handed_over_at TIMESTAMP;

ALTER TABLE commercial_stock_request_item
    ADD COLUMN IF NOT EXISTS quantity_prepared INTEGER,
    ADD COLUMN IF NOT EXISTS preparation_note VARCHAR(500),
    ADD COLUMN IF NOT EXISTS gap_decision VARCHAR(30);

CREATE INDEX IF NOT EXISTS idx_csr_status_agency ON commercial_stock_request (status, agency_id);

-- Le statut PREPARED doit être admis par la contrainte posée en V070.
ALTER TABLE commercial_stock_request DROP CONSTRAINT IF EXISTS ck_csr_status;
ALTER TABLE commercial_stock_request
    ADD CONSTRAINT ck_csr_status CHECK (status IN ('CREATED', 'VALIDATED', 'PREPARED', 'DELIVERED', 'CANCELLED', 'REFUSED'));

-- Lot Q : retours contrôlés (statut INSPECTED, ventilation bon / abîmé / périmé / manquant).
ALTER TABLE commercial_stock_return DROP CONSTRAINT IF EXISTS ck_csret_status;
ALTER TABLE commercial_stock_return
    ADD CONSTRAINT ck_csret_status CHECK (status IN ('CREATED', 'INSPECTED', 'VALIDATED', 'RECEIVED', 'CANCELLED', 'REFUSED'));

ALTER TABLE commercial_stock_return
    ADD COLUMN IF NOT EXISTS inspected_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS inspected_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS refusal_reason VARCHAR(500),
    ADD COLUMN IF NOT EXISTS scrap_adjustment_id BIGINT REFERENCES stock_adjustment(id),
    ADD COLUMN IF NOT EXISTS missing_adjustment_id BIGINT REFERENCES stock_adjustment(id);

ALTER TABLE commercial_stock_return_item
    ADD COLUMN IF NOT EXISTS quantity_good INTEGER,
    ADD COLUMN IF NOT EXISTS quantity_damaged INTEGER,
    ADD COLUMN IF NOT EXISTS quantity_expired INTEGER,
    ADD COLUMN IF NOT EXISTS quantity_missing INTEGER,
    ADD COLUMN IF NOT EXISTS inspection_note VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_csret_commercial_received ON commercial_stock_return (commercial_username, received_date);
