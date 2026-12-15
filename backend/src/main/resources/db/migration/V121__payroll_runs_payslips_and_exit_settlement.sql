-- ============================================================================
-- V121 — Module payroll : campagnes de paie, bulletins, lignes, paiements
--        multi-modes et solde de tout compte (Étape 4, Lot 4.3).
-- ============================================================================

-- 1. Campagne de paie mensuelle (1 par agence et par mois, NULLS NOT DISTINCT)
CREATE TABLE IF NOT EXISTS public.payroll_run (
    id                    BIGSERIAL PRIMARY KEY,
    reg_user_id           VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg              TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id           VARCHAR(50),
    date_mod              TIMESTAMP,
    visibility            VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    reference             VARCHAR(60)    NOT NULL,
    agency_id             BIGINT         REFERENCES public.agency(id),
    payroll_month         VARCHAR(7)     NOT NULL,
    period_start          DATE           NOT NULL,
    period_end            DATE           NOT NULL,
    status                VARCHAR(30)    NOT NULL DEFAULT 'PREPARED',
    staff_count           INTEGER        NOT NULL DEFAULT 0,
    total_gross           NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    total_deductions      NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    total_net             NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    total_paid            NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    prepared_by           VARCHAR(120)   NOT NULL,
    prepared_at           TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    validated_by          VARCHAR(120),
    validated_at          TIMESTAMP,
    closed_at             TIMESTAMP,
    notes                 VARCHAR(600),
    CONSTRAINT uq_payroll_run_reference UNIQUE (reference),
    CONSTRAINT uq_payroll_run_agency_month UNIQUE NULLS NOT DISTINCT (agency_id, payroll_month),
    CONSTRAINT chk_payroll_run_status CHECK (status IN ('DRAFT', 'PREPARED', 'VALIDATED', 'PARTIALLY_PAID', 'PAID', 'CLOSED')),
    CONSTRAINT chk_payroll_run_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_run_month ON public.payroll_run (payroll_month, status);

-- 2. Bulletins de paie individuels
CREATE TABLE IF NOT EXISTS public.payroll_payslip (
    id                      BIGSERIAL PRIMARY KEY,
    payroll_run_id          BIGINT         NOT NULL REFERENCES public.payroll_run(id) ON DELETE CASCADE,
    staff_member_id         BIGINT         NOT NULL REFERENCES public.staff_member(id),
    staff_contract_id       BIGINT         REFERENCES public.staff_contract(id),
    agency_id               BIGINT         REFERENCES public.agency(id),
    payroll_month           VARCHAR(7)     NOT NULL,
    matricule               VARCHAR(40)    NOT NULL,
    staff_full_name         VARCHAR(255)   NOT NULL,
    job_role_code           VARCHAR(40)    NOT NULL,
    authenticity_code       VARCHAR(40)    NOT NULL,
    base_salary_prorated    NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    variable_earnings       NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    bonuses                 NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    gross_total             NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    deductions_total        NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    carried_over_deductions NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    net_payable             NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    paid_amount             NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    payment_status          VARCHAR(30)    NOT NULL DEFAULT 'UNPAID',
    generated_at            TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_payroll_payslip_run_member UNIQUE (payroll_run_id, staff_member_id),
    CONSTRAINT uq_payroll_payslip_auth_code UNIQUE (authenticity_code),
    CONSTRAINT chk_payroll_payslip_net CHECK (net_payable >= 0),
    CONSTRAINT chk_payroll_payslip_pay_status CHECK (payment_status IN ('UNPAID', 'PARTIAL', 'PAID'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_payslip_member ON public.payroll_payslip (staff_member_id, payroll_month DESC);

-- 3. Lignes détaillées du bulletin
CREATE TABLE IF NOT EXISTS public.payroll_payslip_line (
    id                  BIGSERIAL PRIMARY KEY,
    payslip_id          BIGINT         NOT NULL REFERENCES public.payroll_payslip(id) ON DELETE CASCADE,
    line_type           VARCHAR(30)    NOT NULL,
    code                VARCHAR(50)    NOT NULL,
    label               VARCHAR(200)   NOT NULL,
    amount              NUMERIC(15, 2) NOT NULL,
    sort_order          INTEGER        NOT NULL DEFAULT 0,
    CONSTRAINT chk_payroll_payslip_line_type CHECK (line_type IN ('EARNING', 'DEDUCTION', 'INFO'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_payslip_line_parent ON public.payroll_payslip_line (payslip_id, sort_order);

-- 4. Paiements des salaires (multi-modes)
CREATE TABLE IF NOT EXISTS public.payroll_payment (
    id                    BIGSERIAL PRIMARY KEY,
    payslip_id            BIGINT         NOT NULL REFERENCES public.payroll_payslip(id) ON DELETE CASCADE,
    payroll_run_id        BIGINT         NOT NULL REFERENCES public.payroll_run(id) ON DELETE CASCADE,
    staff_member_id       BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id             BIGINT         REFERENCES public.agency(id),
    payment_mode          VARCHAR(30)    NOT NULL,
    amount                NUMERIC(15, 2) NOT NULL,
    external_reference    VARCHAR(120),
    treasury_movement_ref VARCHAR(120),
    paid_by               VARCHAR(120)   NOT NULL,
    paid_at               TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    notes                 VARCHAR(400),
    CONSTRAINT chk_payroll_payment_amount CHECK (amount > 0),
    CONSTRAINT chk_payroll_payment_mode CHECK (payment_mode IN ('CASH', 'MOBILE_MONEY', 'BANK_TRANSFER'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_payment_run ON public.payroll_payment (payroll_run_id);

-- 5. Solde de tout compte (sortie collaborateur, checklist 6 points)
CREATE TABLE IF NOT EXISTS public.staff_exit_settlement (
    id                           BIGSERIAL PRIMARY KEY,
    reg_user_id                  VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg                     TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id                  VARCHAR(50),
    date_mod                     TIMESTAMP,
    visibility                   VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    staff_member_id              BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id                    BIGINT         REFERENCES public.agency(id),
    exit_date                    DATE           NOT NULL,
    exit_reason                  VARCHAR(500)   NOT NULL,
    chk_contract_terminated      BOOLEAN        NOT NULL DEFAULT FALSE,
    chk_account_revoked          BOOLEAN        NOT NULL DEFAULT FALSE,
    chk_stock_returned           BOOLEAN        NOT NULL DEFAULT FALSE,
    chk_cash_gaps_cleared        BOOLEAN        NOT NULL DEFAULT FALSE,
    chk_credit_balance_refunded  BOOLEAN        NOT NULL DEFAULT FALSE,
    chk_loans_and_debts_settled  BOOLEAN        NOT NULL DEFAULT FALSE,
    prorated_salary              NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    unpaid_commissions           NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    credit_balance_refund        NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    exit_indemnity               NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    remaining_deductions         NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    net_exit_amount              NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    status                       VARCHAR(30)    NOT NULL DEFAULT 'DRAFT',
    validated_by                 VARCHAR(120),
    validated_at                 TIMESTAMP,
    paid_by                      VARCHAR(120),
    paid_at                      TIMESTAMP,
    CONSTRAINT chk_staff_exit_status CHECK (status IN ('DRAFT', 'VALIDATED', 'PAID', 'CANCELLED')),
    CONSTRAINT chk_staff_exit_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_staff_exit_member ON public.staff_exit_settlement (staff_member_id);
