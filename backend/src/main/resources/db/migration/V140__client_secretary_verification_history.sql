-- G8 / E41 : historique dédié de la vérification secrétaire.
-- client_status_history reste l'historique d'activation ; il ne remplace pas cette trace.

CREATE TABLE IF NOT EXISTS public.client_secretary_verification_history (
    id BIGSERIAL PRIMARY KEY,
    client_id BIGINT NOT NULL REFERENCES public.client(id),
    actor VARCHAR(100) NOT NULL,
    changed_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    previous_status VARCHAR(20) NOT NULL,
    new_status VARCHAR(20) NOT NULL,
    reason VARCHAR(500),
    CONSTRAINT client_secretary_verification_history_previous_check CHECK (
        previous_status IN ('NOT_REQUIRED', 'PENDING', 'VERIFIED', 'REJECTED')
    ),
    CONSTRAINT client_secretary_verification_history_new_check CHECK (
        new_status IN ('NOT_REQUIRED', 'PENDING', 'VERIFIED', 'REJECTED')
    )
);

CREATE INDEX IF NOT EXISTS idx_client_secretary_verification_history_client
    ON public.client_secretary_verification_history (client_id, changed_at DESC);
