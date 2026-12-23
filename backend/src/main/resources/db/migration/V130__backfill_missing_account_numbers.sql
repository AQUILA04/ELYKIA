-- Le téléphone n'enregistre pas un compte sans numéro. Les créations API
-- antérieures pouvaient laisser account_number vide.
UPDATE public.account
SET account_number = '0021' || lpad(id::text, 6, '0')
WHERE account_number IS NULL OR btrim(account_number) = '';
