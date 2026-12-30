-- V2-K2 : plusieurs packs par membre et affectation des cotisations aux packs.
-- Les identifiants pointent vers l'offre d'édition (tontine_pack), pas vers le pack du catalogue.
CREATE TABLE IF NOT EXISTS tontine_member_pack (
    id                BIGSERIAL PRIMARY KEY,
    tontine_member_id BIGINT NOT NULL REFERENCES tontine_member (id) ON DELETE CASCADE,
    pack_id           BIGINT NOT NULL REFERENCES tontine_pack (id),
    daily_stake       NUMERIC(19,2) NOT NULL,
    start_date        DATE NOT NULL,
    ended_at          TIMESTAMP,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by        VARCHAR(120) NOT NULL,
    CONSTRAINT ck_tontine_member_pack_stake CHECK (daily_stake >= 100)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tontine_member_pack_active
    ON tontine_member_pack (tontine_member_id, pack_id) WHERE ended_at IS NULL;

CREATE TABLE IF NOT EXISTS tontine_collection_pack_allocation (
    id             BIGSERIAL PRIMARY KEY,
    collection_id  BIGINT NOT NULL REFERENCES tontine_collection (id) ON DELETE CASCADE,
    member_pack_id BIGINT NOT NULL REFERENCES tontine_member_pack (id) ON DELETE CASCADE,
    amount         NUMERIC(19,2) NOT NULL,
    CONSTRAINT ck_tontine_collection_pack_amount CHECK (amount > 0),
    CONSTRAINT uq_tontine_collection_pack UNIQUE (collection_id, member_pack_id)
);

CREATE INDEX IF NOT EXISTS idx_tontine_collection_pack_member
    ON tontine_collection_pack_allocation (member_pack_id);

-- Reprise : chaque membre déjà en pack reçoit sa liaison.
INSERT INTO tontine_member_pack (tontine_member_id, pack_id, daily_stake, start_date, created_by)
SELECT m.id,
       m.tontine_pack_id,
       GREATEST(p.associated_daily_stake, 100),
       COALESCE(m.pack_chosen_at, m.registration_date, CURRENT_TIMESTAMP)::date,
       'MIGRATION'
FROM tontine_member m
JOIN tontine_pack p ON p.id = m.tontine_pack_id;
