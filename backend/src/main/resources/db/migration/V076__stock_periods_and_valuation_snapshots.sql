-- Lot 6 : Clôture mensuelle du stock par agence et instantanés de valorisation FIFO

CREATE TABLE IF NOT EXISTS stock_period (
    id BIGSERIAL PRIMARY KEY,
    agency_id BIGINT NOT NULL REFERENCES agency(id),
    period_year INTEGER NOT NULL,
    period_month INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    closing_started_at TIMESTAMP,
    closing_started_by VARCHAR(100),
    closed_at TIMESTAMP,
    closed_by VARCHAR(100),
    reopened_at TIMESTAMP,
    reopened_by VARCHAR(100),
    reopen_reason VARCHAR(500),
    total_valuation DOUBLE PRECISION NOT NULL DEFAULT 0,
    total_articles INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_stock_period_agency_ym UNIQUE (agency_id, period_year, period_month)
);

CREATE INDEX IF NOT EXISTS idx_stock_period_agency_status ON stock_period (agency_id, status, period_year DESC, period_month DESC);

CREATE TABLE IF NOT EXISTS stock_valuation_snapshot (
    id BIGSERIAL PRIMARY KEY,
    period_id BIGINT NOT NULL REFERENCES stock_period(id) ON DELETE CASCADE,
    agency_id BIGINT NOT NULL REFERENCES agency(id),
    article_id BIGINT NOT NULL REFERENCES articles(id),
    on_hand_quantity INTEGER NOT NULL DEFAULT 0,
    reserved_quantity INTEGER NOT NULL DEFAULT 0,
    in_transit_quantity INTEGER NOT NULL DEFAULT 0,
    quarantine_quantity INTEGER NOT NULL DEFAULT 0,
    fifo_valuation DOUBLE PRECISION NOT NULL DEFAULT 0,
    entries_quantity INTEGER NOT NULL DEFAULT 0,
    releases_quantity INTEGER NOT NULL DEFAULT 0,
    adjustments_quantity INTEGER NOT NULL DEFAULT 0,
    snapshot_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_stock_val_snap_period_article UNIQUE (period_id, article_id)
);

CREATE INDEX IF NOT EXISTS idx_stock_val_snap_agency ON stock_valuation_snapshot (agency_id, period_id);
