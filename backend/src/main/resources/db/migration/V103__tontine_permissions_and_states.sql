-- Refonte Tontine (lot 1) : permissions fines ROLE_TONTINE_* et états de membre sans ambiguïté.
-- ORDER_AWAITING = commande saisie, en attente de validation ; PENDING (sans commande) = à commander ;
-- READY = préparée par le magasinier et prête pour la remise ; SETTLED_NO_DELIVERY = soldé sans livraison.

CREATE OR REPLACE FUNCTION elykia_grant_tontine_perm(perm_name text, profile_names text[]) RETURNS void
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

SELECT elykia_grant_tontine_perm('ROLE_TONTINE_SESSION_MANAGE', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_SESSION_CLOSE', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_SESSION_REOPEN', ARRAY['ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_COLLECT', ARRAY['PROMOTER', 'RECOVERY_MANAGER', 'SECRETARY', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_COLLECTION_CANCEL_REQUEST', ARRAY['PROMOTER', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_COLLECTION_CANCEL', ARRAY['ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_ORDER_CREATE', ARRAY['PROMOTER', 'RECOVERY_MANAGER', 'SECRETARY', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_ORDER_VALIDATE', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_DELIVER', ARRAY['PROMOTER', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_SETTLE_MEMBER', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_perm('ROLE_TONTINE_SETTINGS', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);

DROP FUNCTION elykia_grant_tontine_perm(text, text[]);

-- Extension des statuts de livraison des membres (sans ambiguïté sur PENDING).
ALTER TABLE public.tontine_member DROP CONSTRAINT IF EXISTS tontine_member_delivery_status_check;
ALTER TABLE public.tontine_member
    ADD CONSTRAINT tontine_member_delivery_status_check CHECK (
        (delivery_status)::text = ANY (ARRAY[
            'SESSION_INPROGRESS'::text,
            'PENDING'::text,
            'ORDER_AWAITING'::text,
            'VALIDATED'::text,
            'READY'::text,
            'DELIVERED'::text,
            'SETTLED_NO_DELIVERY'::text
        ])
    );

-- Migration des données : un membre PENDING ayant déjà une commande passe à ORDER_AWAITING.
UPDATE public.tontine_member tm
SET delivery_status = 'ORDER_AWAITING'
WHERE tm.delivery_status = 'PENDING'
  AND EXISTS (
      SELECT 1 FROM public.tontine_delivery td
      WHERE td.tontine_member_id = tm.id
        AND td.visibility = 'ENABLED'
  );

-- Colonnes de suivi du pipeline de préparation (VALIDATED -> READY -> DELIVERED) sur tontine_delivery.
ALTER TABLE public.tontine_delivery ADD COLUMN IF NOT EXISTS ready_at timestamp(6) without time zone;
ALTER TABLE public.tontine_delivery ADD COLUMN IF NOT EXISTS ready_by character varying(100);
ALTER TABLE public.tontine_delivery ADD COLUMN IF NOT EXISTS stock_request_id bigint;
