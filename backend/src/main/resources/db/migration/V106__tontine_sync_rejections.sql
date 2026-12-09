-- Refonte Tontine (lot 5) : journal des synchronisations rejetées en lecture seule (400 / 409 / 500).
-- Pas de litiges : le commercial corrige et renvoie ; la ligne est marquée résolue quand la référence passe.

CREATE TABLE IF NOT EXISTS public.tontine_sync_rejection (
    id                  BIGSERIAL PRIMARY KEY,
    agency_id           BIGINT REFERENCES public.agency(id),
    commercial_username VARCHAR(120) NOT NULL,
    item_type           VARCHAR(30) NOT NULL,
    mobile_reference    VARCHAR(120),
    tontine_member_id   BIGINT,
    tontine_session_id  BIGINT,
    http_status         INTEGER NOT NULL,
    error_code          VARCHAR(80),
    error_message       TEXT NOT NULL,
    payload_summary     TEXT,
    rejected_at         TIMESTAMP NOT NULL,
    resolved_at         TIMESTAMP,
    resolved_entity_id  BIGINT,
    CONSTRAINT chk_tontine_sync_rejection_type CHECK (
        item_type IN ('COLLECTION', 'MEMBER', 'ORDER', 'DELIVERY')
    )
);

CREATE INDEX IF NOT EXISTS idx_tontine_sync_rejection_agency
    ON public.tontine_sync_rejection (agency_id, rejected_at DESC);
CREATE INDEX IF NOT EXISTS idx_tontine_sync_rejection_commercial
    ON public.tontine_sync_rejection (commercial_username, resolved_at, rejected_at DESC);
CREATE INDEX IF NOT EXISTS idx_tontine_sync_rejection_ref
    ON public.tontine_sync_rejection (mobile_reference, item_type)
    WHERE mobile_reference IS NOT NULL;
