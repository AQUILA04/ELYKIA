-- Numérotation des pièces par exercice et par agence, à partir de 2027.

CREATE TABLE fiscal_document_sequence (
    series       VARCHAR(8) NOT NULL,
    fiscal_year  INTEGER NOT NULL,
    agency_id    BIGINT NOT NULL,
    last_value   BIGINT NOT NULL,
    PRIMARY KEY (series, fiscal_year, agency_id)
);

ALTER TABLE expense ADD COLUMN document_number VARCHAR(80);
ALTER TABLE finance_manager_remittance ADD COLUMN document_number VARCHAR(80);
ALTER TABLE finance_deposit ALTER COLUMN receipt_number TYPE VARCHAR(80);
