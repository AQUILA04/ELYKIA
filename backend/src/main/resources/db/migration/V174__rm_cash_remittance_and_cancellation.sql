-- Lot 2: Bordereaux de remise caisse Chef de recouvrement & demandes d'annulation encadrées

CREATE TABLE IF NOT EXISTS public.recovery_manager_remittance (
    id BIGSERIAL PRIMARY KEY,
    agency_id BIGINT,
    reference VARCHAR(50) NOT NULL UNIQUE,
    authenticity_code VARCHAR(20) NOT NULL UNIQUE,
    recovery_manager_username VARCHAR(100) NOT NULL,
    business_date DATE NOT NULL,
    operations_count INTEGER NOT NULL DEFAULT 0,
    expected_amount NUMERIC(15, 2) NOT NULL,
    declared_amount NUMERIC(15, 2) NOT NULL,
    received_amount NUMERIC(15, 2),
    gap_amount NUMERIC(15, 2),
    ticketing_json TEXT,
    commercial_breakdown_json TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',
    received_by VARCHAR(100),
    received_at TIMESTAMP,
    rejection_reason TEXT,
    note TEXT,
    date_reg TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reg_user_id VARCHAR(50) NOT NULL DEFAULT 'system',
    date_mod TIMESTAMP,
    mod_user_id VARCHAR(50),
    visibility VARCHAR(20) NOT NULL DEFAULT 'ENABLED'
);

CREATE INDEX IF NOT EXISTS idx_rm_remittance_agency_status
    ON public.recovery_manager_remittance (agency_id, status, business_date DESC);
CREATE INDEX IF NOT EXISTS idx_rm_remittance_rm
    ON public.recovery_manager_remittance (recovery_manager_username, business_date DESC);

CREATE TABLE IF NOT EXISTS public.recovery_operation_cancel_request (
    id BIGSERIAL PRIMARY KEY,
    agency_id BIGINT,
    operation_id BIGINT NOT NULL REFERENCES public.recovery_manager_operation(id),
    credit_id BIGINT NOT NULL,
    credit_reference VARCHAR(100),
    client_name VARCHAR(255),
    amount_collected NUMERIC(15, 2) NOT NULL,
    requested_by VARCHAR(100) NOT NULL,
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reason TEXT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    decided_by VARCHAR(100),
    decided_at TIMESTAMP,
    decision_note TEXT,
    date_reg TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reg_user_id VARCHAR(50) NOT NULL DEFAULT 'system',
    date_mod TIMESTAMP,
    mod_user_id VARCHAR(50),
    visibility VARCHAR(20) NOT NULL DEFAULT 'ENABLED'
);

CREATE INDEX IF NOT EXISTS idx_rm_cancel_req_agency_status
    ON public.recovery_operation_cancel_request (agency_id, status, requested_at DESC);
CREATE INDEX IF NOT EXISTS idx_rm_cancel_req_operation
    ON public.recovery_operation_cancel_request (operation_id);
