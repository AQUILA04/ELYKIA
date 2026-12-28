-- L2 : demandes unifiées comme seul circuit d'écriture.
-- Clé d'envoi mobile, liens commande / livraison vers la demande v2.

ALTER TABLE public.commercial_stock_request
    ADD COLUMN IF NOT EXISTS client_request_id character varying(64);

CREATE UNIQUE INDEX IF NOT EXISTS uk_commercial_stock_request_client_request_id
    ON public.commercial_stock_request (client_request_id)
    WHERE client_request_id IS NOT NULL;

ALTER TABLE public.stock_request_order
    ALTER COLUMN stock_request_id DROP NOT NULL;

ALTER TABLE public.stock_request_order
    ADD COLUMN IF NOT EXISTS commercial_stock_request_id bigint;

ALTER TABLE public.stock_request_order
    DROP CONSTRAINT IF EXISTS fk_stock_request_order_unified_request;

ALTER TABLE public.stock_request_order
    ADD CONSTRAINT fk_stock_request_order_unified_request
        FOREIGN KEY (commercial_stock_request_id)
        REFERENCES public.commercial_stock_request (id);

CREATE UNIQUE INDEX IF NOT EXISTS uk_stock_request_order_unified_active
    ON public.stock_request_order (commercial_stock_request_id, order_id)
    WHERE visibility <> 'DELETED' AND commercial_stock_request_id IS NOT NULL;

ALTER TABLE public.stock_request_order
    DROP CONSTRAINT IF EXISTS ck_stock_request_order_one_request;

ALTER TABLE public.stock_request_order
    ADD CONSTRAINT ck_stock_request_order_one_request
        CHECK (stock_request_id IS NOT NULL OR commercial_stock_request_id IS NOT NULL);

ALTER TABLE public.stock_tontine_request_delivery
    ALTER COLUMN stock_tontine_request_id DROP NOT NULL;

ALTER TABLE public.stock_tontine_request_delivery
    ADD COLUMN IF NOT EXISTS commercial_stock_request_id bigint;

ALTER TABLE public.stock_tontine_request_delivery
    DROP CONSTRAINT IF EXISTS fk_stock_tontine_request_delivery_unified;

ALTER TABLE public.stock_tontine_request_delivery
    ADD CONSTRAINT fk_stock_tontine_request_delivery_unified
        FOREIGN KEY (commercial_stock_request_id)
        REFERENCES public.commercial_stock_request (id);

ALTER TABLE public.stock_tontine_request_delivery
    DROP CONSTRAINT IF EXISTS ck_stock_tontine_request_delivery_one_request;

ALTER TABLE public.stock_tontine_request_delivery
    ADD CONSTRAINT ck_stock_tontine_request_delivery_one_request
        CHECK (stock_tontine_request_id IS NOT NULL OR commercial_stock_request_id IS NOT NULL);
