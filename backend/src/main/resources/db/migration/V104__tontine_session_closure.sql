-- Refonte Tontine (lot 4) : clôture paramétrée par agence/session, prolongation, réouverture motivée,
-- unicité annuelle par (agency_id, year) et journal tontine_session_closure.

-- Rattrapage agency_id pour toute session historique encore sans agence.
DO $$
DECLARE
    default_agency_id BIGINT;
BEGIN
    SELECT id INTO default_agency_id FROM public.agency ORDER BY id ASC LIMIT 1;
    IF default_agency_id IS NOT NULL THEN
        UPDATE public.tontine_session
        SET agency_id = default_agency_id
        WHERE agency_id IS NULL;
    END IF;
END $$;

ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS auto_close_enabled boolean NOT NULL DEFAULT true;
ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS closure_rule character varying(30) NOT NULL DEFAULT 'END_DATE';
ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS extended_until date;
ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS extension_reason character varying(500);
ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS extended_by character varying(100);
ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS extended_at timestamp(6) without time zone;

-- Unicité de la session annuelle par (agency_id, year) — décision q. 11.
DROP INDEX IF EXISTS public.uk_tontine_session_annual_year;
CREATE UNIQUE INDEX IF NOT EXISTS uq_tontine_session_annual_agency_year
    ON public.tontine_session (agency_id, year)
    WHERE kind = 'ANNUAL' AND agency_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.tontine_session_closure (
    id                  BIGSERIAL PRIMARY KEY,
    tontine_session_id  BIGINT NOT NULL REFERENCES public.tontine_session(id),
    agency_id           BIGINT REFERENCES public.agency(id),
    action_type         VARCHAR(30) NOT NULL,
    checks_json         TEXT,
    blocking_count      INTEGER NOT NULL DEFAULT 0,
    warning_count       INTEGER NOT NULL DEFAULT 0,
    result_status       VARCHAR(30) NOT NULL,
    performed_by        VARCHAR(120) NOT NULL,
    performed_at        TIMESTAMP NOT NULL,
    reason              VARCHAR(500),
    total_members       INTEGER NOT NULL DEFAULT 0,
    total_savings       NUMERIC(19,2) NOT NULL DEFAULT 0,
    total_society_share NUMERIC(19,2) NOT NULL DEFAULT 0,
    total_available     NUMERIC(19,2) NOT NULL DEFAULT 0,
    CONSTRAINT chk_tontine_session_closure_action CHECK (
        action_type IN ('AUTO_CLOSE', 'MANUAL_CLOSE', 'EXTEND', 'REOPEN', 'ENDED')
    )
);

CREATE INDEX IF NOT EXISTS idx_tontine_session_closure_session
    ON public.tontine_session_closure (tontine_session_id, performed_at DESC);
CREATE INDEX IF NOT EXISTS idx_tontine_session_closure_agency
    ON public.tontine_session_closure (agency_id, performed_at DESC);
