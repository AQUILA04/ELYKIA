package com.optimize.elykia.tontine.application.board;

import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;

/** Lectures du board : membres de la session annuelle et demandes de sortie liées. */
@Repository
public class TontineDeliveryBoardQuery {

    private final NamedParameterJdbcTemplate jdbc;

    public TontineDeliveryBoardQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<BoardMemberRow> members(int year) {
        return jdbc.query("""
                SELECT tm.id AS member_id, c.id AS client_id, c.code AS client_code,
                       c.firstname, c.lastname, c.phone, c.quarter,
                       COALESCE(NULLIF(d.commercial_username, ''), c.tontine_commercial_username, c.commercial_username, c.collector) AS commercial,
                       tm.delivery_status, tm.available_contribution, tm.society_share,
                       d.id AS delivery_id, d.total_amount, d.planned_delivery_date, d.delivery_date, d.reference,
                       (SELECT string_agg(p.name, ', ' ORDER BY mp.id) FROM tontine_member_pack mp
                        JOIN tontine_pack p ON p.id = mp.pack_id
                        WHERE mp.tontine_member_id = tm.id AND mp.ended_at IS NULL) AS pack_names
                FROM tontine_member tm
                JOIN tontine_session ts ON ts.id = tm.tontine_session_id
                JOIN client c ON c.id = tm.client_id
                LEFT JOIN tontine_delivery d ON d.tontine_member_id = tm.id
                     AND (d.order_status IS NULL OR d.order_status <> 'CANCELLED')
                WHERE ts.year = :year
                  AND tm.visibility = 'ENABLED'
                """, new MapSqlParameterSource("year", year), (rs, row) -> new BoardMemberRow(
                rs.getLong("member_id"),
                rs.getLong("client_id"),
                rs.getString("client_code"),
                rs.getString("firstname"),
                rs.getString("lastname"),
                rs.getString("phone"),
                rs.getString("quarter"),
                rs.getString("commercial"),
                status(rs.getString("delivery_status")),
                rs.getObject("available_contribution") == null ? 0.0 : rs.getDouble("available_contribution"),
                rs.getObject("society_share") == null ? 0.0 : rs.getDouble("society_share"),
                rs.getObject("delivery_id") == null ? null : rs.getLong("delivery_id"),
                rs.getObject("total_amount") == null ? null : rs.getDouble("total_amount"),
                date(rs.getDate("planned_delivery_date")),
                timestamp(rs.getTimestamp("delivery_date")),
                rs.getString("reference"),
                rs.getString("pack_names")));
    }

    public List<BoardLinkRow> links(int year) {
        return jdbc.query("""
                SELECT link.tontine_delivery_id AS delivery_id, req.id AS request_id, req.reference,
                       req.status, req.collector, req.request_date, req.delivery_date
                FROM stock_tontine_request_delivery link
                JOIN stock_tontine_request req ON req.id = link.stock_tontine_request_id
                JOIN tontine_delivery d ON d.id = link.tontine_delivery_id
                JOIN tontine_member tm ON tm.id = d.tontine_member_id
                JOIN tontine_session ts ON ts.id = tm.tontine_session_id
                WHERE ts.year = :year
                  AND link.visibility = 'ENABLED'
                  AND req.visibility = 'ENABLED'
                  AND req.status NOT IN ('CANCELLED', 'REFUSED')
                  AND (d.order_status IS NULL OR d.order_status <> 'CANCELLED')
                """, new MapSqlParameterSource("year", year), (rs, row) -> new BoardLinkRow(
                rs.getLong("delivery_id"),
                rs.getLong("request_id"),
                rs.getString("reference"),
                requestStatus(rs.getString("status")),
                rs.getString("collector"),
                date(rs.getDate("request_date")),
                date(rs.getDate("delivery_date"))));
    }

    public List<BoardItemRow> items(int year) {
        return jdbc.query("""
                SELECT i.delivery_id, i.article_name, i.quantity
                FROM tontine_delivery_item i
                JOIN tontine_delivery d ON d.id = i.delivery_id
                JOIN tontine_member tm ON tm.id = d.tontine_member_id
                JOIN tontine_session ts ON ts.id = tm.tontine_session_id
                WHERE ts.year = :year
                  AND (d.order_status IS NULL OR d.order_status <> 'CANCELLED')
                """, new MapSqlParameterSource("year", year), (rs, row) -> new BoardItemRow(
                rs.getLong("delivery_id"),
                rs.getString("article_name"),
                rs.getInt("quantity")));
    }

    private static TontineMemberDeliveryStatus status(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return TontineMemberDeliveryStatus.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static StockRequestStatus requestStatus(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return StockRequestStatus.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static java.time.LocalDate date(Date value) {
        return value == null ? null : value.toLocalDate();
    }

    private static java.time.LocalDateTime timestamp(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
