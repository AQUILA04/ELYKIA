-- ============================================================================
-- Audit de cohérence du stock magasin multi-agences (lecture seule — Lot 1 §13)
-- Compare par agence et par article :
--   1. warehouse_stock_position.on_hand_quantity (source de vérité cible)
--   2. SUM(article_stock_lot.quantity_remaining) des lots ouverts de l'agence
--   3. SUM(warehouse_stock_ledger_entry.quantity_delta) du grand livre de l'agence
--   4. articles.stock_quantity (compteur hérité global, à titre indicatif uniquement)
-- Usage : psql -U oec -d elykia_prod_db -f deploy/scripts/audit-warehouse-stock-consistency.sql
-- ============================================================================

WITH position_totals AS (
    SELECT
        p.agency_id,
        p.article_id,
        COALESCE(p.on_hand_quantity, 0) AS position_on_hand,
        COALESCE(p.reserved_quantity, 0) AS position_reserved
    FROM warehouse_stock_position p
),
lot_totals AS (
    SELECT
        l.agency_id,
        l.article_id,
        COALESCE(SUM(l.quantity_remaining), 0) AS open_lots_qty,
        COUNT(*) FILTER (WHERE l.unit_purchase_price IS NULL OR l.unit_purchase_price <= 0) AS lots_without_price
    FROM article_stock_lot l
    WHERE l.status = 'OPEN' AND l.quantity_remaining > 0
    GROUP BY l.agency_id, l.article_id
),
ledger_totals AS (
    SELECT
        e.agency_id,
        e.article_id,
        COALESCE(SUM(e.quantity_delta), 0) AS ledger_balance
    FROM warehouse_stock_ledger_entry e
    GROUP BY e.agency_id, e.article_id
),
keys AS (
    SELECT agency_id, article_id FROM position_totals
    UNION
    SELECT agency_id, article_id FROM lot_totals WHERE agency_id IS NOT NULL
    UNION
    SELECT agency_id, article_id FROM ledger_totals
)
SELECT
    k.agency_id,
    ag.code AS agency_code,
    k.article_id,
    a.commercial_name,
    COALESCE(p.position_on_hand, 0) AS position_on_hand,
    COALESCE(p.position_reserved, 0) AS position_reserved,
    COALESCE(l.open_lots_qty, 0) AS open_lots_qty,
    COALESCE(g.ledger_balance, 0) AS ledger_balance,
    COALESCE(a.stock_quantity, 0) AS legacy_article_stock,
    COALESCE(p.position_on_hand, 0) - COALESCE(l.open_lots_qty, 0) AS diff_position_vs_lots,
    COALESCE(p.position_on_hand, 0) - COALESCE(g.ledger_balance, 0) AS diff_position_vs_ledger,
    COALESCE(l.lots_without_price, 0) AS lots_without_price
FROM keys k
LEFT JOIN agency ag ON ag.id = k.agency_id
LEFT JOIN articles a ON a.id = k.article_id
LEFT JOIN position_totals p ON p.agency_id = k.agency_id AND p.article_id = k.article_id
LEFT JOIN lot_totals l ON l.agency_id = k.agency_id AND l.article_id = k.article_id
LEFT JOIN ledger_totals g ON g.agency_id = k.agency_id AND g.article_id = k.article_id
WHERE COALESCE(p.position_on_hand, 0) <> COALESCE(l.open_lots_qty, 0)
   OR COALESCE(p.position_on_hand, 0) <> COALESCE(g.ledger_balance, 0)
   OR COALESCE(l.lots_without_price, 0) > 0
   OR COALESCE(p.position_reserved, 0) > COALESCE(p.position_on_hand, 0)
ORDER BY k.agency_id, k.article_id;

-- Lots ouverts sans agency_id (à rattacher avant V077)
SELECT
    l.id AS lot_id,
    l.lot_code,
    l.article_id,
    a.commercial_name,
    l.quantity_remaining,
    l.unit_purchase_price,
    l.source_type,
    l.entry_date
FROM article_stock_lot l
JOIN articles a ON a.id = l.article_id
WHERE l.agency_id IS NULL
  AND l.quantity_remaining > 0
ORDER BY l.entry_date, l.id;
