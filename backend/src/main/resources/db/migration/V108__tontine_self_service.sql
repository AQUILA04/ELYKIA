-- Refonte Tontine (lot 10 & outils) : demandes d'adhésion en libre-service (espace client),
-- grille de prix tontine distincte et double validation des outils d'administration.

CREATE TABLE IF NOT EXISTS public.tontine_membership_request (
    id                              BIGSERIAL PRIMARY KEY,
    agency_id                       BIGINT REFERENCES public.agency(id),
    client_id                       BIGINT NOT NULL REFERENCES public.client(id),
    tontine_session_id              BIGINT NOT NULL REFERENCES public.tontine_session(id),
    frequency                       VARCHAR(30) NOT NULL DEFAULT 'DAILY',
    proposed_amount                 NUMERIC(19,2) NOT NULL,
    notes                           TEXT,
    status                          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    assigned_commercial_username    VARCHAR(120),
    created_member_id               BIGINT REFERENCES public.tontine_member(id),
    requested_at                    TIMESTAMP NOT NULL,
    decided_by                      VARCHAR(120),
    decided_at                      TIMESTAMP,
    decision_note                   VARCHAR(500),
    CONSTRAINT chk_tontine_membership_req_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_tontine_membership_req_agency_status
    ON public.tontine_membership_request (agency_id, status, requested_at DESC);
CREATE INDEX IF NOT EXISTS idx_tontine_membership_req_client
    ON public.tontine_membership_request (client_id, tontine_session_id);

CREATE TABLE IF NOT EXISTS public.tontine_article_price (
    id              BIGSERIAL PRIMARY KEY,
    agency_id       BIGINT REFERENCES public.agency(id),
    article_id      BIGINT NOT NULL REFERENCES public.articles(id),
    unit_price      NUMERIC(19,2) NOT NULL,
    pack_mode       VARCHAR(32),
    pack_label      VARCHAR(120),
    units_per_pack  INTEGER,
    pack_price      NUMERIC(19,2),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by      VARCHAR(120),
    updated_at      TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_tontine_article_price_lookup
    ON public.tontine_article_price (article_id, agency_id, active);

CREATE TABLE IF NOT EXISTS public.tontine_admin_tool_approval (
    id                  BIGSERIAL PRIMARY KEY,
    agency_id           BIGINT REFERENCES public.agency(id),
    tool_type           VARCHAR(40) NOT NULL,
    scope_label         VARCHAR(200) NOT NULL,
    commercial_username VARCHAR(120),
    session_year        INTEGER,
    preview_summary     TEXT,
    reason              VARCHAR(500) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'REQUESTED',
    requested_by        VARCHAR(120) NOT NULL,
    requested_at        TIMESTAMP NOT NULL,
    approved_by         VARCHAR(120),
    approved_at         TIMESTAMP,
    decision_note       VARCHAR(500),
    executed_at         TIMESTAMP,
    execution_result    TEXT,
    CONSTRAINT chk_tontine_admin_tool_status CHECK (
        status IN ('REQUESTED', 'APPROVED', 'REJECTED', 'EXECUTED')
    )
);

CREATE INDEX IF NOT EXISTS idx_tontine_admin_tool_approval_status
    ON public.tontine_admin_tool_approval (status, requested_at DESC);
