-- Date réelle d'un encaissement inscrit plus tard sur la première journée ouverte.
ALTER TABLE commercial_cash_entry ADD COLUMN IF NOT EXISTS original_business_date DATE;
