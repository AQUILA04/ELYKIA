-- ============================================================================
-- V116 — Annuaire Personnel unifié (staff_member), référentiels, documents,
--        contrats, avenants et historique (Étape 4, Lot 4.1).
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- 1. Référentiel des postes métier
CREATE TABLE IF NOT EXISTS public.staff_job_role_ref (
    code        VARCHAR(40)  PRIMARY KEY,
    label       VARCHAR(120) NOT NULL,
    category    VARCHAR(40)  NOT NULL DEFAULT 'OPERATIONS',
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    sort_order  INTEGER      NOT NULL DEFAULT 0
);

INSERT INTO public.staff_job_role_ref (code, label, category, sort_order) VALUES
    ('COMMERCIAL',         'Commercial / Agent terrain', 'COMMERCIAL',  10),
    ('CAISSIER',           'Caissier / Guichetier',      'FINANCE',     20),
    ('MAGASINIER',         'Magasinier',                 'LOGISTIQUE',  30),
    ('CHEF_MAGASINIER',    'Chef Magasinier',            'LOGISTIQUE',  35),
    ('SECRETAIRE',         'Secrétaire',                 'ADMIN',       40),
    ('CHEF_RECOUVREMENT',  'Chef de recouvrement',       'COMMERCIAL',  50),
    ('COMPTABLE',          'Comptable',                  'FINANCE',     60),
    ('CHEF_AGENCE',        'Chef d''agence',             'DIRECTION',   70),
    ('GESTIONNAIRE',       'Gestionnaire',               'DIRECTION',   80),
    ('AUTRE',              'Autre poste',                'ADMIN',       99)
ON CONFLICT (code) DO NOTHING;

-- 2. Référentiel des types de contrat
CREATE TABLE IF NOT EXISTS public.staff_contract_type_ref (
    code                  VARCHAR(40)  PRIMARY KEY,
    label                 VARCHAR(120) NOT NULL,
    requires_end_date     BOOLEAN      NOT NULL DEFAULT FALSE,
    default_notice_days   INTEGER      NOT NULL DEFAULT 30,
    active                BOOLEAN      NOT NULL DEFAULT TRUE,
    sort_order            INTEGER      NOT NULL DEFAULT 0
);

INSERT INTO public.staff_contract_type_ref (code, label, requires_end_date, default_notice_days, sort_order) VALUES
    ('CDI',               'Contrat à Durée Indéterminée (CDI)', FALSE, 30, 10),
    ('CDD',               'Contrat à Durée Déterminée (CDD)',   TRUE,  15, 20),
    ('STAGE',             'Convention de stage',                TRUE,   7, 30),
    ('PRESTATAIRE',       'Contrat de prestation',              TRUE,  15, 40),
    ('AGENT_COMMERCIAL',  'Mandat d''agent commercial',         FALSE, 15, 50)
ON CONFLICT (code) DO NOTHING;

-- 3. Fiche personnel unifiée (1:1 backfill avec promoter)
CREATE TABLE IF NOT EXISTS public.staff_member (
    id                        BIGSERIAL PRIMARY KEY,
    reg_user_id               VARCHAR(50)  NOT NULL DEFAULT 'System',
    date_reg                  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id               VARCHAR(50),
    date_mod                  TIMESTAMP,
    visibility                VARCHAR(30)  NOT NULL DEFAULT 'ENABLED',
    matricule                 VARCHAR(40)  NOT NULL,
    promoter_id               BIGINT       REFERENCES public.promoter(id),
    user_id                   BIGINT       REFERENCES public.users(useid),
    agency_id                 BIGINT       REFERENCES public.agency(id),
    first_name                VARCHAR(120) NOT NULL,
    last_name                 VARCHAR(120) NOT NULL,
    full_name                 VARCHAR(255) NOT NULL,
    gender                    VARCHAR(20),
    date_of_birth             DATE,
    phone_number              VARCHAR(40),
    secondary_phone           VARCHAR(40),
    email                     VARCHAR(150),
    address                   VARCHAR(300),
    national_id_type          VARCHAR(40),
    national_id_number        VARCHAR(80),
    emergency_contact_name    VARCHAR(150),
    emergency_contact_phone   VARCHAR(40),
    photo_object_key          VARCHAR(255),
    job_role_code             VARCHAR(40)  NOT NULL DEFAULT 'COMMERCIAL' REFERENCES public.staff_job_role_ref(code),
    hire_date                 DATE,
    status                    VARCHAR(30)  NOT NULL DEFAULT 'ACTIVE',
    preferred_payment_mode    VARCHAR(30)  NOT NULL DEFAULT 'CASH',
    mobile_money_number       VARCHAR(40),
    mobile_money_provider     VARCHAR(40),
    bank_account_iban         VARCHAR(80),
    bank_name                 VARCHAR(120),
    suspended_at              TIMESTAMP,
    suspension_reason         VARCHAR(500),
    exited_at                 DATE,
    exit_reason               VARCHAR(500),
    notes                     VARCHAR(1000),
    CONSTRAINT uq_staff_member_matricule UNIQUE (matricule),
    CONSTRAINT uq_staff_member_promoter  UNIQUE (promoter_id),
    CONSTRAINT chk_staff_member_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'ON_LEAVE', 'EXITED')),
    CONSTRAINT chk_staff_member_payment_mode CHECK (preferred_payment_mode IN ('CASH', 'MOBILE_MONEY', 'BANK_TRANSFER')),
    CONSTRAINT chk_staff_member_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_staff_member_agency_status ON public.staff_member (agency_id, status);
