-- Idempotence des demandes de sortie tontine saisies à la main.
-- Les clients anciens omettent la clé : la colonne reste nullable.
-- L'index unique partiel ignore les NULL (plusieurs demandes sans clé restent possibles).

ALTER TABLE public.stock_tontine_request
    ADD COLUMN IF NOT EXISTS client_request_id character varying(64);

CREATE UNIQUE INDEX IF NOT EXISTS uk_stock_tontine_request_client_request_id
    ON public.stock_tontine_request (client_request_id)
    WHERE client_request_id IS NOT NULL;
