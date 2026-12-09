-- Refonte Tontine (lot 5) : séparation explicite cotisation_date / received_on,
-- code d'authenticité sur les collectes et demandes d'annulation (COM -> ADM).

ALTER TABLE public.tontine_collection ADD COLUMN IF NOT EXISTS cotisation_date date;
ALTER TABLE public.tontine_collection ADD COLUMN IF NOT EXISTS received_on date;
ALTER TABLE public.tontine_collection ADD COLUMN IF NOT EXISTS authenticity_code character varying(20);

UPDATE public.tontine_collection
SET cotisation_date = COALESCE(accounting_date, CAST(collection_date AS date))
WHERE cotisation_date IS NULL;

UPDATE public.tontine_collection
SET received_on = COALESCE(CAST(operation_date AS date), CAST(date_reg AS date), CAST(collection_date AS date))
WHERE received_on IS NULL;

UPDATE public.tontine_collection
SET authenticity_code = 'ELY-'
        || UPPER(SUBSTRING(MD5('tontine-col-' || id::text) FROM 1 FOR 4))
        || '-'
        || UPPER(SUBSTRING(MD5('tontine-col-' || id::text) FROM 5 FOR 4))
WHERE authenticity_code IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_tontine_collection_authenticity_code
    ON public.tontine_collection (authenticity_code)
    WHERE authenticity_code IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_tontine_collection_cotisation_date
    ON public.tontine_collection (cotisation_date);

CREATE INDEX IF NOT EXISTS idx_tontine_collection_received_on
    ON public.tontine_collection (received_on);

CREATE TABLE IF NOT EXISTS public.tontine_collection_cancel_request (
    id                      BIGSERIAL PRIMARY KEY,
    agency_id               BIGINT REFERENCES public.agency(id),
    tontine_collection_id   BIGINT NOT NULL REFERENCES public.tontine_collection(id),
    tontine_member_id       BIGINT NOT NULL REFERENCES public.tontine_member(id),
    commercial_username     VARCHAR(120) NOT NULL,
    amount                  NUMERIC(19,2) NOT NULL,
    cotisation_date         DATE,
    received_on             DATE,
    already_deposited       BOOLEAN NOT NULL DEFAULT FALSE,
    deposit_reference       VARCHAR(120),
    reason                  VARCHAR(500) NOT NULL,
    attachment_url          VARCHAR(500),
    status                  VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    requested_by            VARCHAR(120) NOT NULL,
    requested_at            TIMESTAMP NOT NULL,
    decided_by              VARCHAR(120),
    decided_at              TIMESTAMP,
    decision_note           VARCHAR(500),
    CONSTRAINT chk_tontine_cancel_req_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_tontine_cancel_req_agency_status
    ON public.tontine_collection_cancel_request (agency_id, status, requested_at DESC);
CREATE INDEX IF NOT EXISTS idx_tontine_cancel_req_collection
    ON public.tontine_collection_cancel_request (tontine_collection_id, status);
