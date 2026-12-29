-- G10 : une seule demande d'adhésion PENDING par client et par session.
-- Une demande REJECTED ou APPROVED ne bloque pas une nouvelle demande.

UPDATE public.tontine_membership_request later
SET status = 'REJECTED',
    decided_by = COALESCE(later.decided_by, 'system'),
    decided_at = COALESCE(later.decided_at, CURRENT_TIMESTAMP),
    decision_note = COALESCE(later.decision_note, 'Doublon de demande en attente : la plus ancienne est conservée.')
WHERE later.status = 'PENDING'
  AND EXISTS (
      SELECT 1
      FROM public.tontine_membership_request earlier
      WHERE earlier.client_id = later.client_id
        AND earlier.tontine_session_id = later.tontine_session_id
        AND earlier.status = 'PENDING'
        AND earlier.id < later.id
  );

CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_membership_req_pending
    ON public.tontine_membership_request (client_id, tontine_session_id)
    WHERE status = 'PENDING';
