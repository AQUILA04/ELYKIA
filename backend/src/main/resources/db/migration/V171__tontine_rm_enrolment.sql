-- V2-R1 : inscription par le chef de recouvrement et prise en charge par le commercial.
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS enrolled_by VARCHAR(100);
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS enrolment_origin VARCHAR(20);
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS late_enrolment BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS acknowledgement_status VARCHAR(20) NOT NULL DEFAULT 'NOT_REQUIRED';
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS acknowledged_by VARCHAR(100);
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS acknowledged_at TIMESTAMP;
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS rejected_reason VARCHAR(500);
ALTER TABLE tontine_member ADD COLUMN IF NOT EXISTS reassigned_by VARCHAR(100);

ALTER TABLE tontine_member DROP CONSTRAINT IF EXISTS ck_tontine_member_enrolment_origin;
ALTER TABLE tontine_member ADD CONSTRAINT ck_tontine_member_enrolment_origin
    CHECK (enrolment_origin IS NULL OR enrolment_origin IN ('CONTROL', 'OTHER'));
ALTER TABLE tontine_member DROP CONSTRAINT IF EXISTS ck_tontine_member_acknowledgement;
ALTER TABLE tontine_member ADD CONSTRAINT ck_tontine_member_acknowledgement
    CHECK (acknowledgement_status IN ('NOT_REQUIRED', 'PENDING', 'ACKNOWLEDGED', 'REJECTED'));

CREATE INDEX IF NOT EXISTS idx_tontine_member_acknowledgement
    ON tontine_member (acknowledgement_status)
    WHERE acknowledgement_status IN ('PENDING', 'REJECTED');

-- Droits : inscrire (chef de recouvrement et gestionnaire) ; réattribuer, annuler, régler (gestionnaire).
CREATE OR REPLACE FUNCTION elykia_grant_rm_enrol_perm(perm_name text, profile_names text[]) RETURNS void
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
      AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

    INSERT INTO public.uacc_perms (accid, permid)
    SELECT a.accid, u.permid
    FROM public.uacc a
    JOIN public.upro pr ON pr.proid = a.proid
    JOIN public.uperm u ON u.permnam = perm_name
    WHERE pr.name = ANY (profile_names)
      AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);
END $$;

SELECT elykia_grant_rm_enrol_perm('ROLE_TONTINE_RM_ENROL',
                                  ARRAY['RECOVERY_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_rm_enrol_perm('ROLE_TONTINE_RM_MANAGE', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);

DROP FUNCTION elykia_grant_rm_enrol_perm(text, text[]);
