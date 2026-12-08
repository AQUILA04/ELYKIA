-- Refonte Tontine (lot 4) : solde sans livraison (SETTLED_NO_DELIVERY), traçabilité pièce sur
-- client_account_movement et paramètres seuils tontine.

ALTER TABLE public.client_account_movement ADD COLUMN IF NOT EXISTS reference character varying(80);
ALTER TABLE public.client_account_movement ADD COLUMN IF NOT EXISTS treasury_voucher_reference character varying(80);
ALTER TABLE public.client_account_movement ADD COLUMN IF NOT EXISTS settlement_id bigint;

CREATE UNIQUE INDEX IF NOT EXISTS uq_client_account_movement_reference
    ON public.client_account_movement (reference)
    WHERE reference IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.tontine_member_settlement (
    id                          BIGSERIAL PRIMARY KEY,
    agency_id                   BIGINT REFERENCES public.agency(id),
    tontine_member_id           BIGINT NOT NULL UNIQUE REFERENCES public.tontine_member(id),
    tontine_session_id          BIGINT NOT NULL REFERENCES public.tontine_session(id),
    client_id                   BIGINT NOT NULL REFERENCES public.client(id),
    commercial_username         VARCHAR(120),
    gross_contribution          NUMERIC(19,2) NOT NULL DEFAULT 0,
    society_share_retained      NUMERIC(19,2) NOT NULL DEFAULT 0,
    net_credited                NUMERIC(19,2) NOT NULL DEFAULT 0,
    reason                      VARCHAR(500) NOT NULL,
    reference                   VARCHAR(80) NOT NULL UNIQUE,
    client_account_movement_id  BIGINT REFERENCES public.client_account_movement(id),
    treasury_voucher_reference  VARCHAR(80) NOT NULL,
    decided_by                  VARCHAR(120) NOT NULL,
    decided_at                  TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_tontine_member_settlement_session
    ON public.tontine_member_settlement (tontine_session_id, decided_at DESC);
CREATE INDEX IF NOT EXISTS idx_tontine_member_settlement_agency
    ON public.tontine_member_settlement (agency_id, decided_at DESC);
