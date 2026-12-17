-- Ventes comptant payées mais pas encore remises au moment de la bascule.
-- V070 a repris articles.reserved_quantity dans les positions sans créer de réservation moteur :
-- la livraison ne consommait rien et l'annulation ne libérait rien.
-- On rattache ces ventes au compteur déjà repris, sans le modifier. Les plus anciennes sont servies
-- d'abord ; ce que le compteur ne couvre pas devient un reliquat (réalloué à la prochaine entrée).

WITH default_agency AS (
    SELECT id FROM agency ORDER BY (code = 'DEFAULT') DESC, id LIMIT 1
),
pending_line AS (
    SELECT COALESCE(sale.agency_id, (SELECT id FROM default_agency)) AS agency_id,
           line.articles_id                                          AS article_id,
           sale.id                                                   AS sale_id,
           sale.reference,
           sale.collector,
           NULLIF(trim(concat(coalesce(person.firstname, ''), ' ', coalesce(person.lastname, ''))), '')
                                                                     AS client_name,
           COALESCE(sale.date_reg, NOW())                            AS sold_at,
           SUM(line.quantity)::integer                               AS quantity
    FROM credit sale
    JOIN credit_articles line ON line.credit_id = sale.id
    LEFT JOIN client person ON person.id = sale.client_id
    WHERE sale.type = 'CASH'
      AND sale.status = 'VALIDATED'
      AND sale.pending_warehouse_delivery = true
      AND sale.visibility = 'ENABLED'
      AND line.visibility = 'ENABLED'
      AND COALESCE(line.quantity, 0) > 0
      AND NOT EXISTS (
          SELECT 1 FROM warehouse_stock_reservation known
          WHERE known.reservation_type = 'CASH_SALE'
            AND known.reference_id = sale.id
            AND known.article_id = line.articles_id
      )
    GROUP BY sale.agency_id, line.articles_id, sale.id, sale.reference, sale.collector,
             person.firstname, person.lastname, sale.date_reg
),
ranked AS (
    SELECT pending.*,
           COALESCE(SUM(pending.quantity) OVER (
               PARTITION BY pending.agency_id, pending.article_id
               ORDER BY pending.sold_at, pending.sale_id
               ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0) AS already_served
    FROM pending_line pending
),
allocated AS (
    SELECT ranked.*,
           LEAST(ranked.quantity, GREATEST(
               COALESCE(position.reserved_quantity, 0)
               - COALESCE((SELECT SUM(open.quantity_reserved)
                           FROM warehouse_stock_reservation open
                           WHERE open.agency_id = ranked.agency_id
                             AND open.article_id = ranked.article_id
                             AND open.status IN ('ACTIVE', 'PARTIALLY_RESERVED', 'BACKORDERED')), 0)
               - ranked.already_served, 0))::integer AS covered
    FROM ranked
    LEFT JOIN warehouse_stock_position position
           ON position.agency_id = ranked.agency_id AND position.article_id = ranked.article_id
)
INSERT INTO warehouse_stock_reservation (
    agency_id, article_id, reservation_type, reference_id, reference_code, beneficiary,
    quantity_requested, quantity_reserved, shortage_quantity, status,
    created_at, updated_at, performed_by
)
SELECT agency_id,
       article_id,
       'CASH_SALE',
       sale_id,
       LEFT(reference, 100),
       LEFT(COALESCE(client_name, collector), 100),
       quantity,
       covered,
       quantity - covered,
       CASE
           WHEN covered >= quantity THEN 'ACTIVE'
           WHEN covered > 0 THEN 'PARTIALLY_RESERVED'
           ELSE 'BACKORDERED'
       END,
       sold_at,
       NOW(),
       LEFT(collector, 100)
FROM allocated;
