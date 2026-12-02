-- Origine d'un arrêté de caisse : compté le soir, ou posé par la clôture d'agence.

ALTER TABLE treasury_account_closure
    ADD COLUMN closed_by_agency_closure BOOLEAN NOT NULL DEFAULT FALSE;
