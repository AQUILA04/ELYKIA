-- ============================================================================
-- V119 — Module payroll : gains quotidiens (PROVISIONAL/FROZEN), lignes,
--        ajustements négatifs/positifs (RG-22) et contestations (RG-31).
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.payroll_daily_earning (
    id                   BIGSERIAL PRIMARY KEY,
    staff_member_id      BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id            BIGINT         REFERENCES public.agency(id),
    business_date        DATE           NOT NULL,
    commercial_username  VARCHAR(60),
    gross_variable       NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    adjustments_total    NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    net_variable         NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    status               VARCHAR(30)    NOT NULL DEFAULT 'PROVISIONAL',
    frozen_at            TIMESTAMP,
    payroll_run_id       BIGINT,
    calculated_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_payroll_daily_earning_member_date UNIQUE (staff_member_id, business_date),
    CONSTRAINT chk_payroll_daily_earning_status CHECK (status IN ('PROVISIONAL', 'FROZEN'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_daily_earning_agency_date
    ON public.payroll_daily_earning (agency_id, business_date);
CREATE INDEX IF NOT EXISTS idx_payroll_daily_earning_member_period
    ON public.payroll_daily_earning (staff_member_id, business_date);

CREATE TABLE IF NOT EXISTS public.payroll_daily_earning_line (
    id                  BIGSERIAL PRIMARY KEY,
    daily_earning_id    BIGINT         NOT NULL REFERENCES public.payroll_daily_earning(id) ON DELETE CASCADE,
    activity_type       VARCHAR(40)    NOT NULL,
    source_reference    VARCHAR(120),
    base_amount         NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    applied_rate        NUMERIC(8, 4)  NOT NULL DEFAULT 0.0000,
    earned_amount       NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    scale_rule_id       BIGINT         REFERENCES public.payroll_scale_rule(id)
);

CREATE INDEX IF NOT EXISTS idx_payroll_daily_earning_line_parent
    ON public.payroll_daily_earning_line (daily_earning_id);

CREATE TABLE IF NOT EXISTS public.payroll_earning_adjustment (
    id                  BIGSERIAL PRIMARY KEY,
    staff_member_id     BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id           BIGINT         REFERENCES public.agency(id),
    target_date         DATE           NOT NULL,
    amount              NUMERIC(15, 2) NOT NULL,
    reason              VARCHAR(500)   NOT NULL,
    source_reference    VARCHAR(120),
    applied_in_run_id   BIGINT,
    created_by          VARCHAR(120)   NOT NULL,
    created_at          TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_payroll_earning_adjustment_member
    ON public.payroll_earning_adjustment (staff_member_id, target_date);

CREATE TABLE IF NOT EXISTS public.payroll_earning_dispute (
    id                  BIGSERIAL PRIMARY KEY,
    daily_earning_id    BIGINT         NOT NULL REFERENCES public.payroll_daily_earning(id) ON DELETE CASCADE,
    staff_member_id     BIGINT         NOT NULL REFERENCES public.staff_member(id),
    reason              VARCHAR(600)   NOT NULL,
    expected_amount     NUMERIC(15, 2),
    status              VARCHAR(30)    NOT NULL DEFAULT 'OPEN',
    resolution_note     VARCHAR(500),
    resolved_by         VARCHAR(120),
    resolved_at         TIMESTAMP,
    created_at          TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_payroll_dispute_status CHECK (status IN ('OPEN', 'APPROVED', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_dispute_member_status
    ON public.payroll_earning_dispute (staff_member_id, status);
