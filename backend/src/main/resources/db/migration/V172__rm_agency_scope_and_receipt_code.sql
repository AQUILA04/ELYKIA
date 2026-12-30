-- Lot 0: Multi-agency isolation, receipt authenticity, cancellation metadata on RM operations,
-- and carnet discrepancy escalation metadata.

ALTER TABLE public.recovery_manager_operation
    ADD COLUMN IF NOT EXISTS agency_id BIGINT,
    ADD COLUMN IF NOT EXISTS receipt_number VARCHAR(40),
    ADD COLUMN IF NOT EXISTS authenticity_code VARCHAR(20),
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS cancelled_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS cancellation_reason TEXT,
    ADD COLUMN IF NOT EXISTS remittance_id BIGINT;

UPDATE public.recovery_manager_operation rmo
SET agency_id = c.agency_id
FROM public.credit c
WHERE rmo.credit_id = c.id
  AND rmo.agency_id IS NULL
  AND c.agency_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_rm_op_agency_date
    ON public.recovery_manager_operation (agency_id, operation_date);

CREATE INDEX IF NOT EXISTS idx_rm_op_remittance
    ON public.recovery_manager_operation (remittance_id);

CREATE UNIQUE INDEX IF NOT EXISTS ux_rm_op_authenticity_code
    ON public.recovery_manager_operation (authenticity_code)
    WHERE authenticity_code IS NOT NULL;

ALTER TABLE public.recovery_field_day_plan
    ADD COLUMN IF NOT EXISTS agency_id BIGINT;

UPDATE public.recovery_field_day_plan p
SET agency_id = u.current_agency_id
FROM public.uacc u
WHERE p.recovery_manager_username = u.accuser
  AND p.agency_id IS NULL
  AND u.current_agency_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_rm_plan_agency_date
    ON public.recovery_field_day_plan (agency_id, plan_date);

ALTER TABLE public.carnet_ecart_decision
    ADD COLUMN IF NOT EXISTS escalated BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS escalated_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS escalated_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS escalation_note VARCHAR(1000);

CREATE INDEX IF NOT EXISTS idx_carnet_ecart_decision_escalated
    ON public.carnet_ecart_decision (escalated, status);
