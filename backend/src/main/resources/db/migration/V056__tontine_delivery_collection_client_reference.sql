-- Référence de commande portée par le complément, pour le rattacher même si la synchro
-- envoie la collecte avant la commande. Les compléments déjà en base ne sont pas modifiés.

ALTER TABLE public.tontine_collection
    ADD COLUMN IF NOT EXISTS delivery_client_reference character varying(80);

CREATE INDEX IF NOT EXISTS idx_tontine_collection_delivery_client_ref
    ON public.tontine_collection (tontine_member_id, delivery_client_reference);
