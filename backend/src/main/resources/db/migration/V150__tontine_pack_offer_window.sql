-- V2-C2 : fenêtre d'adhésion de l'offre d'édition. Un code et un pack de catalogue ne sont réservés
-- que par les offres non archivées, pour pouvoir les reproposer après l'archivage d'un brouillon.

ALTER TABLE public.tontine_pack
    ADD COLUMN IF NOT EXISTS enrollment_start_date DATE,
    ADD COLUMN IF NOT EXISTS enrollment_end_date DATE;

ALTER TABLE public.tontine_pack
    DROP CONSTRAINT IF EXISTS chk_tontine_pack_enrollment_window;
ALTER TABLE public.tontine_pack
    ADD CONSTRAINT chk_tontine_pack_enrollment_window CHECK (
        enrollment_start_date IS NULL OR enrollment_end_date IS NULL
        OR enrollment_end_date >= enrollment_start_date);

ALTER TABLE public.tontine_pack DROP CONSTRAINT IF EXISTS uq_tontine_pack_session_code;
ALTER TABLE public.tontine_pack DROP CONSTRAINT IF EXISTS uq_tontine_pack_session_catalog_pack;

CREATE UNIQUE INDEX IF NOT EXISTS uq_tontine_pack_session_code
    ON public.tontine_pack (tontine_session_id, code) WHERE status <> 'ARCHIVED';
CREATE UNIQUE INDEX IF NOT EXISTS uq_tontine_pack_session_catalog_pack
    ON public.tontine_pack (tontine_session_id, catalog_pack_id) WHERE status <> 'ARCHIVED';
