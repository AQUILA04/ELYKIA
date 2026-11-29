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
