-- V2-P1 : part en attente de versement et part déjà payée de chaque ligne de commission.
ALTER TABLE public.payroll_daily_earning_line
    ADD COLUMN IF NOT EXISTS pending_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS paid_amount    NUMERIC(15, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS correction     BOOLEAN        NOT NULL DEFAULT FALSE;

-- Les lignes déjà prises dans une campagne validée sont payées : elles ne le seront pas une seconde fois.
UPDATE public.payroll_daily_earning_line l
SET paid_amount = l.earned_amount
FROM public.payroll_daily_earning e
WHERE e.id = l.daily_earning_id
  AND e.payroll_run_id IS NOT NULL;
