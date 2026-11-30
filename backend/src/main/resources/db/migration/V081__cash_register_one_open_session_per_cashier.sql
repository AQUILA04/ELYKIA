-- Une seule session de caisse ouverte par caissier et par agence.
-- Les doublons ouverts éventuels sont clos avant la contrainte (le plus récent reste ouvert).

WITH ranked AS (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY agency_id, cashier_username
               ORDER BY opened_at DESC, id DESC
           ) AS rn
    FROM cash_sales_register_session
    WHERE status = 'OPEN'
      AND agency_id IS NOT NULL
)
UPDATE cash_sales_register_session AS session
SET status = 'CLOSED',
    closed_at = CURRENT_TIMESTAMP,
    closed_by = 'migration-v081',
    closing_notes = COALESCE(closing_notes, 'Session en double fermée : une caisse ouverte par caissier et par agence')
FROM ranked
WHERE session.id = ranked.id
  AND ranked.rn > 1;

CREATE UNIQUE INDEX IF NOT EXISTS uq_csrs_one_open_session_per_cashier_agency
    ON cash_sales_register_session (agency_id, cashier_username)
    WHERE status = 'OPEN' AND agency_id IS NOT NULL;
