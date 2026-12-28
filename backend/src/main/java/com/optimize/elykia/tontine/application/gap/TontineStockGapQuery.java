package com.optimize.elykia.tontine.application.gap;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Agrégats du manque, bornés par date (ou non planifié) et commercial.
 * Une requête par grandeur : besoin, promis avant, stock, demandes ouvertes, lignes à répartir.
 * Les index de V058 couvrent ces filtres (voir le commentaire de la migration).
 */
@Repository
public class TontineStockGapQuery {

    static final int CONTRIBUTION_CAP = 20_000;

    private static final String ON_THIS_DAY = """
              AND (
                    (:unplanned = 1 AND d.planned_delivery_date IS NULL)
                    OR (:unplanned = 0 AND d.planned_delivery_date = :day)
                  )
            """;

    private static final String OPEN_ORDER_LINES = """
            FROM tontine_delivery_item i
            JOIN tontine_delivery d ON d.id = i.delivery_id
            JOIN tontine_member tm ON tm.id = d.tontine_member_id
            WHERE d.visibility = 'ENABLED'
              AND tm.visibility = 'ENABLED'
              AND d.order_status = 'OPEN'
              AND tm.delivery_status IN (:statuses)
            """;

    private static final String NEED = """
            SELECT d.commercial_username AS commercial,
                   i.article_id AS article_id,
                   MAX(i.article_name) AS article_name,
                   SUM(i.quantity) AS qty
            """ + OPEN_ORDER_LINES + """
              AND (:commercial = '' OR d.commercial_username = :commercial)
            """ + ON_THIS_DAY + """
              AND (
                    :onlyUnlinked = 0
                    OR (
                      NOT EXISTS (
                        SELECT 1
                        FROM stock_tontine_request_delivery link
                        JOIN stock_tontine_request req ON req.id = link.stock_tontine_request_id
                        WHERE link.tontine_delivery_id = d.id
                          AND link.visibility = 'ENABLED'
                          AND req.visibility = 'ENABLED'
                          AND req.status IN ('CREATED', 'VALIDATED', 'DELIVERED')
                      )
                      AND NOT EXISTS (
                        SELECT 1
                        FROM stock_tontine_request_delivery link
                        JOIN commercial_stock_request req ON req.id = link.commercial_stock_request_id
                        WHERE link.tontine_delivery_id = d.id
                          AND link.visibility = 'ENABLED'
                          AND req.status IN ('CREATED', 'VALIDATED', 'PREPARED', 'DELIVERED')
                      )
                    )
                  )
            GROUP BY d.commercial_username, i.article_id
            ORDER BY d.commercial_username, i.article_id
            LIMIT :rowLimit
            """;

    private static final String PROMISED = """
            SELECT d.commercial_username AS commercial,
                   i.article_id AS article_id,
                   SUM(i.quantity) AS qty
            """ + OPEN_ORDER_LINES + """
              AND d.planned_delivery_date IS NOT NULL
              AND (:commercial = '' OR d.commercial_username = :commercial)
              AND (
                    :unplanned = 1
                    OR (:unplanned = 0 AND d.planned_delivery_date < :day)
                  )
            GROUP BY d.commercial_username, i.article_id
            """;

    private static final String STOCK = """
            SELECT COALESCE(commercial_username, collector) AS commercial, article_id, quantity_on_hand AS qty
            FROM commercial_stock_position
            WHERE activity_type = 'TONTINE'
              AND (:commercial = '' OR COALESCE(commercial_username, collector) = :commercial)
            """;

    private static final String OPEN_BY_STATUS = """
            SELECT r.collector AS commercial, i.article_id AS article_id, r.status AS request_status,
                   SUM(i.quantity) AS qty
            FROM stock_tontine_request_item i
            JOIN stock_tontine_request r ON r.id = i.stock_tontine_request_id
            WHERE r.visibility = 'ENABLED'
              AND i.visibility = 'ENABLED'
              AND r.status IN ('CREATED', 'VALIDATED')
              AND (:commercial = '' OR r.collector = :commercial)
            GROUP BY r.collector, i.article_id, r.status
            UNION ALL
            SELECT r.commercial_username AS commercial, i.article_id AS article_id,
                   CASE WHEN r.status = 'PREPARED' THEN 'VALIDATED' ELSE r.status END AS request_status,
                   SUM(i.quantity_requested) AS qty
            FROM commercial_stock_request_item i
            JOIN commercial_stock_request r ON r.id = i.request_id
            WHERE r.activity_type = 'TONTINE'
              AND r.status IN ('CREATED', 'VALIDATED', 'PREPARED')
              AND (:commercial = '' OR r.commercial_username = :commercial)
            GROUP BY r.commercial_username, i.article_id, r.status
            """;

