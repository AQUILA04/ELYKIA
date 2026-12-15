-- ============================================================================
-- V120 — Module payroll : avances sur salaire, prêts personnel + échéancier,
--        retenues ordonnées et compatibilité DebtSettlementMode SALARY_DEDUCTION.
-- ============================================================================

-- 1. Avances sur salaire
CREATE TABLE IF NOT EXISTS public.payroll_salary_advance (
    id                  BIGSERIAL PRIMARY KEY,
    reg_user_id         VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg            TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id         VARCHAR(50),
    date_mod            TIMESTAMP,
    visibility          VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    staff_member_id     BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id           BIGINT         REFERENCES public.agency(id),
    payroll_month       VARCHAR(7)     NOT NULL,
    amount              NUMERIC(15, 2) NOT NULL,
    reason              VARCHAR(400),
    status              VARCHAR(30)    NOT NULL DEFAULT 'REQUESTED',
    requested_by        VARCHAR(120)   NOT NULL,
    decided_by          VARCHAR(120),
    decided_at          TIMESTAMP,
    disbursed_at        TIMESTAMP,
    deducted_in_run_id  BIGINT,
    CONSTRAINT chk_payroll_advance_amount CHECK (amount > 0),
    CONSTRAINT chk_payroll_advance_status CHECK (status IN ('REQUESTED', 'APPROVED', 'DISBURSED', 'DEDUCTED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT chk_payroll_advance_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_advance_member_month
    ON public.payroll_salary_advance (staff_member_id, payroll_month, status);

-- 2. Prêts personnel
CREATE TABLE IF NOT EXISTS public.payroll_staff_loan (
    id                    BIGSERIAL PRIMARY KEY,
    reg_user_id           VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg              TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id           VARCHAR(50),
    date_mod              TIMESTAMP,
    visibility            VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    staff_member_id       BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id             BIGINT         REFERENCES public.agency(id),
    principal_amount      NUMERIC(15, 2) NOT NULL,
    installments_count    INTEGER        NOT NULL,
    remaining_amount      NUMERIC(15, 2) NOT NULL,
    first_repayment_month VARCHAR(7)     NOT NULL,
    reason                VARCHAR(400),
    status                VARCHAR(30)    NOT NULL DEFAULT 'ACTIVE',
    approved_by           VARCHAR(120),
    approved_at           TIMESTAMP,
    CONSTRAINT chk_payroll_loan_amount CHECK (principal_amount > 0 AND installments_count > 0),
    CONSTRAINT chk_payroll_loan_status CHECK (status IN ('DRAFT', 'ACTIVE', 'REPAID', 'CANCELLED')),
    CONSTRAINT chk_payroll_loan_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_loan_member ON public.payroll_staff_loan (staff_member_id, status);

CREATE TABLE IF NOT EXISTS public.payroll_staff_loan_installment (
    id                  BIGSERIAL PRIMARY KEY,
    loan_id             BIGINT         NOT NULL REFERENCES public.payroll_staff_loan(id) ON DELETE CASCADE,
    installment_number  INTEGER        NOT NULL,
    due_month           VARCHAR(7)     NOT NULL,
    amount              NUMERIC(15, 2) NOT NULL,
    status              VARCHAR(30)    NOT NULL DEFAULT 'PENDING',
    deducted_in_run_id  BIGINT,
    CONSTRAINT uq_payroll_loan_installment UNIQUE (loan_id, installment_number),
    CONSTRAINT chk_payroll_loan_inst_status CHECK (status IN ('PENDING', 'DEDUCTED', 'DEFERRED', 'WAIVED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_loan_inst_month ON public.payroll_staff_loan_installment (due_month, status);

-- 3. Autres retenues sur salaire (dettes commerciales, écarts, sanctions, divers)
CREATE TABLE IF NOT EXISTS public.payroll_deduction_item (
    id                  BIGSERIAL PRIMARY KEY,
    reg_user_id         VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg            TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id         VARCHAR(50),
    date_mod            TIMESTAMP,
    visibility          VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    staff_member_id     BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id           BIGINT         REFERENCES public.agency(id),
    payroll_month       VARCHAR(7)     NOT NULL,
    deduction_type      VARCHAR(40)    NOT NULL,
    priority_order      INTEGER        NOT NULL DEFAULT 30,
    label               VARCHAR(200)   NOT NULL,
    amount              NUMERIC(15, 2) NOT NULL,
    applied_amount      NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    carried_over_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    debt_document_id    BIGINT,
    status              VARCHAR(30)    NOT NULL DEFAULT 'PENDING',
    applied_in_run_id   BIGINT,
    CONSTRAINT chk_payroll_deduction_amount CHECK (amount > 0),
    CONSTRAINT chk_payroll_deduction_type CHECK (
        deduction_type IN ('SALARY_ADVANCE', 'STAFF_LOAN', 'COMMERCIAL_DEBT', 'CASH_GAP', 'SANCTION', 'OTHER')
    ),
    CONSTRAINT chk_payroll_deduction_status CHECK (status IN ('PENDING', 'APPLIED', 'PARTIAL_CARRY_OVER', 'CANCELLED')),
    CONSTRAINT chk_payroll_deduction_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_payroll_deduction_member_month
    ON public.payroll_deduction_item (staff_member_id, payroll_month, status);
