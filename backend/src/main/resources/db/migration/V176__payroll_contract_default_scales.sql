-- Barèmes par défaut tirés des contrats du commercial et du chef de recouvrement.

ALTER TABLE public.payroll_role_scale
    ADD COLUMN IF NOT EXISTS late_grace_days INTEGER;
ALTER TABLE public.payroll_role_scale DROP CONSTRAINT IF EXISTS chk_payroll_scale_grace;
ALTER TABLE public.payroll_role_scale ADD CONSTRAINT chk_payroll_scale_grace CHECK (late_grace_days >= 0);

-- Carnet vendu à un client à crédit : commercial et jour figés à la vente, sans reprise de l'existant.
ALTER TABLE public.client_adhesion
    ADD COLUMN IF NOT EXISTS booklet_commercial_username VARCHAR(120),
    ADD COLUMN IF NOT EXISTS booklet_sold_on DATE,
    ADD COLUMN IF NOT EXISTS booklet_cash_key VARCHAR(200);
CREATE INDEX IF NOT EXISTS idx_client_adhesion_booklet
    ON public.client_adhesion (booklet_sold_on) WHERE booklet_sold_on IS NOT NULL;

ALTER TABLE public.payroll_scale_rule DROP CONSTRAINT IF EXISTS chk_payroll_rule_activity;
ALTER TABLE public.payroll_scale_rule ADD CONSTRAINT chk_payroll_rule_activity CHECK (
    activity_type IN ('CREDIT_RECOVERY', 'TONTINE_COLLECTION', 'CASH_SALE', 'CREDIT_SALE', 'FIXED_BONUS',
                      'RM_LATE_RECOVERY', 'RM_SHARED_RECOVERY', 'TONTINE_ONLINE', 'MEMBERSHIP_FEE'));
ALTER TABLE public.payroll_contract_rate_override DROP CONSTRAINT IF EXISTS chk_payroll_override_activity;
ALTER TABLE public.payroll_contract_rate_override ADD CONSTRAINT chk_payroll_override_activity CHECK (
    activity_type IN ('CREDIT_RECOVERY', 'TONTINE_COLLECTION', 'CASH_SALE', 'CREDIT_SALE', 'FIXED_BONUS',
                      'RM_LATE_RECOVERY', 'RM_SHARED_RECOVERY', 'TONTINE_ONLINE', 'MEMBERSHIP_FEE'));

-- Un barème global déjà actif pour le poste est un choix de l'entreprise : il n'est pas remplacé.
WITH created AS (
    INSERT INTO public.payroll_role_scale
        (code, name, job_role_code, effective_from, status, late_grace_days, notes)
    SELECT v.code, v.name, v.job_role_code, CURRENT_DATE, 'ACTIVE', 10, v.notes
    FROM (VALUES
        ('CONTRAT-COMMERCIAL', 'Contrat commercial', 'COMMERCIAL',
         'Barème par défaut du contrat en vigueur. Aucune commission sur un crédit échu de plus de 10 jours.'),
        ('CONTRAT-CHEF-RECOUV', 'Contrat chef de recouvrement', 'CHEF_RECOUVREMENT',
         'Barème par défaut du contrat en vigueur. Part du chef sur ses propres encaissements.')
    ) AS v(code, name, job_role_code, notes)
    WHERE NOT EXISTS (
        SELECT 1 FROM public.payroll_role_scale s
        WHERE s.job_role_code = v.job_role_code AND s.agency_id IS NULL AND s.status = 'ACTIVE'
          AND s.visibility <> 'DELETED' AND (s.effective_to IS NULL OR s.effective_to >= CURRENT_DATE))
    ON CONFLICT (code) DO NOTHING
    RETURNING id, code, job_role_code
), rules AS (
    INSERT INTO public.payroll_scale_rule (scale_id, activity_type, calc_mode, rate_percent, flat_amount)
    SELECT c.id, r.activity_type, r.calc_mode, r.rate_percent, r.flat_amount
    FROM created c
    JOIN (VALUES
        ('COMMERCIAL',        'CREDIT_SALE',        'PERCENTAGE',   0.50,  0),
        ('COMMERCIAL',        'CREDIT_RECOVERY',    'PERCENTAGE',   2.00,  0),
        ('COMMERCIAL',        'RM_SHARED_RECOVERY', 'PERCENTAGE',   0.25,  0),
        ('COMMERCIAL',        'TONTINE_COLLECTION', 'PERCENTAGE',   1.00,  0),
        ('COMMERCIAL',        'TONTINE_ONLINE',     'PERCENTAGE',   0.50,  0),
        ('COMMERCIAL',        'MEMBERSHIP_FEE',     'FLAT_PER_OP',  0.00, 50),
        ('CHEF_RECOUVREMENT', 'CREDIT_RECOVERY',    'PERCENTAGE',   0.25,  0),
        ('CHEF_RECOUVREMENT', 'RM_LATE_RECOVERY',   'PERCENTAGE',   0.25,  0)
    ) AS r(job_role_code, activity_type, calc_mode, rate_percent, flat_amount)
      ON r.job_role_code = c.job_role_code
)
INSERT INTO public.payroll_scale_history (scale_id, action, summary, performed_by)
SELECT id, 'CREATED', 'Barème par défaut du contrat ' || code, 'System' FROM created;
