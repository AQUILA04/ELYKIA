-- Validation des clients 2027 (Lot 1.1) : listes de référence paramétrables (RG-03),
-- types de pièces d'identité (Q-02) et journal idempotent de bascule annuelle (RG-16, RG-17).

CREATE TABLE IF NOT EXISTS public.client_validation_config (
    id BIGINT PRIMARY KEY,
    min_age INTEGER NOT NULL DEFAULT 18,
    contact_person_required BOOLEAN NOT NULL DEFAULT FALSE,
    id_card_photo_required BOOLEAN NOT NULL DEFAULT TRUE,
    strict_validation_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    allowed_phone_prefixes TEXT NOT NULL DEFAULT '70,71,72,78,79,90,91,92,93,96,97,98,99',
    forbidden_generic_phones TEXT NOT NULL DEFAULT '96666666,92190477,92942691,92654127',
    forbidden_generic_card_ids TEXT NOT NULL DEFAULT '215723491254,213545654333333341',
    active_cycle_year INTEGER NOT NULL DEFAULT 2027,
    updated_at TIMESTAMP(6) WITHOUT TIME ZONE,
    updated_by VARCHAR(100)
);

INSERT INTO public.client_validation_config (
    id, min_age, contact_person_required, id_card_photo_required, strict_validation_enabled,
    allowed_phone_prefixes, forbidden_generic_phones, forbidden_generic_card_ids,
    active_cycle_year, updated_at, updated_by
)
VALUES (
    1, 18, FALSE, TRUE, TRUE,
    '70,71,72,78,79,90,91,92,93,96,97,98,99',
    '96666666,92190477,92942691,92654127',
    '215723491254,213545654333333341',
    2027, NOW(), 'System'
)
ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.client_id_card_type (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    label VARCHAR(120) NOT NULL,
    regex_pattern VARCHAR(255) NOT NULL DEFAULT '^[A-Za-z0-9\\-\\/ ]{6,26}$',
    min_length INTEGER NOT NULL DEFAULT 6,
    max_length INTEGER NOT NULL DEFAULT 26,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO public.client_id_card_type (code, label, regex_pattern, min_length, max_length, active) VALUES
    ('CNI', 'Carte Nationale d''Identité (CNI)', '^[A-Za-z0-9\\-\\/ ]{6,26}$', 6, 26, TRUE),
    ('CARTE_ELECTEUR', 'Carte d''électeur', '^[A-Za-z0-9\\-\\/ ]{6,26}$', 6, 26, TRUE),
    ('PASSEPORT', 'Passeport', '^[A-Za-z0-9\\-\\/ ]{6,20}$', 6, 20, TRUE),
    ('PERMIS_CONDUIRE', 'Permis de conduire', '^[A-Za-z0-9\\-\\/ ]{6,26}$', 6, 26, TRUE),
    ('ATTESTATION_IDENTITE', 'Attestation d''identité', '^[A-Za-z0-9\\-\\/ ]{6,26}$', 6, 26, TRUE),
    ('CARTE_SEJOUR', 'Carte de séjour', '^[A-Za-z0-9\\-\\/ ]{6,26}$', 6, 26, TRUE)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.client_rollover_run (
    id BIGSERIAL PRIMARY KEY,
    target_year INTEGER NOT NULL,
    cutoff_date DATE NOT NULL,
    exclude_promoters BOOLEAN NOT NULL DEFAULT TRUE,
    affected_count BIGINT NOT NULL DEFAULT 0,
    executed_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    executed_by VARCHAR(100) NOT NULL,
    note VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_client_rollover_run_year ON public.client_rollover_run (target_year, executed_at DESC);
