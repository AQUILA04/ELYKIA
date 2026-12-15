-- ============================================================================
-- V117 — Journal d'alertes contrats (idempotent J-30/J-15/J-7/J0)
--        et permissions Personnel & Paie (Étape 4, Lot 4.1).
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.staff_alert_log (
    id                 BIGSERIAL PRIMARY KEY,
    staff_contract_id  BIGINT       NOT NULL REFERENCES public.staff_contract(id) ON DELETE CASCADE,
    staff_member_id    BIGINT       NOT NULL REFERENCES public.staff_member(id) ON DELETE CASCADE,
    alert_type         VARCHAR(40)  NOT NULL,
    threshold_days     INTEGER      NOT NULL,
    target_date        DATE         NOT NULL,
    sent_at            TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    channel            VARCHAR(30)  NOT NULL DEFAULT 'IN_APP',
    recipient_summary  VARCHAR(300),
    CONSTRAINT uq_staff_alert_log_idempotent UNIQUE (staff_contract_id, alert_type, threshold_days),
    CONSTRAINT chk_staff_alert_type CHECK (alert_type IN ('CONTRACT_EXPIRY', 'PROBATION_END'))
);

CREATE INDEX IF NOT EXISTS idx_staff_alert_log_member ON public.staff_alert_log (staff_member_id, sent_at DESC);

-- Seed idempotent des 10 permissions Personnel & Paie
CREATE OR REPLACE FUNCTION elykia_grant_staff_payroll_perm(perm_name text, profile_names text[]) RETURNS void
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

SELECT elykia_grant_staff_payroll_perm('ROLE_STAFF_VIEW',            ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN', 'SECRETARY']);
SELECT elykia_grant_staff_payroll_perm('ROLE_STAFF_MANAGE',          ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_STAFF_CONTRACT_DECIDE', ARRAY['ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_STAFF_SUSPEND',         ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_PAYROLL_SETTINGS',      ARRAY['ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_PAYROLL_PREPARE',       ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_PAYROLL_VALIDATE',      ARRAY['ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_PAYROLL_PAY',           ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_PAYROLL_AUDIT',         ARRAY['ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_staff_payroll_perm('ROLE_STAFF_SELF_VIEW',       ARRAY['PROMOTER', 'CASHIER', 'SECRETARY', 'STOREKEEPER', 'RECOVERY_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);

DROP FUNCTION elykia_grant_staff_payroll_perm(text, text[]);
