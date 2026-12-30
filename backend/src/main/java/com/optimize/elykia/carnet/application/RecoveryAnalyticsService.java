package com.optimize.elykia.carnet.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.domain.RecoveryFieldDayPlan;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryFieldDayPlanRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryFieldVisitRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerOperationRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryPaymentPromiseRepository;
import com.optimize.elykia.carnet.web.dto.CarnetEcartItemDto;
import com.optimize.elykia.carnet.web.dto.RecoveryAnalyticsDtos.*;
import com.optimize.elykia.sale.application.CreditLateService;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.LateType;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.CreditLateDTO;
import com.optimize.elykia.shared.security.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecoveryAnalyticsService {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};

    private final CreditLateService creditLateService;
    private final CreditRepository creditRepository;
    private final CarnetEcartDecisionService ecartService;
    private final RecoveryPaymentPromiseRepository promiseRepository;
    private final RecoveryFieldDayPlanRepository planRepository;
    private final RecoveryFieldVisitRepository visitRepository;
    private final RecoveryManagerOperationRepository operationRepository;
    private final UserService userService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AgingSummaryView getAgingSummary(String commercialUsername, String locality) {
        List<CreditLateDTO> delai = creditLateService.getLateCredits(
                        trimToNull(commercialUsername), null, trimToNull(locality))
                .stream()
                .filter(c -> c.getLateType() == LateType.DELAI)
                .toList();

        int[] counts = new int[5];
        BigDecimal[] amounts = new BigDecimal[]{
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        };

        BigDecimal totalAmount = BigDecimal.ZERO;
        for (CreditLateDTO c : delai) {
            long days = Math.max(1L, c.getLateDaysDelai());
            BigDecimal rem = money(c.getTotalAmountRemaining());
            int idx = bucketIndex(days);
            counts[idx]++;
            amounts[idx] = amounts[idx].add(rem);
            totalAmount = totalAmount.add(rem);
        }

        List<AgingBucketView> buckets = List.of(
                buildBucket("D1_7", "1 à 7 jours", 1, 7, counts[0], amounts[0], totalAmount),
                buildBucket("D8_30", "8 à 30 jours", 8, 30, counts[1], amounts[1], totalAmount),
                buildBucket("D31_60", "31 à 60 jours", 31, 60, counts[2], amounts[2], totalAmount),
                buildBucket("D61_90", "61 à 90 jours", 61, 90, counts[3], amounts[3], totalAmount),
                buildBucket("D90_PLUS", "Plus de 90 jours", 91, null, counts[4], amounts[4], totalAmount)
        );

        return new AgingSummaryView(delai.size(), totalAmount, buckets);
    }

    /**
     * Pré-recouvrement (Décision 2A) : crédits INPROGRESS non encore échus mais à risque
     * (échéance dans <= horizonDays jours avec taux payé < minPaidRatioPercent).
     * Visites préventives, appels, promesses et contrôles carnet uniquement (pas d'encaissement RM).
     */
    public List<PreDelinquencyItemView> getPreDelinquency(String commercialUsername, int horizonDays, double maxPaidRatioPercent) {
        int safeHorizon = Math.max(1, Math.min(horizonDays, 60));
        double safeThreshold = Math.max(10.0, Math.min(maxPaidRatioPercent, 99.0));
        LocalDate today = LocalDate.now(clock);
        LocalDate cutoff = today.plusDays(safeHorizon);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        String commercialFilter = trimToNull(commercialUsername);

        List<PreDelinquencyItemView> result = new ArrayList<>();
        int pageNumber = 0;
        Page<Credit> page;
        do {
            page = agencyId != null
                    ? creditRepository.findByStatusAndAgencyId(CreditStatus.INPROGRESS, agencyId, PageRequest.of(pageNumber, 500))
                    : creditRepository.findByStatus(CreditStatus.INPROGRESS, PageRequest.of(pageNumber, 500));
            for (Credit c : page.getContent()) {
                if (agencyId != null && (c.getAgencyId() == null || !agencyId.equals(c.getAgencyId()))) {
                    continue;
                }
            if (commercialFilter != null && !commercialFilter.equalsIgnoreCase(c.getCollector())) {
                continue;
            }
            LocalDate expectedEnd = c.getExpectedEndDate();
            if (expectedEnd == null || expectedEnd.isBefore(today) || expectedEnd.isAfter(cutoff)) {
                continue;
            }
            double total = c.getTotalAmount() != null ? c.getTotalAmount() : 0.0;
            double paid = c.getTotalAmountPaid() != null ? c.getTotalAmountPaid() : 0.0;
            double remaining = c.getTotalAmountRemaining() != null ? c.getTotalAmountRemaining() : Math.max(0.0, total - paid);
            if (remaining <= 0 || total <= 0) {
                continue;
            }
            double paidRatio = (paid * 100.0) / total;
            if (paidRatio >= safeThreshold) {
                continue;
            }
            long daysToDue = ChronoUnit.DAYS.between(today, expectedEnd);
            String reason = String.format("Échéance dans %d j · payé %.0f%% (< %.0f%%)", daysToDue, paidRatio, safeThreshold);
            result.add(new PreDelinquencyItemView(
                    c.getId(),
                    c.getReference(),
                    c.getClient() != null ? c.getClient().getFullName() : "",
                    c.getClient() != null ? c.getClient().getPhone() : null,
                    c.getClient() != null ? c.getClient().getQuarter() : null,
                    c.getCollector(),
                    expectedEnd,
                    daysToDue,
                    money(total),
                    money(paid),
                    money(remaining),
                    round1(paidRatio),
                    reason
            ));
            }
            pageNumber++;
        } while (page.hasNext());

        result.sort(Comparator.comparingLong(PreDelinquencyItemView::daysToDue)
                .thenComparing(PreDelinquencyItemView::remainingAmount, Comparator.reverseOrder()));
        return result;
    }

    public RiskMatrixView getRiskMatrix() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        List<CreditLateDTO> delai = creditLateService.getLateCredits(null, null, null).stream()
                .filter(c -> c.getLateType() == LateType.DELAI)
                .toList();

        Map<String, Integer> pendingEcartsByCommercial = new HashMap<>();
        for (CarnetEcartItemDto item : ecartService.listPendingForBoard(null)) {
            String com = StringUtils.hasText(item.getCommercialUsername()) ? item.getCommercialUsername() : "Inconnu";
            pendingEcartsByCommercial.merge(com, 1, Integer::sum);
        }

        Map<String, Long> brokenPromisesByCommercial = new HashMap<>();
        for (Object[] row : promiseRepository.countBrokenByCommercial(agencyId)) {
            String com = row[0] != null ? row[0].toString() : "Inconnu";
            long count = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            brokenPromisesByCommercial.put(com, count);
        }

        Map<String, int[]> comCounts = new LinkedHashMap<>();
        Map<String, BigDecimal> comAmounts = new LinkedHashMap<>();
        Map<String, int[]> quarterCounts = new LinkedHashMap<>();
        Map<String, BigDecimal> quarterAmounts = new LinkedHashMap<>();

        for (CreditLateDTO c : delai) {
            String com = StringUtils.hasText(c.getCollector()) ? c.getCollector() : "Inconnu";
            String quarter = StringUtils.hasText(c.getClientQuarter()) ? c.getClientQuarter() : "Non renseigné";
            BigDecimal rem = money(c.getTotalAmountRemaining());

            comCounts.computeIfAbsent(com, k -> new int[1])[0]++;
            comAmounts.merge(com, rem, BigDecimal::add);

            quarterCounts.computeIfAbsent(quarter, k -> new int[1])[0]++;
            quarterAmounts.merge(quarter, rem, BigDecimal::add);
        }

        List<RiskMatrixRowView> byCommercial = comAmounts.entrySet().stream()
                .map(e -> new RiskMatrixRowView(
                        e.getKey(),
                        e.getKey(),
                        comCounts.getOrDefault(e.getKey(), new int[1])[0],
                        e.getValue(),
                        pendingEcartsByCommercial.getOrDefault(e.getKey(), 0),
                        brokenPromisesByCommercial.getOrDefault(e.getKey(), 0L)
                ))
                .sorted(Comparator.comparing(RiskMatrixRowView::lateRemainingAmount, Comparator.reverseOrder()))
                .toList();

        List<RiskMatrixRowView> byQuarter = quarterAmounts.entrySet().stream()
                .map(e -> new RiskMatrixRowView(
                        e.getKey(),
                        e.getKey(),
                        quarterCounts.getOrDefault(e.getKey(), new int[1])[0],
                        e.getValue(),
                        0,
                        0L
                ))
                .sorted(Comparator.comparing(RiskMatrixRowView::lateRemainingAmount, Comparator.reverseOrder()))
                .toList();

        return new RiskMatrixView(byCommercial, byQuarter);
    }

    public Page<TourHistoryItemView> getTourHistory(String rmUsername, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        String scopedRm = resolveRmScope(rmUsername);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return planRepository.searchHistory(agencyId, scopedRm, startDate, endDate, pageable)
                .map(plan -> toTourHistoryItem(plan, agencyId));
    }

    private TourHistoryItemView toTourHistoryItem(RecoveryFieldDayPlan plan, Long agencyId) {
        long visits = visitRepository.countDistinctCreditsVisitedOnDate(
                agencyId, plan.getRecoveryManagerUsername(), plan.getPlanDate());
        Integer ops = operationRepository.countOperations(
                plan.getPlanDate(), plan.getPlanDate(), plan.getRecoveryManagerUsername(), null, agencyId);
        Double collected = operationRepository.sumAmountCollected(
                plan.getPlanDate(), plan.getPlanDate(), plan.getRecoveryManagerUsername(), null, agencyId);
        return new TourHistoryItemView(
                plan.getId(),
                plan.getPlanDate(),
                plan.getRecoveryManagerUsername(),
                plan.getStatus(),
                parseList(plan.getCommercialUsernamesJson()),
                parseList(plan.getQuartersJson()),
                visits,
                ops != null ? ops : 0,
                money(collected)
        );
    }

    private List<String> parseList(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, STRING_LIST);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String resolveRmScope(String requestedRm) {
        User user = userService.getCurrentUser();
        if (user != null && user.is(UserProfilConstant.RECOVERY_MANAGER)
                && !user.is(UserProfilConstant.ADMIN)
                && !user.is(UserProfilConstant.GESTIONNAIRE)
                && !user.is(UserProfilConstant.SU)) {
            return user.getUsername();
        }
        return trimToNull(requestedRm);
    }

    private static int bucketIndex(long days) {
        if (days <= 7) return 0;
        if (days <= 30) return 1;
        if (days <= 60) return 2;
        if (days <= 90) return 3;
        return 4;
    }

    private static AgingBucketView buildBucket(String code, String label, int min, Integer max,
                                               int count, BigDecimal amount, BigDecimal total) {
        double share = total.compareTo(BigDecimal.ZERO) > 0
                ? round1(amount.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP).doubleValue())
                : 0.0;
        return new AgingBucketView(code, label, min, max, count, amount, share);
    }

    private static BigDecimal money(Double val) {
        return BigDecimal.valueOf(val != null ? val : 0.0).setScale(2, RoundingMode.HALF_UP);
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
