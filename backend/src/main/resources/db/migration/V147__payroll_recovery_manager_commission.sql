-- V2-P2 : commission du chef de recouvrement, et un seul taux par activité dans un barème.
ALTER TABLE public.payroll_scale_rule DROP CONSTRAINT IF EXISTS chk_payroll_rule_activity;
ALTER TABLE public.payroll_scale_rule ADD CONSTRAINT chk_payroll_rule_activity CHECK (
    activity_type IN ('CREDIT_RECOVERY', 'TONTINE_COLLECTION', 'CASH_SALE', 'CREDIT_SALE', 'FIXED_BONUS', 'RM_LATE_RECOVERY'));
ALTER TABLE public.payroll_contract_rate_override DROP CONSTRAINT IF EXISTS chk_payroll_override_activity;
ALTER TABLE public.payroll_contract_rate_override ADD CONSTRAINT chk_payroll_override_activity CHECK (
    activity_type IN ('CREDIT_RECOVERY', 'TONTINE_COLLECTION', 'CASH_SALE', 'CREDIT_SALE', 'FIXED_BONUS', 'RM_LATE_RECOVERY'));

-- Doublons : la règle la plus ancienne reste, les lignes de gain s'y rattachent.
UPDATE public.payroll_daily_earning_line l
SET scale_rule_id = d.kept
FROM (SELECT id, MIN(id) OVER (PARTITION BY scale_id, activity_type) AS kept FROM public.payroll_scale_rule) d
WHERE l.scale_rule_id = d.id AND d.id <> d.kept;

DELETE FROM public.payroll_scale_rule r
USING public.payroll_scale_rule k
WHERE r.scale_id = k.scale_id AND r.activity_type = k.activity_type AND r.id > k.id;

ALTER TABLE public.payroll_scale_rule
    ADD CONSTRAINT uq_payroll_scale_rule_activity UNIQUE (scale_id, activity_type);
