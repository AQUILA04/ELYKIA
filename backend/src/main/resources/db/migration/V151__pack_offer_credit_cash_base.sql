-- V2-C3 : base du Module 10. Offres crédit et comptant d'un pack du catalogue, en brouillon seulement.
-- La contrainte de statut sera élargie par la phase qui ouvrira la vente.

CREATE TABLE IF NOT EXISTS public.pack_offer (
    id                      BIGSERIAL PRIMARY KEY,
    catalog_pack_id         BIGINT NOT NULL REFERENCES public.catalog_pack(id),
    catalog_pack_version_id BIGINT NOT NULL REFERENCES public.catalog_pack_version(id),
    operation               VARCHAR(20) NOT NULL,
    agency_id               BIGINT REFERENCES public.agency(id),
    period_start            DATE,
    period_end              DATE,
    pack_price              NUMERIC(19,2) NOT NULL,
    status                  VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by              VARCHAR(120),
    CONSTRAINT chk_pack_offer_operation CHECK (operation IN ('CREDIT', 'CASH')),
    CONSTRAINT chk_pack_offer_status CHECK (status = 'DRAFT'),
    CONSTRAINT chk_pack_offer_price CHECK (pack_price > 0),
    CONSTRAINT chk_pack_offer_period CHECK (
        period_start IS NULL OR period_end IS NULL OR period_end >= period_start),
    CONSTRAINT uq_pack_offer_scope UNIQUE NULLS NOT DISTINCT
        (catalog_pack_version_id, operation, agency_id, period_start)
);

CREATE INDEX IF NOT EXISTS idx_pack_offer_catalog_pack ON public.pack_offer (catalog_pack_id);
