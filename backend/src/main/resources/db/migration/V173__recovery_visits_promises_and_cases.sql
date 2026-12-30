-- Lot 1: CRM Recouvrement — Visites terrain, Promesses de paiement (PTP) & Dossiers / Escalades contentieux

CREATE TABLE IF NOT EXISTS public.recovery_field_visit (
    id BIGSERIAL PRIMARY KEY,
    sync_uid UUID NOT NULL UNIQUE,
    agency_id BIGINT,
    credit_id BIGINT NOT NULL REFERENCES public.credit(id),
    client_id BIGINT,
    recovery_manager_username VARCHAR(100) NOT NULL,
    commercial_username VARCHAR(100),
    visit_date DATE NOT NULL,
    channel VARCHAR(24) NOT NULL,
    outcome VARCHAR(32) NOT NULL,
    note TEXT,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    photo_object_key VARCHAR(255),
    date_reg TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reg_user_id VARCHAR(50) NOT NULL DEFAULT 'system',
    date_mod TIMESTAMP,
    mod_user_id VARCHAR(50),
    visibility VARCHAR(20) NOT NULL DEFAULT 'ENABLED'
);

CREATE INDEX IF NOT EXISTS idx_recovery_visit_agency_date
    ON public.recovery_field_visit (agency_id, visit_date DESC);
CREATE INDEX IF NOT EXISTS idx_recovery_visit_credit
    ON public.recovery_field_visit (credit_id, visit_date DESC);
CREATE INDEX IF NOT EXISTS idx_recovery_visit_rm
    ON public.recovery_field_visit (recovery_manager_username, visit_date DESC);

CREATE TABLE IF NOT EXISTS public.recovery_payment_promise (
    id BIGSERIAL PRIMARY KEY,
    sync_uid UUID NOT NULL UNIQUE,
    agency_id BIGINT,
    credit_id BIGINT NOT NULL REFERENCES public.credit(id),
    client_id BIGINT,
    visit_id BIGINT REFERENCES public.recovery_field_visit(id),
    recovery_manager_username VARCHAR(100) NOT NULL,
    commercial_username VARCHAR(100),
    client_name VARCHAR(255),
    credit_reference VARCHAR(100),
    promised_amount NUMERIC(15, 2) NOT NULL,
    due_date DATE NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    resolved_at TIMESTAMP,
    amount_realized NUMERIC(15, 2) NOT NULL DEFAULT 0,
    note TEXT,
    date_reg TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reg_user_id VARCHAR(50) NOT NULL DEFAULT 'system',
    date_mod TIMESTAMP,
    mod_user_id VARCHAR(50),
    visibility VARCHAR(20) NOT NULL DEFAULT 'ENABLED'
);

CREATE INDEX IF NOT EXISTS idx_recovery_promise_agency_due
    ON public.recovery_payment_promise (agency_id, status, due_date);
CREATE INDEX IF NOT EXISTS idx_recovery_promise_credit
    ON public.recovery_payment_promise (credit_id, status);
CREATE INDEX IF NOT EXISTS idx_recovery_promise_rm
    ON public.recovery_payment_promise (recovery_manager_username, status, due_date);

CREATE TABLE IF NOT EXISTS public.recovery_case_status (
    credit_id BIGINT PRIMARY KEY REFERENCES public.credit(id),
    agency_id BIGINT,
    client_id BIGINT,
    client_name VARCHAR(255),
    credit_reference VARCHAR(100),
    commercial_username VARCHAR(100),
    stage VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    assigned_rm_username VARCHAR(100),
    escalated_at TIMESTAMP,
    escalated_by VARCHAR(100),
    escalation_reason TEXT,
    manager_decision TEXT,
    manager_decided_by VARCHAR(100),
    manager_decided_at TIMESTAMP,
    date_reg TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reg_user_id VARCHAR(50) NOT NULL DEFAULT 'system',
    date_mod TIMESTAMP,
    mod_user_id VARCHAR(50),
    visibility VARCHAR(20) NOT NULL DEFAULT 'ENABLED'
);

CREATE INDEX IF NOT EXISTS idx_recovery_case_agency_stage
    ON public.recovery_case_status (agency_id, stage);
