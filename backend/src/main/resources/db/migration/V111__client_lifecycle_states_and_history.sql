-- Validation des clients 2027 (Lot 1.1) : états DORMANT / ARCHIVED, date de saisie terrain (RG-14),
-- historique des changements d'état et de champs (RG-06, RG-07) et permissions fines.

-- 1. Étendre la contrainte CHECK sur client.activation_status (V002) pour accepter DORMANT et ARCHIVED.
DO $$
DECLARE
    constraint_name text;
BEGIN
    FOR constraint_name IN
        SELECT con.conname
        FROM pg_constraint con
        JOIN pg_class rel ON rel.oid = con.conrelid
        JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
        WHERE nsp.nspname = 'public'
          AND rel.relname = 'client'
          AND con.contype = 'c'
          AND pg_get_constraintdef(con.oid) ILIKE '%activation_status%'
    LOOP
        EXECUTE format('ALTER TABLE public.client DROP CONSTRAINT IF EXISTS %I', constraint_name);
    END LOOP;
END $$;

-- Les lignes historiques sans statut étaient traitées comme actives. On les aligne
-- avant que isActivationActive() ne refuse null, pour que la bascule puisse les classer.
UPDATE public.client
SET activation_status = 'ACTIVE'
WHERE activation_status IS NULL;

ALTER TABLE public.client
    ADD CONSTRAINT client_activation_status_check CHECK (
        (activation_status)::text = ANY (ARRAY[
            'PENDING'::text,
            'ACTIVE'::text,
            'REJECTED'::text,
            'DORMANT'::text,
            'ARCHIVED'::text
        ])
    );

-- 2. Colonnes de cycle de vie et date de saisie terrain sur client.
ALTER TABLE public.client ADD COLUMN IF NOT EXISTS captured_at TIMESTAMP(6) WITHOUT TIME ZONE;
ALTER TABLE public.client ADD COLUMN IF NOT EXISTS last_renewed_at TIMESTAMP(6) WITHOUT TIME ZONE;
ALTER TABLE public.client ADD COLUMN IF NOT EXISTS last_renewed_by VARCHAR(100);
ALTER TABLE public.client ADD COLUMN IF NOT EXISTS phone_verified_with_client BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.client ADD COLUMN IF NOT EXISTS active_cycle_year INTEGER;

UPDATE public.client
SET captured_at = COALESCE(date_reg, sync_date::timestamp)
WHERE captured_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_client_activation_agency ON public.client (activation_status, agency_id);
CREATE INDEX IF NOT EXISTS idx_client_activation_collector ON public.client (activation_status, collector);

-- 3. Historique des changements d'état (RG-06).
CREATE TABLE IF NOT EXISTS public.client_status_history (
    id BIGSERIAL PRIMARY KEY,
    client_id BIGINT NOT NULL REFERENCES public.client(id),
    previous_status VARCHAR(20),
    new_status VARCHAR(20) NOT NULL,
    changed_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    changed_by VARCHAR(100) NOT NULL,
    source VARCHAR(30) NOT NULL,
    reason VARCHAR(500),
    captured_at TIMESTAMP(6) WITHOUT TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_client_status_history_client ON public.client_status_history (client_id, changed_at DESC);

-- 4. Historique des modifications de champs au renouvellement / mise à jour (RG-07).
CREATE TABLE IF NOT EXISTS public.client_field_change_history (
    id BIGSERIAL PRIMARY KEY,
    client_id BIGINT NOT NULL REFERENCES public.client(id),
    renewal_batch_id VARCHAR(64),
    field_name VARCHAR(80) NOT NULL,
    old_value TEXT,
    new_value TEXT,
    captured_at TIMESTAMP(6) WITHOUT TIME ZONE,
    changed_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    changed_by VARCHAR(100) NOT NULL,
    source VARCHAR(30) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_client_field_change_history_client ON public.client_field_change_history (client_id, changed_at DESC);

-- 5. Permissions fines Validation Clients 2027 (Gestionnaire / Admin / Super Admin).
CREATE OR REPLACE FUNCTION elykia_grant_client_2027_perm(perm_name text, profile_names text[]) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
    SELECT 'System', NOW(), 'ENABLED', perm_name, perm_name
    WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = perm_name);

    INSERT INTO public.upro_perms (permid, proid)
    SELECT u.permid, pr.proid
    FROM public.uperm u
    CROSS JOIN public.upro pr
    WHERE u.permnam = perm_name
      AND pr.name = ANY (profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid
      );

    INSERT INTO public.uacc_perms (accid, permid)
    SELECT a.accid, u.permid
    FROM public.uacc a
    JOIN public.upro pr ON pr.proid = a.proid
    JOIN public.uperm u ON u.permnam = perm_name
    WHERE pr.name = ANY (profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid
      );
END $$;

SELECT elykia_grant_client_2027_perm('ROLE_CLIENT_ARCHIVE_DORMANT', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_client_2027_perm('ROLE_CLIENT_VALIDATION_SETTINGS', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_client_2027_perm('ROLE_CLIENT_DUPLICATE_RESOLVE', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);

DROP FUNCTION elykia_grant_client_2027_perm(text, text[]);
