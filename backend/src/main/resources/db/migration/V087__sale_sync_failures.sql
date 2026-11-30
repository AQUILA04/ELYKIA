-- Historique des ventes refusées à la synchronisation. Aucune décision : le commercial corrige et resynchronise.

CREATE TABLE sale_sync_failure (
    id                    BIGSERIAL PRIMARY KEY,
    agency_id             BIGINT,
    commercial_username   VARCHAR(120),
    sale_reference        VARCHAR(80),
    path                  VARCHAR(200) NOT NULL,
    message               VARCHAR(500) NOT NULL,
    occurred_at           TIMESTAMP NOT NULL
);
CREATE INDEX idx_sale_sync_failure_day ON sale_sync_failure (agency_id, occurred_at DESC);
