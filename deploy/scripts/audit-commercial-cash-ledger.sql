-- Contrôle en lecture seule : compteurs « à verser » du rapport journalier
-- contre la somme du registre commercial_cash_entry, pour une même date et un même commercial.
-- À lancer avant la bascule. Aucune écriture.

SELECT
    r.date AS business_date,
    r.commercial_username,
    ROUND(COALESCE(r.total_amount_to_deposit, 0)::numeric, 2) AS report_due,
    COALESCE(e.ledger_due, 0) AS ledger_due,
    ROUND(COALESCE(r.total_amount_to_deposit, 0)::numeric, 2) - COALESCE(e.ledger_due, 0) AS difference
FROM daily_commercial_report r
LEFT JOIN (
    SELECT commercial_username, business_date, SUM(amount) AS ledger_due
    FROM commercial_cash_entry
    GROUP BY commercial_username, business_date
) e ON e.commercial_username = r.commercial_username AND e.business_date = r.date
WHERE ROUND(COALESCE(r.total_amount_to_deposit, 0)::numeric, 2) IS DISTINCT FROM COALESCE(e.ledger_due, 0)
ORDER BY r.date DESC, r.commercial_username;