    private static final String OPEN_REQUESTS = """
            SELECT r.id AS id, r.reference AS reference, r.status AS request_status,
                   r.request_date AS request_date, r.collector AS commercial
            FROM stock_tontine_request r
            WHERE r.visibility = 'ENABLED'
              AND r.status IN ('CREATED', 'VALIDATED')
              AND (:commercial = '' OR r.collector = :commercial)
            UNION ALL
            SELECT r.id AS id, r.reference AS reference, r.status AS request_status,
                   r.request_date AS request_date, r.commercial_username AS commercial
            FROM commercial_stock_request r
            WHERE r.activity_type = 'TONTINE'
              AND r.status IN ('CREATED', 'VALIDATED', 'PREPARED')
              AND (:commercial = '' OR r.commercial_username = :commercial)
            ORDER BY request_date NULLS LAST, id
            LIMIT 200
            """;

    private static final String LINKED_ORDER_QTY = """
            SELECT di.article_id AS article_id,
                   MAX(di.article_name) AS article_name,
                   SUM(di.quantity) AS qty
            FROM stock_tontine_request_delivery link
            JOIN tontine_delivery d ON d.id = link.tontine_delivery_id
            JOIN tontine_delivery_item di ON di.delivery_id = d.id
            WHERE (link.stock_tontine_request_id = :requestId OR link.commercial_stock_request_id = :requestId)
              AND link.visibility = 'ENABLED'
              AND d.visibility = 'ENABLED'
              AND d.order_status = 'OPEN'
            GROUP BY di.article_id
            """;

    private static final String CONTRIBUTIONS = """
            SELECT d.id AS delivery_id, i.id AS item_id, i.article_id AS article_id,
                   i.quantity AS qty, i.unit_price AS unit_price
            """ + OPEN_ORDER_LINES + """
              AND d.commercial_username = :commercial
            """ + ON_THIS_DAY + """
            ORDER BY d.id, i.id
            LIMIT :rowLimit
            """;

    private static final String TO_SHIP_SOURCES = """
            SELECT di.article_id AS article_id,
                   MAX(di.article_name) AS article_name,
                   SUM(s.quantity) AS qty
            FROM stock_tontine_request_item_source s
            JOIN tontine_delivery_item di ON di.id = s.delivery_item_id
            JOIN tontine_delivery d ON d.id = di.delivery_id
            JOIN tontine_member tm ON tm.id = d.tontine_member_id
            JOIN stock_tontine_request_item ri ON ri.id = s.request_item_id
            JOIN stock_tontine_request r ON r.id = ri.stock_tontine_request_id
            WHERE s.visibility = 'ENABLED'
              AND r.visibility = 'ENABLED'
              AND r.status IN ('CREATED', 'VALIDATED')
              AND d.order_status = 'OPEN'
              AND tm.delivery_status IN (:statuses)
            """ + ON_THIS_DAY + """
            GROUP BY di.article_id
            """;

    private static final String TO_SHIP_LEGACY = """
            SELECT ri.article_id AS article_id,
                   MAX(ri.item_name) AS article_name,
                   SUM(ri.quantity) AS qty
            FROM stock_tontine_request_item ri
            JOIN stock_tontine_request r ON r.id = ri.stock_tontine_request_id
            WHERE r.visibility = 'ENABLED'
              AND ri.visibility = 'ENABLED'
              AND r.status IN ('CREATED', 'VALIDATED')
              AND NOT EXISTS (
                    SELECT 1 FROM stock_tontine_request_item_source s
                    WHERE s.request_item_id = ri.id AND s.visibility = 'ENABLED'
                  )
              AND EXISTS (
                    SELECT 1
                    FROM stock_tontine_request_delivery link
                    JOIN tontine_delivery d ON d.id = link.tontine_delivery_id
                    JOIN tontine_member tm ON tm.id = d.tontine_member_id
                    WHERE link.stock_tontine_request_id = r.id
                      AND link.visibility = 'ENABLED'
                      AND d.order_status = 'OPEN'
                      AND tm.delivery_status IN (:statuses)
                    """ + ON_THIS_DAY + """
                  )
            GROUP BY ri.article_id
            """;

    private static final String TO_SHIP_UNIFIED = """
            SELECT di.article_id AS article_id,
                   MAX(di.article_name) AS article_name,
                   SUM(di.quantity) AS qty
            FROM stock_tontine_request_delivery link
            JOIN commercial_stock_request r ON r.id = link.commercial_stock_request_id
            JOIN tontine_delivery d ON d.id = link.tontine_delivery_id
            JOIN tontine_member tm ON tm.id = d.tontine_member_id
            JOIN tontine_delivery_item di ON di.delivery_id = d.id
            WHERE link.visibility = 'ENABLED'
              AND r.activity_type = 'TONTINE'
              AND r.status IN ('CREATED', 'VALIDATED', 'PREPARED')
              AND d.order_status = 'OPEN'
              AND tm.delivery_status IN (:statuses)
            """ + ON_THIS_DAY + """
            GROUP BY di.article_id
            """;

