-- V2-K3 : une montée de pack attend le versement de la période écoulée avant de prendre effet.
ALTER TABLE tontine_member_pack_history
    ADD COLUMN IF NOT EXISTS regularization_amount NUMERIC(19,2),
    ADD COLUMN IF NOT EXISTS regularization_collection_id BIGINT REFERENCES tontine_collection (id);

ALTER TABLE tontine_member_pack_history
    DROP CONSTRAINT IF EXISTS chk_tontine_member_pack_history_status;
ALTER TABLE tontine_member_pack_history
    ADD CONSTRAINT chk_tontine_member_pack_history_status
        CHECK (status IN ('APPLIED', 'PENDING_APPROVAL', 'PENDING_REGULARIZATION', 'REJECTED'));

-- Une seule demande non terminée par membre : les doublons les plus anciens sont rejetés.
UPDATE tontine_member_pack_history h
SET status = 'REJECTED'
WHERE h.status = 'PENDING_APPROVAL'
  AND EXISTS (SELECT 1 FROM tontine_member_pack_history n
              WHERE n.tontine_member_id = h.tontine_member_id
                AND n.status = 'PENDING_APPROVAL'
                AND n.id > h.id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tontine_member_pack_change_open
    ON tontine_member_pack_history (tontine_member_id)
    WHERE status IN ('PENDING_APPROVAL', 'PENDING_REGULARIZATION');
