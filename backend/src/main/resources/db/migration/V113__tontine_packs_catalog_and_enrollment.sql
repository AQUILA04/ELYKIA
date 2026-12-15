-- V113 : Tontine Packs prédéfinis — catalogue, multi-agences, composition, historique & choix à l'adhésion (Lot 3.1)

CREATE TABLE IF NOT EXISTS public.tontine_pack (
    id                     BIGSERIAL PRIMARY KEY,
    tontine_session_id     BIGINT NOT NULL REFERENCES public.tontine_session(id),
    code                   VARCHAR(60) NOT NULL,
    name                   VARCHAR(160) NOT NULL,
    description            TEXT,
    image_object_key       VARCHAR(255),
    scope_all_agencies     BOOLEAN NOT NULL DEFAULT TRUE,
    retail_value           NUMERIC(19,2) NOT NULL DEFAULT 0,
    pack_price             NUMERIC(19,2) NOT NULL DEFAULT 0,
    discount_amount        NUMERIC(19,2) NOT NULL DEFAULT 0,
    discount_percent       NUMERIC(7,4) NOT NULL DEFAULT 0,
    associated_daily_stake NUMERIC(19,2) NOT NULL DEFAULT 200,
    estimated_cost         NUMERIC(19,2) NOT NULL DEFAULT 0,
    estimated_margin       NUMERIC(19,2) NOT NULL DEFAULT 0,
    quota                  INTEGER,
    enrolled_count         INTEGER NOT NULL DEFAULT 0,
    status                 VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    published_at           TIMESTAMP,
    published_by           VARCHAR(120),
    close_reason           VARCHAR(500),
    version                BIGINT NOT NULL DEFAULT 0,
    created_at             TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by             VARCHAR(120),
    updated_at             TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by             VARCHAR(120),
    CONSTRAINT uq_tontine_pack_session_code UNIQUE (tontine_session_id, code),
    CONSTRAINT chk_tontine_pack_status CHECK (
        status IN ('DRAFT', 'PUBLISHED', 'CLOSED_TO_ENROLLMENT', 'ARCHIVED')
    )
);

CREATE INDEX IF NOT EXISTS idx_tontine_pack_session_status
    ON public.tontine_pack (tontine_session_id, status);

CREATE TABLE IF NOT EXISTS public.tontine_pack_agency (
    pack_id   BIGINT NOT NULL REFERENCES public.tontine_pack(id) ON DELETE CASCADE,
    agency_id BIGINT NOT NULL REFERENCES public.agency(id),
    PRIMARY KEY (pack_id, agency_id)
);

CREATE TABLE IF NOT EXISTS public.tontine_pack_item (
    id                    BIGSERIAL PRIMARY KEY,
    pack_id               BIGINT NOT NULL REFERENCES public.tontine_pack(id) ON DELETE CASCADE,
    article_id            BIGINT NOT NULL REFERENCES public.articles(id),
    article_name          VARCHAR(255) NOT NULL,
    sale_pack_mode        VARCHAR(30) NOT NULL DEFAULT 'UNIT',
    pack_label            VARCHAR(120),
    units_per_pack        INTEGER NOT NULL DEFAULT 1,
    quantity              INTEGER NOT NULL DEFAULT 1,
    tontine_unit_price    NUMERIC(19,2) NOT NULL DEFAULT 0,
    retail_line_amount    NUMERIC(19,2) NOT NULL DEFAULT 0,
    allocated_line_amount NUMERIC(19,2) NOT NULL DEFAULT 0,
    estimated_unit_cost   NUMERIC(19,2) NOT NULL DEFAULT 0,
    CONSTRAINT uq_tontine_pack_item_article UNIQUE (pack_id, article_id)
);

CREATE INDEX IF NOT EXISTS idx_tontine_pack_item_pack
    ON public.tontine_pack_item (pack_id);

CREATE TABLE IF NOT EXISTS public.tontine_pack_history (
    id          BIGSERIAL PRIMARY KEY,
    pack_id     BIGINT NOT NULL REFERENCES public.tontine_pack(id) ON DELETE CASCADE,
    action      VARCHAR(40) NOT NULL,
    old_json    TEXT,
    new_json    TEXT,
    actor       VARCHAR(120) NOT NULL,
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reason      VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_tontine_pack_history_pack
    ON public.tontine_pack_history (pack_id, occurred_at DESC);

ALTER TABLE public.tontine_member
    ADD COLUMN IF NOT EXISTS tontine_pack_id BIGINT REFERENCES public.tontine_pack(id),
    ADD COLUMN IF NOT EXISTS formula_type VARCHAR(20) NOT NULL DEFAULT 'FREE',
    ADD COLUMN IF NOT EXISTS pack_chosen_at TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_tontine_member_pack
    ON public.tontine_member (tontine_pack_id);

CREATE TABLE IF NOT EXISTS public.tontine_member_pack_history (
    id                BIGSERIAL PRIMARY KEY,
    tontine_member_id BIGINT NOT NULL REFERENCES public.tontine_member(id) ON DELETE CASCADE,
    old_pack_id       BIGINT REFERENCES public.tontine_pack(id),
    new_pack_id       BIGINT REFERENCES public.tontine_pack(id),
    reason            VARCHAR(500),
    status            VARCHAR(30) NOT NULL DEFAULT 'APPLIED',
    requested_by      VARCHAR(120) NOT NULL,
    approved_by       VARCHAR(120),
    occurred_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_tontine_member_pack_history_status CHECK (
        status IN ('APPLIED', 'PENDING_APPROVAL', 'REJECTED')
    )
);

CREATE INDEX IF NOT EXISTS idx_tontine_member_pack_history_member
    ON public.tontine_member_pack_history (tontine_member_id, occurred_at DESC);

ALTER TABLE public.tontine_membership_request
    ADD COLUMN IF NOT EXISTS tontine_pack_id BIGINT REFERENCES public.tontine_pack(id);

-- Permissions Packs Tontine (idempotentes)
CREATE OR REPLACE FUNCTION elykia_grant_tontine_pack_perm(perm_name text, profile_names text[]) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
    SELECT 'System', NOW(), 'ENABLED', perm_name, perm_name
    WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = perm_name);

    INSERT INTO public.upro_perms (permid, proid)
    SELECT u.permid, pr.proid
    FROM public.uperm u
    CROSS JOIN public.upro pr
    WHERE u.permnam = perm_name
      AND pr.name = ANY (profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid
      );

    INSERT INTO public.uacc_perms (accid, permid)
    SELECT a.accid, u.permid
    FROM public.uacc a
    JOIN public.upro pr ON pr.proid = a.proid
    JOIN public.uperm u ON u.permnam = perm_name
    WHERE pr.name = ANY (profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid
      );
END $$;

SELECT elykia_grant_tontine_pack_perm('ROLE_TONTINE_PACK_MANAGE', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_tontine_pack_perm('ROLE_TONTINE_PACK_CHANGE_APPROVE', ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);

DROP FUNCTION elykia_grant_tontine_pack_perm(text, text[]);
