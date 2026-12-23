-- Lot 2 : Vérification secrétaire des nouveaux clients
ALTER TABLE client
    ADD COLUMN IF NOT EXISTS secretary_verification_status VARCHAR(20) NOT NULL DEFAULT 'NOT_REQUIRED',
    ADD COLUMN IF NOT EXISTS secretary_verified_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS secretary_verified_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS secretary_verification_note VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_client_secretary_verif_agency
    ON client (agency_id, secretary_verification_status)
    WHERE visibility <> 'DELETED';
