-- Lot 4 : Refonte des inventaires (complet, tournant, ciblé, aveugle, second comptage)

CREATE TABLE IF NOT EXISTS stock_count (
    id BIGSERIAL PRIMARY KEY,
    reference VARCHAR(60) NOT NULL UNIQUE,
    agency_id BIGINT NOT NULL REFERENCES agency(id),
    count_type VARCHAR(20) NOT NULL DEFAULT 'FULL',
    status VARCHAR(30) NOT NULL DEFAULT 'PLANNED',
    planned_date DATE NOT NULL DEFAULT CURRENT_DATE,
    blind_count BOOLEAN NOT NULL DEFAULT TRUE,
    second_count_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    freeze_positions BOOLEAN NOT NULL DEFAULT TRUE,
    scope_description VARCHAR(500),
    notes VARCHAR(1000),
    created_by VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMP,
    started_by VARCHAR(100),
    counting_finished_at TIMESTAMP,
    submitted_at TIMESTAMP,
    submitted_by VARCHAR(100),
    approved_at TIMESTAMP,
    approved_by VARCHAR(100),
    posted_at TIMESTAMP,
    posted_by VARCHAR(100),
    cancelled_at TIMESTAMP,
    cancelled_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_stock_count_agency_status ON stock_count (agency_id, status, planned_date DESC);

CREATE TABLE IF NOT EXISTS stock_count_line (
    id BIGSERIAL PRIMARY KEY,
    count_id BIGINT NOT NULL REFERENCES stock_count(id) ON DELETE CASCADE,
    article_id BIGINT NOT NULL REFERENCES articles(id),
    bin_location VARCHAR(64),
    system_quantity INTEGER NOT NULL DEFAULT 0,
    first_count_quantity INTEGER,
    first_counted_by VARCHAR(100),
    first_counted_at TIMESTAMP,
    second_count_required BOOLEAN NOT NULL DEFAULT FALSE,
    second_count_quantity INTEGER,
    second_counted_by VARCHAR(100),
    second_counted_at TIMESTAMP,
    final_quantity INTEGER,
    discrepancy_quantity INTEGER,
    unit_cost DOUBLE PRECISION NOT NULL DEFAULT 0,
    discrepancy_value DOUBLE PRECISION NOT NULL DEFAULT 0,
    decision VARCHAR(30),
    decision_reason VARCHAR(500),
    impute_username VARCHAR(100),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    note VARCHAR(500),
    CONSTRAINT uq_stock_count_line UNIQUE (count_id, article_id)
);

CREATE INDEX IF NOT EXISTS idx_scl_count_status_bin ON stock_count_line (count_id, status, bin_location);

CREATE TABLE IF NOT EXISTS stock_count_assignment (
    id BIGSERIAL PRIMARY KEY,
    count_id BIGINT NOT NULL REFERENCES stock_count(id) ON DELETE CASCADE,
    username VARCHAR(100) NOT NULL,
    role_type VARCHAR(30) NOT NULL DEFAULT 'FIRST_COUNTER'
);

CREATE INDEX IF NOT EXISTS idx_sca_count ON stock_count_assignment (count_id);
