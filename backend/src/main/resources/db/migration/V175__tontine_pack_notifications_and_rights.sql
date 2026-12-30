-- V2-K7 : notifications packs / prise en charge, rappel de cotisation, habilitation commerciale (Q-12).
ALTER TABLE public.app_notification DROP CONSTRAINT IF EXISTS app_notification_type_check;
ALTER TABLE public.app_notification ADD CONSTRAINT app_notification_type_check
    CHECK (type IN ('PAYMENT_DECLARATION', 'CUSTOMER_ORDER', 'TONTINE_CATCHUP', 'TONTINE_PAYMENT_DECLARATION',
                    'CARNET_ECART', 'STAFF_ALERT', 'TONTINE_ENROLMENT', 'TONTINE_PACK'));

ALTER TABLE public.customer_notification DROP CONSTRAINT IF EXISTS customer_notification_type_check;
ALTER TABLE public.customer_notification ADD CONSTRAINT customer_notification_type_check
    CHECK (type IN ('REGISTRATION_ACTIVATED', 'REGISTRATION_REJECTED', 'CREDIT_PAYMENT_VALIDATED',
                    'CREDIT_PAYMENT_REJECTED', 'TONTINE_PAYMENT_VALIDATED', 'TONTINE_PAYMENT_REJECTED',
                    'ORDER_STATUS_CHANGED', 'TONTINE_CONTRIBUTION_REMINDER'));

-- Créée sans attribution : aucun commercial n'est habilité tant que la liste n'est pas fournie.
INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_TONTINE_MEMBERSHIP_VALIDATE', 'ROLE_TONTINE_MEMBERSHIP_VALIDATE'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_TONTINE_MEMBERSHIP_VALIDATE');