CREATE INDEX IF NOT EXISTS idx_staff_member_user ON public.staff_member (user_id);
CREATE INDEX IF NOT EXISTS idx_staff_member_job_role ON public.staff_member (job_role_code);

-- Backfill 1:1 des promoteurs existants (idempotent)
INSERT INTO public.staff_member (
    reg_user_id, date_reg, visibility,
    matricule, promoter_id, first_name, last_name, full_name,
    date_of_birth, phone_number, photo_object_key, job_role_code, status
)
SELECT
    COALESCE(p.reg_user_id, 'System'),
    COALESCE(p.date_reg, CURRENT_TIMESTAMP),
    COALESCE(p.visibility, 'ENABLED'),
    COALESCE(NULLIF(TRIM(p.serial_number), ''), 'EMP-' || LPAD(p.id::text, 5, '0')),
    p.id,
    COALESCE(NULLIF(SPLIT_PART(TRIM(COALESCE(p.name, '')), ' ', 1), ''), 'Collaborateur'),
    COALESCE(NULLIF(TRIM(SUBSTRING(TRIM(COALESCE(p.name, '')) FROM POSITION(' ' IN TRIM(COALESCE(p.name, ''))) + 1)), ''), COALESCE(p.name, 'Inconnu')),
    COALESCE(NULLIF(TRIM(p.name), ''), 'Collaborateur #' || p.id::text),
    p.date_of_birth,
    p.phone_number,
    p.photo_object_key,
    'COMMERCIAL',
    CASE WHEN p.visibility = 'ENABLED' THEN 'ACTIVE' ELSE 'EXITED' END
FROM public.promoter p
WHERE NOT EXISTS (
    SELECT 1 FROM public.staff_member sm WHERE sm.promoter_id = p.id
);

