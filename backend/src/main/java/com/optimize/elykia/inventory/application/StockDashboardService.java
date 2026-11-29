package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.domain.PurchaseOrder;
import com.optimize.elykia.inventory.domain.PurchaseOrderStatus;
import com.optimize.elykia.inventory.domain.StockCountStatus;
import com.optimize.elykia.inventory.domain.StockPeriodStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleStockLotRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.PurchaseOrderRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockPeriodRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockTransferRepository;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tableau de bord du stock (maquette 01) : côté magasin. Les demandes de sortie et les retours, portés par le
 * module {@code commercialstock}, sont lus par l'écran sur leurs propres compteurs (le module inventaire ne
 * dépend pas de lui).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockDashboardService {

    public static final List<String> PERIODS = List.of("TODAY", "WEEK", "MONTH", "YEAR");
    private static final EnumSet<PurchaseOrderStatus> AWAITED_ORDERS =
            EnumSet.of(PurchaseOrderStatus.SENT, PurchaseOrderStatus.PARTIALLY_RECEIVED);
    private static final EnumSet<StockCountStatus> OPEN_COUNTS =
            EnumSet.of(StockCountStatus.PLANNED, StockCountStatus.COUNTING, StockCountStatus.REVIEW, StockCountStatus.APPROVED);

    private final StockV2QueryService queryService;
    private final ArticleStockLotRepository lotRepository;
    private final WarehouseStockLedgerEntryRepository ledgerRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final StockReceptionRepository receptionRepository;
    private final WarehouseStockTransferRepository transferRepository;
    private final StockCountRepository countRepository;
    private final StockAdjustmentRepository adjustmentRepository;
    private final StockPeriodRepository periodRepository;
    private final AgencyRepository agencyRepository;

    public record AwaitedOrder(Long id, String reference, String supplierName, LocalDate orderDate, String status) {
    }

    public record Attention(
            long outOfStock, long reorder, long dormant, long quarantineUnits,
            long receptionsToValidate, long awaitedOrders, List<AwaitedOrder> nextOrders, double pendingOrderedValue,
            long transfersInTransit, long transferUnitsInTransit, long openCounts,
            long adjustmentsToApprove, double adjustmentsValue, boolean previousMonthClosed, String previousMonth) {
    }

    public record Location(long available, long reserved, long inTransit, long quarantine, double warehouseValue,
                           double inTransitValue) {
    }

    public record MonthFlow(String month, double entries, double releases) {
    }

    public record PeriodFlow(String period, LocalDate from, LocalDate to, long entriesQty, long releasesQty,
                             double entriesValue, double releasesValue, long movements) {
    }

    public record AgencyRow(Long agencyId, String agencyName, double warehouseValue, long articles, long onHand,
                            long outOfStock, long reorder, long quarantine, boolean previousMonthClosed) {
    }

    public record Dashboard(Long agencyId, String agencyName, LocalDate today, Attention attention, Location location,
                            PeriodFlow periodFlow, List<MonthFlow> months, List<AgencyRow> agencies) {
    }

    public Dashboard dashboard(Long requestedAgencyId, String period) {
        Long contextAgency = AgencyContext.getCurrentAgencyId();
        Long agencyId = contextAgency != null ? contextAgency : requestedAgencyId;
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        YearMonth previous = YearMonth.from(today).minusMonths(1);

        StockV2QueryService.PositionsSummaryDto summary = queryService.summarizePositionsInScope(agencyId, null, null, null);
        Map<Long, Double> valueByAgency = new HashMap<>();
        for (Object[] row : lotRepository.openValuationByAgency()) {
            if (row[0] != null) {
                valueByAgency.put(((Number) row[0]).longValue(), ((Number) row[1]).doubleValue());
            }
        }
        double warehouseValue = agencyId != null
                ? valueByAgency.getOrDefault(agencyId, 0.0)
                : valueByAgency.values().stream().mapToDouble(Double::doubleValue).sum();

        Object[] transit = first(transferRepository.inTransitTotals(agencyId), 3);
        Object[] adjustments = first(adjustmentRepository.submittedTotals(agencyId), 2);
        long receptionsToValidate = 0;
        for (Object[] row : receptionRepository.countByStatus(agencyId)) {
            // Réceptions soumises, en attente de validation par le responsable
            if (row[0] != null && "DRAFT".equals(row[0].toString())) {
                receptionsToValidate += num(row[2]);
            }
        }
        List<AwaitedOrder> nextOrders = purchaseOrderRepository.findAwaiting(agencyId, AWAITED_ORDERS, PageRequest.of(0, 3))
                .stream().map(this::toAwaited).toList();
        Double pendingValue = purchaseOrderRepository.sumPendingOrderedValue(agencyId, List.copyOf(AWAITED_ORDERS));

        Attention attention = new Attention(
                summary.outOfStockCount(), summary.reorderCount(), summary.dormantCount(), summary.totalQuarantine(),
                receptionsToValidate, purchaseOrderRepository.countByStatuses(agencyId, AWAITED_ORDERS), nextOrders,
                pendingValue != null ? pendingValue : 0.0,
                num(transit[0]), num(transit[1]), countRepository.countOpen(agencyId, OPEN_COUNTS),
                num(adjustments[0]), dbl(adjustments[1]),
                previousMonthClosed(agencyId, previous), previous.toString());

        Location location = new Location(summary.totalAvailable(), summary.totalReserved(), summary.totalInTransit(),
                summary.totalQuarantine(), warehouseValue, dbl(transit[2]));

        return new Dashboard(agencyId, agencyId != null ? agencyName(agencyId) : null, today, attention, location,
                periodFlow(agencyId, period, today), months(agencyId, today),
                agencyId != null ? List.of() : agencies(valueByAgency, previous));
    }

    // ------------------------------------------------------------------ Blocs

    PeriodFlow periodFlow(Long agencyId, String period, LocalDate today) {
        String p = period == null || period.isBlank() ? "MONTH" : period.trim().toUpperCase(Locale.ROOT);
        LocalDate from = switch (p) {
            case "TODAY" -> today;
            case "WEEK" -> today.minusDays(6);
            case "MONTH" -> today.withDayOfMonth(1);
            case "YEAR" -> today.minusMonths(11).withDayOfMonth(1);
            default -> throw new CustomValidationException("Période inconnue : " + period);
        };
        StockV2QueryService.LedgerSummaryDto s = queryService.summarizeLedgerInScope(agencyId, null, null, null, null, from, today);
        return new PeriodFlow(p, from, today, s.totalEntriesQty(), s.totalReleasesQty(), s.totalEntriesValue(),
                s.totalReleasesValue(), s.totalMovements());
    }

    /** Six derniers mois, mois courant compris, y compris les mois sans mouvement. */
    List<MonthFlow> months(Long agencyId, LocalDate today) {
        YearMonth current = YearMonth.from(today);
        YearMonth first = current.minusMonths(5);
        Map<YearMonth, double[]> byMonth = new HashMap<>();
        for (Object[] row : ledgerRepository.monthlyFlows(agencyId, first.atDay(1))) {
            YearMonth ym = YearMonth.of((int) num(row[0]), (int) num(row[1]));
            byMonth.put(ym, new double[]{dbl(row[2]), Math.abs(dbl(row[3]))});
        }
        List<MonthFlow> months = new ArrayList<>();
        for (YearMonth ym = first; !ym.isAfter(current); ym = ym.plusMonths(1)) {
            double[] v = byMonth.getOrDefault(ym, new double[2]);
            months.add(new MonthFlow(ym.toString(), v[0], v[1]));
        }
        return months;
    }

    private List<AgencyRow> agencies(Map<Long, Double> valueByAgency, YearMonth previous) {
        List<AgencyRow> rows = new ArrayList<>();
        for (Agency agency : agencyRepository.findAllByActiveTrue()) {
            StockV2QueryService.PositionsSummaryDto s = queryService.summarizePositionsInScope(agency.getId(), null, null, null);
            rows.add(new AgencyRow(agency.getId(), agency.getName(), valueByAgency.getOrDefault(agency.getId(), 0.0),
                    s.totalArticles(), s.totalOnHand(), s.outOfStockCount(), s.reorderCount(), s.totalQuarantine(),
                    previousMonthClosed(agency.getId(), previous)));
        }
        rows.sort((a, b) -> Double.compare(b.warehouseValue(), a.warehouseValue()));
        return rows;
    }

    private boolean previousMonthClosed(Long agencyId, YearMonth month) {
        if (agencyId == null) {
            // Toutes les agences : la clôture est faite quand aucune agence active ne manque à l'appel
            return agencyRepository.findAllByActiveTrue().stream()
                    .allMatch(a -> previousMonthClosed(a.getId(), month));
        }
        return periodRepository.existsByAgencyIdAndPeriodYearAndPeriodMonthAndStatus(
                agencyId, month.getYear(), month.getMonthValue(), StockPeriodStatus.CLOSED);
    }

    private AwaitedOrder toAwaited(PurchaseOrder po) {
        return new AwaitedOrder(po.getId(), po.getReference(), po.getSupplier() != null ? po.getSupplier().getName() : null,
                po.getOrderDate(), po.getStatus() != null ? po.getStatus().name() : null);
    }

    private String agencyName(Long agencyId) {
        return agencyRepository.findById(agencyId).map(Agency::getName).orElse(null);
    }

    private static Object[] first(List<Object[]> rows, int size) {
        return rows == null || rows.isEmpty() || rows.get(0) == null ? new Object[size] : rows.get(0);
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private static double dbl(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0.0;
    }
}
