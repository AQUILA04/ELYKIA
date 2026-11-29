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
