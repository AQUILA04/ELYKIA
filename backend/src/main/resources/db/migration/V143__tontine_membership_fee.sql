-- G16 : droit d'entrée tontine par session et par source.
-- 0 = adhésion gratuite pour cette source. Distinct de la mise et du frais d'adhésion crédit.

ALTER TABLE public.tontine_session
    ADD COLUMN IF NOT EXISTS membership_fee_staff NUMERIC(19, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS membership_fee_customer_space NUMERIC(19, 2) NOT NULL DEFAULT 0;

ALTER TABLE public.tontine_session
    DROP CONSTRAINT IF EXISTS ck_tontine_session_membership_fee_staff,
    DROP CONSTRAINT IF EXISTS ck_tontine_session_membership_fee_customer;

ALTER TABLE public.tontine_session
    ADD CONSTRAINT ck_tontine_session_membership_fee_staff CHECK (membership_fee_staff >= 0),
    ADD CONSTRAINT ck_tontine_session_membership_fee_customer CHECK (membership_fee_customer_space >= 0);

ALTER TABLE public.tontine_member
    ADD COLUMN IF NOT EXISTS membership_fee_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS membership_fee_source VARCHAR(30);

ALTER TABLE public.tontine_member
    DROP CONSTRAINT IF EXISTS ck_tontine_member_membership_fee_amount;

ALTER TABLE public.tontine_member
    ADD CONSTRAINT ck_tontine_member_membership_fee_amount CHECK (membership_fee_amount >= 0);

ALTER TABLE public.tontine_membership_request
    ADD COLUMN IF NOT EXISTS membership_fee_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS membership_fee_status VARCHAR(30) NOT NULL DEFAULT 'NOT_REQUIRED';

ALTER TABLE public.tontine_membership_request
    DROP CONSTRAINT IF EXISTS chk_tontine_membership_req_status;

ALTER TABLE public.tontine_membership_request
    ADD CONSTRAINT chk_tontine_membership_req_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'EXPIRED'));

ALTER TABLE public.tontine_membership_request
    DROP CONSTRAINT IF EXISTS ck_tontine_membership_request_fee_amount;

ALTER TABLE public.tontine_membership_request
    ADD CONSTRAINT ck_tontine_membership_request_fee_amount CHECK (membership_fee_amount >= 0);

ALTER TABLE public.finance_day_sheet
    ADD COLUMN IF NOT EXISTS tontine_membership_fee_amount NUMERIC(19, 2) NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS public.tontine_membership_fee_payment (
    id                      BIGSERIAL PRIMARY KEY,
    agency_id               BIGINT,
    membership_request_id   BIGINT,
    tontine_member_id       BIGINT,
    client_id               BIGINT NOT NULL,
    tontine_session_id      BIGINT NOT NULL,
    amount                  NUMERIC(19, 2) NOT NULL,
    source                  VARCHAR(30) NOT NULL,
    channel                 VARCHAR(20) NOT NULL,
    status                  VARCHAR(30) NOT NULL,
    commercial_username     VARCHAR(120),
    mobile_money_phone      VARCHAR(30),
    mobile_money_reference  VARCHAR(80),
    paygate_payment_id      VARCHAR(80),
    merchant_reference      VARCHAR(80),
    network                 VARCHAR(20),
    collected_at            TIMESTAMP,
    collected_by            VARCHAR(120),
    settlement_note         VARCHAR(500),
    settled_at              TIMESTAMP,
    settled_by              VARCHAR(120),
    cash_recorded           BOOLEAN NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMP NOT NULL,
    CONSTRAINT ck_tontine_membership_fee_payment_amount CHECK (amount >= 0),
    CONSTRAINT fk_tontine_membership_fee_payment_request
        FOREIGN KEY (membership_request_id) REFERENCES public.tontine_membership_request (id),
    CONSTRAINT fk_tontine_membership_fee_payment_member
        FOREIGN KEY (tontine_member_id) REFERENCES public.tontine_member (id),
    CONSTRAINT fk_tontine_membership_fee_payment_session
        FOREIGN KEY (tontine_session_id) REFERENCES public.tontine_session (id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_membership_fee_paygate
    ON public.tontine_membership_fee_payment (paygate_payment_id)
    WHERE paygate_payment_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_membership_fee_merchant
    ON public.tontine_membership_fee_payment (merchant_reference)
    WHERE merchant_reference IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_membership_fee_request_open
    ON public.tontine_membership_fee_payment (membership_request_id)
    WHERE membership_request_id IS NOT NULL
      AND status IN ('DUE', 'DECLARED', 'IN_PROGRESS', 'COLLECTED', 'REFUND_DUE');

CREATE INDEX IF NOT EXISTS idx_tontine_membership_fee_payment_status
    ON public.tontine_membership_fee_payment (status, created_at);