-- 4. Documents justificatifs du personnel
CREATE TABLE IF NOT EXISTS public.staff_document (
    id                 BIGSERIAL PRIMARY KEY,
    reg_user_id        VARCHAR(50)  NOT NULL DEFAULT 'System',
    date_reg           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id        VARCHAR(50),
    date_mod           TIMESTAMP,
    visibility         VARCHAR(30)  NOT NULL DEFAULT 'ENABLED',
    staff_member_id    BIGINT       NOT NULL REFERENCES public.staff_member(id) ON DELETE CASCADE,
    document_type      VARCHAR(50)  NOT NULL,
    title              VARCHAR(200) NOT NULL,
    file_name          VARCHAR(255),
    content_type       VARCHAR(120),
    object_key         VARCHAR(300),
    expires_on         DATE,
    notes              VARCHAR(500),
    CONSTRAINT chk_staff_document_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_staff_document_member ON public.staff_document (staff_member_id);

-- 5. Journal d'historique immuable de la fiche personnel
CREATE TABLE IF NOT EXISTS public.staff_change_history (
    id                 BIGSERIAL PRIMARY KEY,
    staff_member_id    BIGINT       NOT NULL REFERENCES public.staff_member(id) ON DELETE CASCADE,
    event_type         VARCHAR(50)  NOT NULL,
    field_name         VARCHAR(80),
    old_value          VARCHAR(500),
    new_value          VARCHAR(500),
    reason             VARCHAR(500),
    performed_by       VARCHAR(120) NOT NULL,
    occurred_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_staff_change_history_member ON public.staff_change_history (staff_member_id, occurred_at DESC);

-- 6. Contrats du personnel (anti-chevauchement sur les contrats actifs/suspendus)
CREATE TABLE IF NOT EXISTS public.staff_contract (
    id                    BIGSERIAL PRIMARY KEY,
    reg_user_id           VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg              TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id           VARCHAR(50),
    date_mod              TIMESTAMP,
    visibility            VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    contract_number       VARCHAR(60)    NOT NULL,
    staff_member_id       BIGINT         NOT NULL REFERENCES public.staff_member(id),
    agency_id             BIGINT         REFERENCES public.agency(id),
    contract_type_code    VARCHAR(40)    NOT NULL REFERENCES public.staff_contract_type_ref(code),
    job_role_code         VARCHAR(40)    NOT NULL REFERENCES public.staff_job_role_ref(code),
    remuneration_mode     VARCHAR(30)    NOT NULL DEFAULT 'FIXED_PLUS_VARIABLE',
    base_salary           NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    currency              VARCHAR(10)    NOT NULL DEFAULT 'XOF',
    start_date            DATE           NOT NULL,
    end_date              DATE,
    probation_end_date    DATE,
    notice_period_days    INTEGER        NOT NULL DEFAULT 30,
    status                VARCHAR(30)    NOT NULL DEFAULT 'DRAFT',
    previous_contract_id  BIGINT         REFERENCES public.staff_contract(id),
    validated_by          VARCHAR(120),
    validated_at          TIMESTAMP,
    terminated_at         DATE,
    termination_reason    VARCHAR(500),
    notes                 VARCHAR(1000),
    CONSTRAINT uq_staff_contract_number UNIQUE (contract_number),
    CONSTRAINT chk_staff_contract_dates CHECK (end_date IS NULL OR end_date >= start_date),
    CONSTRAINT chk_staff_contract_salary CHECK (base_salary >= 0),
    CONSTRAINT chk_staff_contract_mode CHECK (remuneration_mode IN ('FIXED_ONLY', 'VARIABLE_ONLY', 'FIXED_PLUS_VARIABLE', 'STIPEND')),
    CONSTRAINT chk_staff_contract_status CHECK (status IN ('DRAFT', 'PENDING_VALIDATION', 'ACTIVE', 'SUSPENDED', 'EXPIRED', 'TERMINATED', 'RENEWED')),
    CONSTRAINT chk_staff_contract_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

ALTER TABLE public.staff_contract
    DROP CONSTRAINT IF EXISTS excl_staff_contract_active_no_overlap;

ALTER TABLE public.staff_contract
    ADD CONSTRAINT excl_staff_contract_active_no_overlap
    EXCLUDE USING gist (
        staff_member_id WITH =,
        daterange(start_date, COALESCE(end_date, 'infinity'::date), '[]') WITH &&
    ) WHERE (status IN ('ACTIVE', 'SUSPENDED') AND visibility = 'ENABLED');

CREATE INDEX IF NOT EXISTS idx_staff_contract_member_status ON public.staff_contract (staff_member_id, status);
CREATE INDEX IF NOT EXISTS idx_staff_contract_end_date ON public.staff_contract (end_date) WHERE status = 'ACTIVE';

-- 7. Avenants de contrat
CREATE TABLE IF NOT EXISTS public.staff_contract_amendment (
    id                    BIGSERIAL PRIMARY KEY,
    reg_user_id           VARCHAR(50)    NOT NULL DEFAULT 'System',
    date_reg              TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_user_id           VARCHAR(50),
    date_mod              TIMESTAMP,
    visibility            VARCHAR(30)    NOT NULL DEFAULT 'ENABLED',
    staff_contract_id     BIGINT         NOT NULL REFERENCES public.staff_contract(id) ON DELETE CASCADE,
    amendment_number      INTEGER        NOT NULL,
    effective_date        DATE           NOT NULL,
    reason                VARCHAR(500)   NOT NULL,
    new_base_salary       NUMERIC(15, 2),
    new_job_role_code     VARCHAR(40)    REFERENCES public.staff_job_role_ref(code),
    new_remuneration_mode VARCHAR(30),
    new_end_date          DATE,
    status                VARCHAR(30)    NOT NULL DEFAULT 'PENDING_VALIDATION',
    requested_by          VARCHAR(120)   NOT NULL,
    decided_by            VARCHAR(120),
    decided_at            TIMESTAMP,
    decision_note         VARCHAR(500),
    CONSTRAINT uq_staff_contract_amendment_num UNIQUE (staff_contract_id, amendment_number),
    CONSTRAINT chk_staff_amendment_status CHECK (status IN ('PENDING_VALIDATION', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_staff_amendment_visibility CHECK (visibility IN ('ENABLED', 'DISABLED', 'DELETED'))
);

CREATE INDEX IF NOT EXISTS idx_staff_contract_amendment_contract ON public.staff_contract_amendment (staff_contract_id);
