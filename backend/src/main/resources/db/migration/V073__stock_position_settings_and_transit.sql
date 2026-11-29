-- Lots 2, 3, 5 : Positions enrichies (transit, quarantaine, gel ciblé, seuils, état calculé),
-- paramètres stock, écarts de transfert et priorité de réservation

ALTER TABLE warehouse_stock_position
    ADD COLUMN IF NOT EXISTS in_transit_quantity INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS quarantine_quantity INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS frozen_by_count_id BIGINT,
    ADD COLUMN IF NOT EXISTS min_quantity INTEGER,
    ADD COLUMN IF NOT EXISTS max_quantity INTEGER,
    ADD COLUMN IF NOT EXISTS safety_stock INTEGER,
    ADD COLUMN IF NOT EXISTS lead_time_days INTEGER,
    ADD COLUMN IF NOT EXISTS bin_location VARCHAR(64),
    ADD COLUMN IF NOT EXISTS abc_class VARCHAR(1),
    ADD COLUMN IF NOT EXISTS avg_daily_out_30d DOUBLE PRECISION NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_out_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS coverage_days INTEGER,
    ADD COLUMN IF NOT EXISTS stock_state VARCHAR(30) NOT NULL DEFAULT 'NORMAL';

CREATE INDEX IF NOT EXISTS idx_wsp_agency_state ON warehouse_stock_position (agency_id, stock_state);
CREATE INDEX IF NOT EXISTS idx_wsp_agency_bin ON warehouse_stock_position (agency_id, bin_location);

ALTER TABLE warehouse_stock_transfer_item
    ADD COLUMN IF NOT EXISTS quantity_received INTEGER,
    ADD COLUMN IF NOT EXISTS discrepancy_quantity INTEGER DEFAULT 0,
    ADD COLUMN IF NOT EXISTS discrepancy_reason VARCHAR(500);

ALTER TABLE warehouse_stock_reservation
    ADD COLUMN IF NOT EXISTS priority_rank INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS priority_reason VARCHAR(500);

CREATE TABLE IF NOT EXISTS stock_settings (
    id BIGSERIAL PRIMARY KEY,
    agency_id BIGINT UNIQUE REFERENCES agency(id),
    blind_count_default BOOLEAN NOT NULL DEFAULT TRUE,
    second_count_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    freeze_on_count_default BOOLEAN NOT NULL DEFAULT TRUE,
    tolerance_qty INTEGER NOT NULL DEFAULT 1,
    tolerance_percent DOUBLE PRECISION NOT NULL DEFAULT 2.0,
    tolerance_amount DOUBLE PRECISION NOT NULL DEFAULT 5000.0,
    manager_approval_threshold DOUBLE PRECISION NOT NULL DEFAULT 100000.0,
    po_manager_approval_threshold DOUBLE PRECISION NOT NULL DEFAULT 500000.0,
    reservation_expiry_days INTEGER NOT NULL DEFAULT 7,
    default_lead_time_days INTEGER NOT NULL DEFAULT 7,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by VARCHAR(100)
);

INSERT INTO stock_settings (agency_id, updated_by)
SELECT NULL, 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM stock_settings WHERE agency_id IS NULL);
