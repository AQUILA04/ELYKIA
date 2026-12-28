-- La journée legacy n'est plus unique pour toute l'entreprise : une ligne par agence et par date.
ALTER TABLE accounting_day DROP CONSTRAINT IF EXISTS uke1epmsfvfc1th41cmco43ykp5;

CREATE UNIQUE INDEX IF NOT EXISTS uk_accounting_day_agency_date
    ON accounting_day (agency_id, accounting_date)
    WHERE agency_id IS NOT NULL;
