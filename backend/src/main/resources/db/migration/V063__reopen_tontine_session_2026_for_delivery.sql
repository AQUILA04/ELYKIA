-- La clôture annuelle (31/12 à 01h00) passe la session 2026 à ENDED avant la fin de la journée,
-- ce qui bloque les livraisons du 31. On la remet à CLOSED, seul statut qui autorise la remise.
UPDATE public.tontine_session
SET status   = 'CLOSED',
    end_date = DATE '2027-01-01'
WHERE year = 2026;
