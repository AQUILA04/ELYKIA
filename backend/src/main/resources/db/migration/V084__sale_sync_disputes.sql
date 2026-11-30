-- Vente refusée à la synchronisation : le chef d'agence la voit et décide.

CREATE TABLE sale_sync_dispute (
    id                    BIGSERIAL PRIMARY KEY,
    agency_id             BIGINT,
    sale_reference        VARCHAR(80) NOT NULL,
    commercial_username   VARCHAR(120),
    reason                VARCHAR(500) NOT NULL,
    payload               VARCHAR(4000),
    status                VARCHAR(20) NOT NULL,
    opened_at             TIMESTAMP NOT NULL,
    decided_by            VARCHAR(120),
    decided_at            TIMESTAMP,
    decision_note         VARCHAR(500)
);
CREATE INDEX idx_sale_sync_dispute_status ON sale_sync_dispute (agency_id, status, id);
