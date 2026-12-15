-- ============================================================================
-- V118 — Module payroll : barèmes de commissions, règles, surcharges contrat
--        et historique (Étape 4, Lot 4.2).
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.payroll_role_scale (
    id              BIGSERIAL PRIMARY KEY,
    reg_user_id     VARCHAR(50)  NOT NULL DEFAULT 'System',
    date_reg        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id     VARCHAR(50),
    date_mod        TIMESTAMP,
    visibility      VARCHAR(30)  NOT NULL DEFAULT 'ENABLED',
    code            VARCHAR(60)  NOT NULL,
    name            VARCHAR(160) NOT NULL,
    job_role_code   VARCHAR(40)  NOT NULL REFERENCES public.staff_job_role_ref(code),
    agency_id       BIGINT       REFERENCES public.agency(id),
    version_number  INTEGER      NOT NULL DEFAULT 1,
    effective_from  DATE         NOT NULL,
    effective_to    DATE,
    status          VARCHAR(30)  NOT NULL DEFAULT 'DRAFT',
    notes           VARCHAR(500),
    CONSTRAINT uq_payroll_role_scale_code UNIQUE (code),
    CONSTRAINT chk_payroll_scale_dates CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CONSTRAINT chk_payroll_scale_status CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    CONSTRAINT chk_payroll_scale_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_role_scale_lookup
    ON public.payroll_role_scale (job_role_code, agency_id, status, effective_from);

CREATE TABLE IF NOT EXISTS public.payroll_scale_rule (
    id              BIGSERIAL PRIMARY KEY,
    scale_id        BIGINT         NOT NULL REFERENCES public.payroll_role_scale(id) ON DELETE CASCADE,
    activity_type   VARCHAR(40)    NOT NULL,
    calc_mode       VARCHAR(30)    NOT NULL DEFAULT 'PERCENTAGE',
    rate_percent    NUMERIC(8, 4)  NOT NULL DEFAULT 0.0000,
    flat_amount     NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    min_threshold   NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    max_cap         NUMERIC(15, 2),
    tier_json       TEXT,
    active          BOOLEAN        NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_payroll_rule_activity CHECK (
        activity_type IN ('CREDIT_RECOVERY', 'TONTINE_COLLECTION', 'CASH_SALE', 'CREDIT_SALE', 'FIXED_BONUS')
    ),
    CONSTRAINT chk_payroll_rule_mode CHECK (calc_mode IN ('PERCENTAGE', 'FLAT_PER_OP', 'TIERED')),
    CONSTRAINT chk_payroll_rule_rate CHECK (rate_percent >= 0 AND rate_percent <= 100),
    CONSTRAINT chk_payroll_rule_flat CHECK (flat_amount >= 0)
);

CREATE INDEX IF NOT EXISTS idx_payroll_scale_rule_scale ON public.payroll_scale_rule (scale_id);

CREATE TABLE IF NOT EXISTS public.payroll_contract_rate_override (
    id                  BIGSERIAL PRIMARY KEY,
    reg_user_id         VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg            TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id         VARCHAR(50),
    date_mod            TIMESTAMP,
    visibility          VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    staff_contract_id   BIGINT         NOT NULL REFERENCES public.staff_contract(id) ON DELETE CASCADE,
    activity_type       VARCHAR(40)    NOT NULL,
    override_rate       NUMERIC(8, 4),
    override_flat       NUMERIC(15, 2),
    effective_from      DATE           NOT NULL,
    effective_to        DATE,
    reason              VARCHAR(400),
    CONSTRAINT chk_payroll_override_activity CHECK (
        activity_type IN ('CREDIT_RECOVERY', 'TONTINE_COLLECTION', 'CASH_SALE', 'CREDIT_SALE', 'FIXED_BONUS')
    ),
    CONSTRAINT chk_payroll_override_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_override_contract ON public.payroll_contract_rate_override (staff_contract_id, activity_type);

CREATE TABLE IF NOT EXISTS public.payroll_scale_history (
    id              BIGSERIAL PRIMARY KEY,
    scale_id        BIGINT       NOT NULL REFERENCES public.payroll_role_scale(id) ON DELETE CASCADE,
    action          VARCHAR(40)  NOT NULL,
    summary         VARCHAR(500),
    performed_by    VARCHAR(120) NOT NULL,
    occurred_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_payroll_scale_history_scale ON public.payroll_scale_history (scale_id, occurred_at DESC);
