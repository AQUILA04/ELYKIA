-- Contrôle en lecture seule : stock mensuel du mois courant (crédit) vs stock continu.
-- Aucune écriture. Les écarts se réalignent par inventaire, pas par ce script.
--
-- monthly_remaining  : quantity_remaining du stock mensuel legacy
-- continuous_on_hand : quantity_on_hand de commercial_stock_position (activité CREDIT)
-- difference         : mensuel - continu (0 = aligné)

WITH monthly AS (
    SELECT COALESCE(s.commercial_username, s.collector) AS commercial,
           i.article_id,
           SUM(COALESCE(i.quantity_remaining, 0)) AS monthly_remaining
    FROM commercial_monthly_stock s
    JOIN commercial_monthly_stock_item i ON i.monthly_stock_id = s.id
    WHERE s.month = EXTRACT(MONTH FROM CURRENT_DATE)
      AND s.year = EXTRACT(YEAR FROM CURRENT_DATE)
    GROUP BY COALESCE(s.commercial_username, s.collector), i.article_id
),
continuous AS (
    SELECT collector AS commercial,
           article_id,
           quantity_on_hand AS continuous_on_hand
    FROM commercial_stock_position
    WHERE activity_type = 'CREDIT'
)
SELECT COALESCE(m.commercial, c.commercial) AS commercial,
       COALESCE(m.article_id, c.article_id) AS article_id,
       COALESCE(m.monthly_remaining, 0) AS monthly_remaining,
       COALESCE(c.continuous_on_hand, 0) AS continuous_on_hand,
       COALESCE(m.monthly_remaining, 0) - COALESCE(c.continuous_on_hand, 0) AS difference
FROM monthly m
FULL OUTER JOIN continuous c
    ON c.commercial = m.commercial
   AND c.article_id = m.article_id
WHERE COALESCE(m.monthly_remaining, 0) <> COALESCE(c.continuous_on_hand, 0)
ORDER BY commercial, article_id;
