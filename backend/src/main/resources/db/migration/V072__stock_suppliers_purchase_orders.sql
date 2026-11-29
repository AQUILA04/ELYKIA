-- Lot 3 : Fournisseurs, bons de commande fournisseur et enrichissement des réceptions

CREATE TABLE IF NOT EXISTS supplier (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    contact_name VARCHAR(150),
    phone VARCHAR(50),
    email VARCHAR(150),
    address VARCHAR(500),
    default_lead_time_days INTEGER NOT NULL DEFAULT 7,
    payment_terms VARCHAR(200),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS purchase_order (
    id BIGSERIAL PRIMARY KEY,
    reference VARCHAR(60) NOT NULL UNIQUE,
    agency_id BIGINT NOT NULL REFERENCES agency(id),
    supplier_id BIGINT NOT NULL REFERENCES supplier(id),
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    order_date DATE NOT NULL DEFAULT CURRENT_DATE,
    expected_delivery_date DATE,
    total_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
    notes VARCHAR(1000),
    created_by VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_at TIMESTAMP,
    submitted_by VARCHAR(100),
    approved_at TIMESTAMP,
    approved_by VARCHAR(100),
    sent_at TIMESTAMP,
    sent_by VARCHAR(100),
    closed_at TIMESTAMP,
    closed_by VARCHAR(100),
    cancelled_at TIMESTAMP,
    cancelled_by VARCHAR(100),
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_po_agency_status ON purchase_order (agency_id, status, order_date DESC);
CREATE INDEX IF NOT EXISTS idx_po_supplier ON purchase_order (supplier_id, order_date DESC);

CREATE TABLE IF NOT EXISTS purchase_order_line (
    id BIGSERIAL PRIMARY KEY,
    purchase_order_id BIGINT NOT NULL REFERENCES purchase_order(id) ON DELETE CASCADE,
    article_id BIGINT NOT NULL REFERENCES articles(id),
    quantity_ordered INTEGER NOT NULL,
    quantity_received INTEGER NOT NULL DEFAULT 0,
    unit_price DOUBLE PRECISION NOT NULL DEFAULT 0,
    total_price DOUBLE PRECISION NOT NULL DEFAULT 0,
    notes VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_pol_po ON purchase_order_line (purchase_order_id);
CREATE INDEX IF NOT EXISTS idx_pol_article ON purchase_order_line (article_id);

ALTER TABLE stock_reception
    ADD COLUMN IF NOT EXISTS supplier_id BIGINT REFERENCES supplier(id),
    ADD COLUMN IF NOT EXISTS purchase_order_id BIGINT REFERENCES purchase_order(id),
    ADD COLUMN IF NOT EXISTS delivery_note_number VARCHAR(100),
    ADD COLUMN IF NOT EXISTS invoice_number VARCHAR(100),
    ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS submitted_by VARCHAR(100);

ALTER TABLE stock_reception_item
    ADD COLUMN IF NOT EXISTS quantity_ordered INTEGER,
    ADD COLUMN IF NOT EXISTS quantity_received INTEGER,
    ADD COLUMN IF NOT EXISTS quantity_accepted INTEGER,
    ADD COLUMN IF NOT EXISTS quantity_rejected INTEGER DEFAULT 0,
    ADD COLUMN IF NOT EXISTS rejection_reason VARCHAR(500);
