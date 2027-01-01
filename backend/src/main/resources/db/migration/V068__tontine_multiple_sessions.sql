-- PR #184 adaptée — Plusieurs sessions de tontine par année.
-- L'annuelle reste unique par année civile. Les sessions complémentaires (EXTRA) ont un code propre.

ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS name character varying(120);
ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS code character varying(40);
ALTER TABLE public.tontine_session ADD COLUMN IF NOT EXISTS kind character varying(20);

UPDATE public.tontine_session
SET name = 'Session annuelle ' || year,
    code = 'ANNUELLE-' || year,
    kind = 'ANNUAL'
WHERE name IS NULL
   OR code IS NULL
   OR kind IS NULL;

ALTER TABLE public.tontine_session ALTER COLUMN name SET NOT NULL;
ALTER TABLE public.tontine_session ALTER COLUMN code SET NOT NULL;
ALTER TABLE public.tontine_session ALTER COLUMN kind SET NOT NULL;

ALTER TABLE public.tontine_session DROP CONSTRAINT IF EXISTS ukg7b9f4xtwknlon44a4websnw9;

ALTER TABLE public.tontine_session DROP CONSTRAINT IF EXISTS uk_tontine_session_code;
ALTER TABLE public.tontine_session
    ADD CONSTRAINT uk_tontine_session_code UNIQUE (code);

ALTER TABLE public.tontine_session DROP CONSTRAINT IF EXISTS tontine_session_kind_check;
ALTER TABLE public.tontine_session
    ADD CONSTRAINT tontine_session_kind_check CHECK ((kind)::text = ANY (ARRAY['ANNUAL'::text, 'EXTRA'::text]));

CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_session_annual_year
    ON public.tontine_session (year)
    WHERE kind = 'ANNUAL';

-- La production contient des adhésions créées en double (double envoi à la même seconde).
-- Seul un doublon vide est désactivé : aucune cotisation, aucune livraison, rien de cotisé.
-- Deux adhésions portant chacune de l'argent font toujours échouer l'index : à régler à la main.
UPDATE public.tontine_member empty_member
SET visibility = 'DELETED',
    mod_user_id = 'V068',
    date_mod = now()
WHERE empty_member.visibility = 'ENABLED'
  AND COALESCE(empty_member.total_contribution, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM public.tontine_collection c WHERE c.tontine_member_id = empty_member.id)
  AND NOT EXISTS (SELECT 1 FROM public.tontine_delivery d WHERE d.tontine_member_id = empty_member.id)
  AND EXISTS (
      SELECT 1 FROM public.tontine_member kept
      WHERE kept.client_id = empty_member.client_id
        AND kept.tontine_session_id = empty_member.tontine_session_id
        AND kept.visibility = 'ENABLED'
        AND kept.id <> empty_member.id
        -- Entre deux adhésions vides, la plus ancienne reste.
        AND (kept.id < empty_member.id
             OR COALESCE(kept.total_contribution, 0) <> 0
             OR EXISTS (SELECT 1 FROM public.tontine_collection c WHERE c.tontine_member_id = kept.id)
             OR EXISTS (SELECT 1 FROM public.tontine_delivery d WHERE d.tontine_member_id = kept.id))
  );

CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_member_client_session_enabled
    ON public.tontine_member (client_id, tontine_session_id)
    WHERE visibility = 'ENABLED';
