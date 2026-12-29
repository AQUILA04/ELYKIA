-- ============================================================================
-- V144 — G5 : statuts de contrat d'échéance, alertes de pièce, notifications.
-- V143 est réservé à la PR G16 encore ouverte vers migration-develop.
-- ============================================================================

ALTER TABLE public.staff_contract
    DROP CONSTRAINT IF EXISTS chk_staff_contract_status;

ALTER TABLE public.staff_contract
    ADD CONSTRAINT chk_staff_contract_status CHECK (status IN (
        'DRAFT', 'PENDING_VALIDATION', 'ACTIVE', 'EXPIRING_SOON', 'SUSPENDED',
        'EXPIRED', 'EXPIRED_NO_DECISION', 'TERMINATED', 'RENEWED'
    ));

ALTER TABLE public.staff_contract
    DROP CONSTRAINT IF EXISTS excl_staff_contract_active_no_overlap;

ALTER TABLE public.staff_contract
    ADD CONSTRAINT excl_staff_contract_active_no_overlap
    EXCLUDE USING gist (
        staff_member_id WITH =,
        daterange(start_date, COALESCE(end_date, 'infinity'::date), '[]') WITH &&
    ) WHERE (status IN ('ACTIVE', 'EXPIRING_SOON', 'SUSPENDED') AND visibility = 'ENABLED');

ALTER TABLE public.staff_alert_log
    ALTER COLUMN staff_contract_id DROP NOT NULL;

ALTER TABLE public.staff_alert_log
    ADD COLUMN IF NOT EXISTS staff_document_id BIGINT REFERENCES public.staff_document(id) ON DELETE CASCADE;

ALTER TABLE public.staff_alert_log
    DROP CONSTRAINT IF EXISTS uq_staff_alert_log_idempotent;

ALTER TABLE public.staff_alert_log
    DROP CONSTRAINT IF EXISTS chk_staff_alert_type;

ALTER TABLE public.staff_alert_log
    ADD CONSTRAINT chk_staff_alert_type CHECK (alert_type IN (
        'CONTRACT_EXPIRY', 'PROBATION_END', 'DOCUMENT_EXPIRY', 'EXPIRED_NO_DECISION'
    ));

ALTER TABLE public.staff_alert_log
    DROP CONSTRAINT IF EXISTS chk_staff_alert_subject;

ALTER TABLE public.staff_alert_log
    ADD CONSTRAINT chk_staff_alert_subject CHECK (
        (staff_contract_id IS NOT NULL AND staff_document_id IS NULL)
        OR (staff_contract_id IS NULL AND staff_document_id IS NOT NULL)
    );

CREATE UNIQUE INDEX IF NOT EXISTS uq_staff_alert_log_contract
    ON public.staff_alert_log (staff_contract_id, alert_type, threshold_days)
    WHERE staff_contract_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_staff_alert_log_document
    ON public.staff_alert_log (staff_document_id, alert_type, threshold_days)
    WHERE staff_document_id IS NOT NULL;

ALTER TABLE public.app_notification
    DROP CONSTRAINT IF EXISTS app_notification_type_check;

ALTER TABLE public.app_notification
    ADD CONSTRAINT app_notification_type_check
        CHECK (type IN (
            'PAYMENT_DECLARATION',
            'CUSTOMER_ORDER',
            'TONTINE_CATCHUP',
            'TONTINE_PAYMENT_DECLARATION',
            'CARNET_ECART',
            'STAFF_ALERT'
        ));
