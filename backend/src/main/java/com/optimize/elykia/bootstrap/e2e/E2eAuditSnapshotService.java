package com.optimize.elykia.bootstrap.e2e;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lecture SQL directe (hors cache L1 Hibernate) pour prouver l'intégrité ACID et les cascades métier
 * avant et après chaque action E2E Playwright (succès ou rollback d'échec).
 *
 * <p>Actif exclusivement sous {@code @Profile("e2e-system")}. Utilise {@link JdbcClient} pour ne créer
 * aucune dépendance Spring Modulith supplémentaire dans {@code bootstrap}.</p>
 */
@Service
@Profile("e2e-system")
@Transactional(readOnly = true)
public class E2eAuditSnapshotService {

    private final JdbcClient jdbc;

    public E2eAuditSnapshotService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> snapshotStock(Long agencyId, String commercialUsername, Long articleId, String activityType) {
        String activity = activityType != null && !activityType.isBlank() ? activityType.toUpperCase() : "CREDIT";

        Map<String, Object> warehouse = queryOneOrEmpty("""
                SELECT on_hand_quantity, reserved_quantity,
                       (on_hand_quantity - reserved_quantity) AS available_quantity,
                       in_transit_quantity, frozen_by_count_id
                FROM warehouse_stock_position
                WHERE agency_id = :agencyId AND article_id = :articleId
                """, Map.of("agencyId", agencyId, "articleId", articleId));

        long warehouseLotCount = queryLong("""
                SELECT COUNT(*) FROM article_stock_lot
                WHERE agency_id = :agencyId AND article_id = :articleId
                """, Map.of("agencyId", agencyId, "articleId", articleId));

        long warehouseLotRemainingSum = queryLong("""
                SELECT COALESCE(SUM(quantity_remaining), 0) FROM article_stock_lot
                WHERE agency_id = :agencyId AND article_id = :articleId AND quantity_remaining > 0
                """, Map.of("agencyId", agencyId, "articleId", articleId));

        long warehouseReservationCount = queryLong("""
                SELECT COUNT(*) FROM warehouse_stock_reservation
                WHERE agency_id = :agencyId AND article_id = :articleId
                """, Map.of("agencyId", agencyId, "articleId", articleId));

        long warehouseActiveReservedSum = queryLong("""
                SELECT COALESCE(SUM(quantity_reserved), 0) FROM warehouse_stock_reservation
                WHERE agency_id = :agencyId AND article_id = :articleId
                  AND status IN ('ACTIVE', 'PARTIALLY_RESERVED')
                """, Map.of("agencyId", agencyId, "articleId", articleId));

        long warehouseLedgerCount = queryLong("""
                SELECT COUNT(*) FROM warehouse_stock_ledger_entry
                WHERE agency_id = :agencyId AND article_id = :articleId
                """, Map.of("agencyId", agencyId, "articleId", articleId));

        List<Map<String, Object>> recentWarehouseLedger = jdbc.sql("""
                SELECT id, movement_type, quantity_delta, on_hand_before, on_hand_after,
                       reserved_before, reserved_after, reference_type, reference_id, reference_code
                FROM warehouse_stock_ledger_entry
                WHERE agency_id = :agencyId AND article_id = :articleId
                ORDER BY id DESC
                LIMIT 5
                """)
                .param("agencyId", agencyId)
                .param("articleId", articleId)
                .query().listOfRows();

        Map<String, Object> commercial = Map.of();
        long commercialLayerCount = 0L;
        long commercialLayerRemainingSum = 0L;
        long commercialLayersWithOriginLotCount = 0L;
        long commercialLedgerCount = 0L;
        long commercialRequestCount = 0L;
        long commercialReturnCount = 0L;
        List<Map<String, Object>> recentCommercialLedger = List.of();

        if (commercialUsername != null && !commercialUsername.isBlank()) {
            commercial = queryOneOrEmpty("""
                    SELECT id, quantity_on_hand, weighted_avg_purchase_cost, current_sale_unit_price
                    FROM commercial_stock_position
                    WHERE commercial_username = :username
                      AND article_id = :articleId
                      AND activity_type = :activity
                    """, Map.of("username", commercialUsername, "articleId", articleId, "activity", activity));

            Object posId = commercial.get("id");
            if (posId instanceof Number num) {
                long positionId = num.longValue();
                commercialLayerCount = queryLong(
                        "SELECT COUNT(*) FROM commercial_stock_layer WHERE position_id = :posId",
                        Map.of("posId", positionId));
                commercialLayerRemainingSum = queryLong(
                        "SELECT COALESCE(SUM(quantity_remaining), 0) FROM commercial_stock_layer WHERE position_id = :posId AND quantity_remaining > 0",
                        Map.of("posId", positionId));
                commercialLayersWithOriginLotCount = queryLong(
                        "SELECT COUNT(*) FROM commercial_stock_layer WHERE position_id = :posId AND origin_warehouse_lot_id IS NOT NULL",
                        Map.of("posId", positionId));
            }

            commercialLedgerCount = queryLong("""
                    SELECT COUNT(*) FROM commercial_stock_ledger_entry
                    WHERE commercial_username = :username
                      AND article_id = :articleId
                      AND activity_type = :activity
                    """, Map.of("username", commercialUsername, "articleId", articleId, "activity", activity));

            recentCommercialLedger = jdbc.sql("""
                    SELECT id, movement_type, delta_quantity, quantity_before, quantity_after,
                           reference_type, reference_id, backdated
                    FROM commercial_stock_ledger_entry
                    WHERE commercial_username = :username
                      AND article_id = :articleId
                      AND activity_type = :activity
                    ORDER BY id DESC
                    LIMIT 5
                    """)
                    .param("username", commercialUsername)
                    .param("articleId", articleId)
                    .param("activity", activity)
                    .query().listOfRows();

            commercialRequestCount = queryLong("""
                    SELECT COUNT(*) FROM commercial_stock_request
                    WHERE agency_id = :agencyId AND commercial_username = :username
                    """, Map.of("agencyId", agencyId, "username", commercialUsername));

            commercialReturnCount = queryLong("""
                    SELECT COUNT(*) FROM commercial_stock_return
                    WHERE agency_id = :agencyId AND commercial_username = :username
                    """, Map.of("agencyId", agencyId, "username", commercialUsername));
        }

        Map<String, Object> warehouseSnap = new LinkedHashMap<>();
        warehouseSnap.put("onHandQuantity", getLong(warehouse, "on_hand_quantity", 0L));
        warehouseSnap.put("reservedQuantity", getLong(warehouse, "reserved_quantity", 0L));
        warehouseSnap.put("availableQuantity", getLong(warehouse, "available_quantity", 0L));
        warehouseSnap.put("inTransitQuantity", getLong(warehouse, "in_transit_quantity", 0L));
        warehouseSnap.put("frozenByCountId", warehouse.get("frozen_by_count_id") != null ? warehouse.get("frozen_by_count_id") : -1L);
        warehouseSnap.put("lotCount", warehouseLotCount);
        warehouseSnap.put("lotRemainingSum", warehouseLotRemainingSum);
        warehouseSnap.put("reservationCount", warehouseReservationCount);
        warehouseSnap.put("activeReservedSum", warehouseActiveReservedSum);
        warehouseSnap.put("ledgerCount", warehouseLedgerCount);
        warehouseSnap.put("recentLedger", recentWarehouseLedger);

        Map<String, Object> commercialSnap = new LinkedHashMap<>();
        commercialSnap.put("quantityOnHand", getLong(commercial, "quantity_on_hand", 0L));
        commercialSnap.put("layerCount", commercialLayerCount);
        commercialSnap.put("layerRemainingSum", commercialLayerRemainingSum);
        commercialSnap.put("layersWithOriginLotCount", commercialLayersWithOriginLotCount);
        commercialSnap.put("ledgerCount", commercialLedgerCount);
        commercialSnap.put("requestCount", commercialRequestCount);
        commercialSnap.put("returnCount", commercialReturnCount);
        commercialSnap.put("recentLedger", recentCommercialLedger);

        return Map.of(
                "agencyId", agencyId,
                "articleId", articleId,
                "commercialUsername", commercialUsername != null ? commercialUsername : "",
                "activityType", activity,
                "warehouse", warehouseSnap,
                "commercial", commercialSnap);
    }

    public Map<String, Object> snapshotSale(Long creditId, Long clientId, String commercialUsername, Long agencyId) {
        Map<String, Object> credit = creditId == null ? Map.of() : queryOneOrEmpty("""
                SELECT id, status, type, total_amount, total_amount_paid, total_amount_remaining,
                       daily_stake, remaining_days_count, discount_amount, agency_id
                FROM credit
                WHERE id = :creditId
                """, Map.of("creditId", creditId));

        long timelineCount = creditId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM credit_timeline WHERE credit_id = :creditId",
                Map.of("creditId", creditId));
        BigDecimal timelineSum = creditId == null ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM credit_timeline WHERE credit_id = :creditId",
                Map.of("creditId", creditId));

        BigDecimal clientAccountBalance = clientId == null ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(account_balance), 0) FROM account WHERE client_id = :clientId",
                Map.of("clientId", clientId));

        long creditCountForClient = clientId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM credit WHERE client_id = :clientId",
                Map.of("clientId", clientId));

        long commercialCashEntryCount = (agencyId == null || commercialUsername == null || commercialUsername.isBlank()) ? 0L : queryLong("""
                SELECT COUNT(*) FROM commercial_cash_entry
                WHERE agency_id = :agencyId AND commercial_username = :username
                """, Map.of("agencyId", agencyId, "username", commercialUsername));

        BigDecimal commercialCashEntrySum = (agencyId == null || commercialUsername == null || commercialUsername.isBlank()) ? BigDecimal.ZERO : queryBigDecimal("""
                SELECT COALESCE(SUM(amount), 0) FROM commercial_cash_entry
                WHERE agency_id = :agencyId AND commercial_username = :username
                """, Map.of("agencyId", agencyId, "username", commercialUsername));

        long debtCount = (commercialUsername == null || commercialUsername.isBlank()) ? 0L : queryLong(
                "SELECT COUNT(*) FROM debt_document WHERE holder_username = :username",
                Map.of("username", commercialUsername));
        BigDecimal debtRemainingSum = (commercialUsername == null || commercialUsername.isBlank()) ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(remaining_amount), 0) FROM debt_document WHERE holder_username = :username",
                Map.of("username", commercialUsername));

        long layerConsumptionCount = (agencyId == null || commercialUsername == null || commercialUsername.isBlank()) ? 0L : queryLong("""
                SELECT COUNT(*) FROM commercial_stock_layer_consumption c
                JOIN commercial_stock_ledger_entry e ON e.id = c.movement_id
                WHERE e.commercial_username = :username AND e.agency_id = :agencyId
                """, Map.of("username", commercialUsername, "agencyId", agencyId));

        return Map.of(
                "credit", credit,
                "timelineCount", timelineCount,
                "timelineSum", timelineSum,
                "clientAccountBalance", clientAccountBalance,
                "creditCountForClient", creditCountForClient,
                "commercialCashEntryCount", commercialCashEntryCount,
                "commercialCashEntrySum", commercialCashEntrySum,
                "debtCount", debtCount,
                "debtRemainingSum", debtRemainingSum,
                "layerConsumptionCount", layerConsumptionCount);
    }

    public Map<String, Object> snapshotTontine(Long sessionId, Long memberId, Long clientId, Long packId) {
        Map<String, Object> session = sessionId == null ? Map.of() : queryOneOrEmpty(
                "SELECT id, year, status, kind FROM tontine_session WHERE id = :id",
                Map.of("id", sessionId));
        Map<String, Object> member = memberId == null ? Map.of() : queryOneOrEmpty("""
                SELECT id, total_contribution, society_share, available_contribution, delivery_status, tontine_pack_id
                FROM tontine_member WHERE id = :id
                """, Map.of("id", memberId));
        long collectionCount = memberId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM tontine_collection WHERE tontine_member_id = :id",
                Map.of("id", memberId));
        BigDecimal collectionSum = memberId == null ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM tontine_collection WHERE tontine_member_id = :id",
                Map.of("id", memberId));
        long deliveryCount = memberId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM tontine_delivery WHERE tontine_member_id = :id",
                Map.of("id", memberId));
        Map<String, Object> pack = packId == null ? Map.of() : queryOneOrEmpty(
                "SELECT id, quota, enrolled_count, status, pack_price FROM tontine_pack WHERE id = :id",
                Map.of("id", packId));
        long accountMovementCount = clientId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM client_account_movement WHERE client_id = :id",
                Map.of("id", clientId));
        BigDecimal accountMovementSum = clientId == null ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM client_account_movement WHERE client_id = :id",
                Map.of("id", clientId));

        return Map.of(
                "session", session,
                "member", member,
                "collectionCount", collectionCount,
                "collectionSum", collectionSum,
                "deliveryCount", deliveryCount,
                "pack", pack,
                "accountMovementCount", accountMovementCount,
                "accountMovementSum", accountMovementSum);
    }

    public Map<String, Object> snapshotFinance(Long agencyId, String businessDate) {
        LocalDate date = businessDate != null && !businessDate.isBlank() ? LocalDate.parse(businessDate) : null;
        Map<String, Object> financeDay = (agencyId == null || date == null) ? Map.of() : queryOneOrEmpty("""
                SELECT id, status, business_date FROM finance_day
                WHERE agency_id = :agencyId AND business_date = :date
                """, Map.of("agencyId", agencyId, "date", Date.valueOf(date)));
        long treasuryCount = agencyId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM treasury_movement WHERE agency_id = :agencyId",
                Map.of("agencyId", agencyId));
        BigDecimal treasurySum = agencyId == null ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM treasury_movement WHERE agency_id = :agencyId",
                Map.of("agencyId", agencyId));
        long depositCount = agencyId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM finance_deposit WHERE agency_id = :agencyId",
                Map.of("agencyId", agencyId));
        long expenseCount = agencyId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM expense WHERE agency_id = :agencyId",
                Map.of("agencyId", agencyId));
        BigDecimal expenseSum = agencyId == null ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM expense WHERE agency_id = :agencyId",
                Map.of("agencyId", agencyId));

        return Map.of(
                "financeDay", financeDay,
                "treasuryCount", treasuryCount,
                "treasurySum", treasurySum,
                "depositCount", depositCount,
                "expenseCount", expenseCount,
                "expenseSum", expenseSum);
    }

    public Map<String, Object> snapshotPayroll(Long runId, Long staffMemberId, String commercialUsername) {
        Map<String, Object> run = runId == null ? Map.of() : queryOneOrEmpty("""
                SELECT id, status, staff_count, total_gross, total_deductions, total_net, total_paid
                FROM payroll_run WHERE id = :id
                """, Map.of("id", runId));
        long payslipCount = runId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM payroll_payslip WHERE payroll_run_id = :id",
                Map.of("id", runId));
        long payrollTreasuryCount = queryLong(
                "SELECT COUNT(*) FROM treasury_movement WHERE nature LIKE 'PAYROLL_%'",
                Map.of());
        long contractCount = staffMemberId == null ? 0L : queryLong(
                "SELECT COUNT(*) FROM staff_contract WHERE staff_member_id = :id",
                Map.of("id", staffMemberId));
        BigDecimal debtRemainingSum = (commercialUsername == null || commercialUsername.isBlank()) ? BigDecimal.ZERO : queryBigDecimal(
                "SELECT COALESCE(SUM(remaining_amount), 0) FROM debt_document WHERE holder_username = :username",
                Map.of("username", commercialUsername));

        return Map.of(
                "run", run,
                "payslipCount", payslipCount,
                "payrollTreasuryCount", payrollTreasuryCount,
                "contractCount", contractCount,
                "debtRemainingSum", debtRemainingSum);
    }

    public Map<String, Object> snapshotClient(Long clientId) {
        Map<String, Object> client = queryOneOrEmpty("""
                SELECT id, activation_status, active_cycle_year, phone_verified_with_client, agency_id
                FROM client WHERE id = :id
                """, Map.of("id", clientId));
        long statusHistoryCount = queryLong(
                "SELECT COUNT(*) FROM client_status_history WHERE client_id = :id",
                Map.of("id", clientId));
        long activeCreditCount = queryLong("""
                SELECT COUNT(*) FROM credit
                WHERE client_id = :id AND status NOT IN ('SOLDE', 'CANCELLED', 'CLOSED')
                """, Map.of("id", clientId));
        long tontineMemberCount = queryLong(
                "SELECT COUNT(*) FROM tontine_member WHERE client_id = :id",
                Map.of("id", clientId));

        return Map.of(
                "client", client,
                "statusHistoryCount", statusHistoryCount,
                "activeCreditCount", activeCreditCount,
                "tontineMemberCount", tontineMemberCount);
    }

    private Map<String, Object> queryOneOrEmpty(String sql, Map<String, Object> params) {
        var spec = jdbc.sql(sql);
        for (var e : params.entrySet()) {
            spec = spec.param(e.getKey(), e.getValue());
        }
        List<Map<String, Object>> rows = spec.query().listOfRows();
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    private long queryLong(String sql, Map<String, Object> params) {
        var spec = jdbc.sql(sql);
        for (var e : params.entrySet()) {
            spec = spec.param(e.getKey(), e.getValue());
        }
        Long value = spec.query(Long.class).optional().orElse(0L);
        return value != null ? value : 0L;
    }

    private BigDecimal queryBigDecimal(String sql, Map<String, Object> params) {
        var spec = jdbc.sql(sql);
        for (var e : params.entrySet()) {
            spec = spec.param(e.getKey(), e.getValue());
        }
        BigDecimal value = spec.query(BigDecimal.class).optional().orElse(BigDecimal.ZERO);
        return value != null ? value : BigDecimal.ZERO;
    }

    private static long getLong(Map<String, Object> row, String key, long fallback) {
        Object v = row.get(key);
        if (v instanceof Number n) {
            return n.longValue();
        }
        return fallback;
    }
}