    private static final String ORDER_LINES = """
            SELECT d.id AS delivery_id, i.id AS item_id, i.article_id AS article_id,
                   i.article_name AS article_name, d.reference AS reference,
                   tm.id AS member_id,
                   trim(both ' ' FROM concat(coalesce(c.firstname, ''), ' ', coalesce(c.lastname, ''))) AS member_name,
                   d.commercial_username AS commercial, tm.delivery_status AS member_status,
                   d.planned_delivery_date AS planned, i.quantity AS qty
            FROM tontine_delivery_item i
            JOIN tontine_delivery d ON d.id = i.delivery_id
            JOIN tontine_member tm ON tm.id = d.tontine_member_id
            JOIN client c ON c.id = tm.client_id
            WHERE d.visibility = 'ENABLED'
              AND tm.visibility = 'ENABLED'
              AND d.order_status = 'OPEN'
              AND tm.delivery_status IN (:statuses)
              AND (:commercial = '' OR d.commercial_username = :commercial)
            """ + ON_THIS_DAY + """
            ORDER BY d.id, i.id
            LIMIT :rowLimit
            """;

    private static final String WAREHOUSE_AVAILABLE = """
            SELECT a.id AS article_id, a.name AS article_name,
                   GREATEST(0, COALESCE(SUM(p.on_hand_quantity - p.reserved_quantity), 0)) AS qty
            FROM articles a
            LEFT JOIN warehouse_stock_position p ON p.article_id = a.id
            GROUP BY a.id, a.name
            HAVING GREATEST(0, COALESCE(SUM(p.on_hand_quantity - p.reserved_quantity), 0)) > 0
            ORDER BY qty DESC, a.id
            LIMIT 12
            """;

