-- CH-05 A : une opération synchronisée après un renouvellement local refusé est acceptée,
-- le client reste dormant, et le gestionnaire voit l'anomalie.

CREATE TABLE IF NOT EXISTS public.client_renewal_anomaly (
    id BIGSERIAL PRIMARY KEY,
    client_id BIGINT NOT NULL REFERENCES public.client(id),
    local_renewal_attempt_id VARCHAR(64) NOT NULL,
    recorded_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    client_status VARCHAR(20)
);

CREATE INDEX IF NOT EXISTS idx_client_renewal_anomaly_client
    ON public.client_renewal_anomaly (client_id, recorded_at DESC);
