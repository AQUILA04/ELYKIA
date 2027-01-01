-- Journal d'activité de l'application mobile (commerciaux et chefs de recouvrement).
CREATE TABLE IF NOT EXISTS mobile_activity_log (
    id              BIGSERIAL PRIMARY KEY,
    event_id        UUID         NOT NULL,
    occurred_at     TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    received_at     TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    source          VARCHAR(20)  NOT NULL,
    category        VARCHAR(40)  NOT NULL,
    event_type      VARCHAR(80)  NOT NULL,
    username        VARCHAR(100),
    actor_profil    VARCHAR(40),
    agency_id       BIGINT,
    entity_type     VARCHAR(40),
    entity_uid      VARCHAR(80),
    offline         BOOLEAN      NOT NULL DEFAULT FALSE,
    device_id       VARCHAR(64),
    session_id      VARCHAR(64),
    platform        VARCHAR(20),
    app_version     VARCHAR(40),
    screen          VARCHAR(200),
    http_status     INTEGER,
    message         VARCHAR(1000),
    metadata        JSONB,
    ip              VARCHAR(64),
    user_agent      VARCHAR(512)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_mobile_activity_log_event_id
    ON mobile_activity_log (event_id);

CREATE INDEX IF NOT EXISTS idx_mal_occurred
    ON mobile_activity_log (occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_username_occurred
    ON mobile_activity_log (username, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_profil_occurred
    ON mobile_activity_log (actor_profil, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_agency_occurred
    ON mobile_activity_log (agency_id, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_category_occurred
    ON mobile_activity_log (category, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_event_type_occurred
    ON mobile_activity_log (event_type, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_source_occurred
    ON mobile_activity_log (source, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_device_occurred
    ON mobile_activity_log (device_id, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_mal_session
    ON mobile_activity_log (session_id);

CREATE INDEX IF NOT EXISTS idx_mal_entity
    ON mobile_activity_log (entity_type, entity_uid);
