-- Refonte Tontine (lot 2) : contrôle en lecture seule de cohérence entre l'ancien stock tontine
-- (tontine_stock, déprécié) et le stock commercial continu (commercial_stock_position, activity_type = 'TONTINE').
-- À exécuter avant bascule en production ; tout écart doit être réaligné par inventaire, jamais par script.

WITH legacy_stock AS (
    SELECT
        commercial_username,
        article_id,
        SUM(COALESCE(available_quantity, 0)) AS legacy_qty
    FROM public.tontine_stock
    WHERE state = 'ENABLED'
    GROUP BY commercial_username, article_id
),
continuous_stock AS (
    SELECT
        commercial_username,
        article_id,
        SUM(COALESCE(quantity_on_hand, 0)) AS continuous_qty
    FROM public.commercial_stock_position
    WHERE activity_type = 'TONTINE'
    GROUP BY commercial_username, article_id
)
SELECT
    COALESCE(l.commercial_username, c.commercial_username) AS commercial_username,
    COALESCE(l.article_id, c.article_id) AS article_id,
    CONCAT_WS(' ', a.type, a.marque, a.model, a.name) AS article_name,
    COALESCE(l.legacy_qty, 0) AS legacy_available_quantity,
    COALESCE(c.continuous_qty, 0) AS continuous_quantity_on_hand,
    COALESCE(c.continuous_qty, 0) - COALESCE(l.legacy_qty, 0) AS delta_qty
FROM legacy_stock l
FULL OUTER JOIN continuous_stock c
    ON l.commercial_username = c.commercial_username
   AND l.article_id = c.article_id
LEFT JOIN public.articles a
    ON a.id = COALESCE(l.article_id, c.article_id)
WHERE COALESCE(l.legacy_qty, 0) <> COALESCE(c.continuous_qty, 0)
ORDER BY ABS(COALESCE(c.continuous_qty, 0) - COALESCE(l.legacy_qty, 0)) DESC,
         commercial_username,
         article_id;