    private static final String WAREHOUSE = """
            SELECT a.id, a.name,
                   GREATEST(0, COALESCE(SUM(p.on_hand_quantity - p.reserved_quantity), 0)) AS qty
            FROM articles a
            LEFT JOIN warehouse_stock_position p ON p.article_id = a.id
            WHERE a.id IN (:ids)
            GROUP BY a.id, a.name
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public TontineStockGapQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Agg> need(LocalDate day, boolean unplanned, String commercial, Collection<String> statuses,
                          boolean onlyUnlinked, int rowLimit) {
        return aggs(NEED, scope(day, unplanned, commercial, statuses)
                .addValue("onlyUnlinked", onlyUnlinked ? 1 : 0)
                .addValue("rowLimit", rowLimit));
    }

    public List<Agg> promisedBefore(LocalDate day, boolean unplanned, String commercial, Collection<String> statuses) {
        return aggs(PROMISED, scope(day, unplanned, commercial, statuses));
    }

    public List<Agg> stock(int year, String commercial) {
        return aggs(STOCK, new MapSqlParameterSource()
                .addValue("year", year)
                .addValue("commercial", commercial == null ? "" : commercial));
    }

    public List<StatusQty> openByStatus(String commercial) {
        MapSqlParameterSource params = new MapSqlParameterSource("commercial", commercial == null ? "" : commercial);
        return jdbc.query(OPEN_BY_STATUS, params, (rs, row) -> new StatusQty(
                rs.getString("commercial"),
                rs.getLong("article_id"),
                rs.getString("request_status"),
                asInt(rs.getObject("qty"))));
    }

    public List<OpenRequest> openRequests(String commercial) {
        MapSqlParameterSource params = new MapSqlParameterSource("commercial", commercial == null ? "" : commercial);
        return jdbc.query(OPEN_REQUESTS, params, (rs, row) -> new OpenRequest(
                rs.getLong("id"),
                rs.getString("reference"),
                rs.getString("request_status"),
                rs.getDate("request_date") == null ? null : rs.getDate("request_date").toLocalDate(),
                rs.getString("commercial")));
    }

    public List<ArticleQty> linkedOrderQuantities(long requestId) {
        return jdbc.query(LINKED_ORDER_QTY, new MapSqlParameterSource("requestId", requestId),
                (rs, row) -> new ArticleQty(rs.getLong("article_id"), rs.getString("article_name"), asInt(rs.getObject("qty"))));
    }

    public List<TontineStockGapCalculator.Contribution> contributions(LocalDate day, boolean unplanned,
                                                                      String commercial, Collection<String> statuses) {
        MapSqlParameterSource params = scope(day, unplanned, commercial, statuses)
                .addValue("rowLimit", CONTRIBUTION_CAP + 1);
        return jdbc.query(CONTRIBUTIONS, params, (rs, row) -> new TontineStockGapCalculator.Contribution(
                rs.getLong("delivery_id"),
                rs.getLong("item_id"),
                rs.getLong("article_id"),
                rs.getInt("qty"),
                rs.getDouble("unit_price")));
    }

    public List<ArticleQty> toShip(LocalDate day, boolean unplanned, Collection<String> statuses) {
        MapSqlParameterSource params = scope(day, unplanned, "", statuses);
        List<ArticleQty> rows = new ArrayList<>(jdbc.query(TO_SHIP_SOURCES, params, (rs, row) -> new ArticleQty(
                rs.getLong("article_id"), rs.getString("article_name"), asInt(rs.getObject("qty")))));
        rows.addAll(jdbc.query(TO_SHIP_LEGACY, params, (rs, row) -> new ArticleQty(
                rs.getLong("article_id"), rs.getString("article_name"), asInt(rs.getObject("qty")))));
        rows.addAll(jdbc.query(TO_SHIP_UNIFIED, params, (rs, row) -> new ArticleQty(
                rs.getLong("article_id"), rs.getString("article_name"), asInt(rs.getObject("qty")))));
        return rows;
    }

    public List<ArticleQty> warehouse(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Long> all = new ArrayList<>(ids);
        List<ArticleQty> out = new ArrayList<>();
        for (int from = 0; from < all.size(); from += 500) {
            List<Long> chunk = all.subList(from, Math.min(from + 500, all.size()));
            out.addAll(jdbc.query(WAREHOUSE, new MapSqlParameterSource("ids", chunk),
                    (rs, row) -> new ArticleQty(rs.getLong("id"), rs.getString("name"), asInt(rs.getObject("qty")))));
        }
        return out;
    }

    public List<TontineStockGapCalculator.OrderArticleLine> orderLines(LocalDate day, boolean unplanned, String commercial,
                                                                       Collection<String> statuses) {
        MapSqlParameterSource params = scope(day, unplanned, commercial, statuses)
                .addValue("rowLimit", CONTRIBUTION_CAP);
        return jdbc.query(ORDER_LINES, params, (rs, row) -> new TontineStockGapCalculator.OrderArticleLine(
                rs.getLong("delivery_id"),
                rs.getLong("item_id"),
                rs.getLong("article_id"),
                rs.getString("article_name"),
                rs.getString("reference"),
                rs.getLong("member_id"),
                rs.getString("member_name"),
                rs.getString("commercial"),
                rs.getString("member_status"),
                rs.getDate("planned") == null ? null : rs.getDate("planned").toLocalDate(),
                rs.getInt("qty")));
    }

    public List<ArticleQty> warehouseSubstitutes() {
        return jdbc.query(WAREHOUSE_AVAILABLE, new MapSqlParameterSource(),
                (rs, row) -> new ArticleQty(rs.getLong("article_id"), rs.getString("article_name"), asInt(rs.getObject("qty"))));
    }

    public void lock(boolean unplanned, LocalDate day) {
        int dayKey = unplanned || day == null ? 0 : (int) day.toEpochDay();
        jdbc.query("SELECT pg_advisory_xact_lock(:ns, :dayKey)",
                new MapSqlParameterSource().addValue("ns", 58058).addValue("dayKey", dayKey),
                rs -> null);
    }

    private List<Agg> aggs(String sql, MapSqlParameterSource params) {
        return jdbc.query(sql, params, (rs, row) -> new Agg(
                rs.getString("commercial"),
                rs.getLong("article_id"),
                has(rs, "article_name") ? rs.getString("article_name") : null,
                asInt(rs.getObject("qty"))));
    }

    private static boolean has(java.sql.ResultSet rs, String column) {
        try {
            rs.findColumn(column);
            return true;
        } catch (java.sql.SQLException ex) {
            return false;
        }
    }

    private static MapSqlParameterSource scope(LocalDate day, boolean unplanned, String commercial,
                                               Collection<String> statuses) {
        return new MapSqlParameterSource()
                .addValue("day", day == null ? Date.valueOf("1970-01-01") : Date.valueOf(day))
                .addValue("unplanned", unplanned ? 1 : 0)
                .addValue("commercial", commercial == null ? "" : commercial)
                .addValue("statuses", statuses);
    }

    private static int asInt(Object value) {
        if (value == null) {
            return 0;
        }
        long n = ((Number) value).longValue();
        if (n <= 0) {
            return 0;
        }
        return n > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) n;
    }

    public record Agg(String commercial, long articleId, String articleName, int quantity) {
    }

    public record StatusQty(String commercial, long articleId, String status, int quantity) {
    }

    public record OpenRequest(long id, String reference, String status, LocalDate requestDate, String commercial) {
    }

    public record ArticleQty(long articleId, String articleName, int quantity) {
    }
}
