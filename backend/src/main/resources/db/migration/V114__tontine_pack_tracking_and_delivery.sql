-- V114 : Tontine Packs — suivi collecte, prévision besoins, substitutions & remise pack + argent (Lot 3.2)

ALTER TABLE public.tontine_delivery
    ADD COLUMN IF NOT EXISTS tontine_pack_id              BIGINT REFERENCES public.tontine_pack(id),
    ADD COLUMN IF NOT EXISTS pack_retail_value            NUMERIC(19,2),
    ADD COLUMN IF NOT EXISTS pack_discount_amount         NUMERIC(19,2),
    ADD COLUMN IF NOT EXISTS surplus_amount               NUMERIC(19,2),
    ADD COLUMN IF NOT EXISTS surplus_payout_mode          VARCHAR(20),
    ADD COLUMN IF NOT EXISTS surplus_treasury_movement_id BIGINT,
    ADD COLUMN IF NOT EXISTS topup_amount                 NUMERIC(19,2),
    ADD COLUMN IF NOT EXISTS downgraded_from_pack_id      BIGINT REFERENCES public.tontine_pack(id);

ALTER TABLE public.tontine_delivery_item
    ADD COLUMN IF NOT EXISTS tontine_pack_item_id        BIGINT REFERENCES public.tontine_pack_item(id),
    ADD COLUMN IF NOT EXISTS substituted_from_article_id BIGINT REFERENCES public.articles(id),
    ADD COLUMN IF NOT EXISTS allocated_line_amount       NUMERIC(19,2);

CREATE TABLE IF NOT EXISTS public.tontine_pack_substitution_request (
    id                     BIGSERIAL PRIMARY KEY,
    delivery_id            BIGINT NOT NULL REFERENCES public.tontine_delivery(id) ON DELETE CASCADE,
    original_article_id    BIGINT NOT NULL REFERENCES public.articles(id),
    replacement_article_id BIGINT NOT NULL REFERENCES public.articles(id),
    quantity               INTEGER NOT NULL DEFAULT 1,
    reason                 VARCHAR(500) NOT NULL,
    status                 VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    requested_by           VARCHAR(120) NOT NULL,
    decided_by             VARCHAR(120),
    decided_at             TIMESTAMP,
    created_at             TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_tontine_pack_sub_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_tontine_pack_sub_delivery
    ON public.tontine_pack_substitution_request (delivery_id, status);

CREATE TABLE IF NOT EXISTS public.tontine_pack_need_snapshot (
    id                       BIGSERIAL PRIMARY KEY,
    snapshot_date            DATE NOT NULL,
    session_id               BIGINT NOT NULL REFERENCES public.tontine_session(id),
    agency_id                BIGINT REFERENCES public.agency(id),
    article_id               BIGINT NOT NULL REFERENCES public.articles(id),
    max_qty                  INTEGER NOT NULL DEFAULT 0,
    probable_qty             INTEGER NOT NULL DEFAULT 0,
    warehouse_available      INTEGER NOT NULL DEFAULT 0,
    commercial_tontine_stock INTEGER NOT NULL DEFAULT 0,
    pending_po_qty           INTEGER NOT NULL DEFAULT 0,
    to_buy_qty               INTEGER NOT NULL DEFAULT 0,
    computed_at              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_tontine_pack_need_snapshot UNIQUE NULLS NOT DISTINCT (snapshot_date, session_id, agency_id, article_id)
);

CREATE INDEX IF NOT EXISTS idx_tontine_pack_need_snapshot_lookup
    ON public.tontine_pack_need_snapshot (session_id, snapshot_date DESC);
