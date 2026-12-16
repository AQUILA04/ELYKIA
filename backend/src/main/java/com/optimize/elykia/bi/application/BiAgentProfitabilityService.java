package com.optimize.elykia.bi.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.bi.domain.CommercialPerformance;
import com.optimize.elykia.bi.infrastructure.persistence.CommercialPerformanceRepository;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rentabilité par agent (RG-51, RG-52, PU-19) : ventes, recouvrements et marge générés sur la période,
 * rapprochés du coût variable de rémunération (commissions nettes), avec classement des agents.
 * <p>
 * Le coût fixe (salaire de base) n'est pas rattaché à un identifiant commercial : il reste visible dans
 * le livre de paie consolidé.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BiAgentProfitabilityService {

    private final CommercialPerformanceRepository performanceRepository;
    private final PayrollReportingApi payrollReportingApi;

    public List<AgentProfitability> ranking(LocalDate from, LocalDate to, Long agencyId) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new CustomValidationException("La période est invalide.");
        }
        Map<String, double[]> performance = new LinkedHashMap<>(); // [ventes, recouvré, marge]
        for (CommercialPerformance p : performanceRepository.findTopPerformersByPeriod(from, to)) {
            String key = key(p);
            if (key == null) {
                continue;
            }
            double[] acc = performance.computeIfAbsent(key, k -> new double[3]);
            acc[0] += nz(p.getTotalSalesAmount());
            acc[1] += nz(p.getTotalCollected());
            acc[2] += nz(p.getTotalProfit());
        }
        Map<String, PayrollReportingApi.AgentVariableCost> costs = new HashMap<>();
        for (PayrollReportingApi.AgentVariableCost c : payrollReportingApi.variableCostByCommercial(from, to, agencyId)) {
            costs.put(c.commercialUsername().toLowerCase(), c);
        }

        // Les performances stockées ne portent pas l'agence : en périmètre agence, on ne retient que les
        // commerciaux de cette agence (ceux qui ont une rémunération variable dans son périmètre).
        boolean agencyScoped = agencyId != null || AgencyContext.getCurrentAgencyId() != null;
        if (agencyScoped) {
            performance.keySet().retainAll(costs.keySet());
        }
        java.util.Set<String> keys = new java.util.LinkedHashSet<>(performance.keySet());
        keys.addAll(costs.keySet());

        List<AgentProfitability> rows = keys.stream().map(k -> {
            double[] perf = performance.getOrDefault(k, new double[3]);
            PayrollReportingApi.AgentVariableCost cost = costs.get(k);
            BigDecimal variableCost = cost == null ? BigDecimal.ZERO : cost.variableCost();
            BigDecimal margin = money(perf[2]);
            BigDecimal contribution = margin.subtract(variableCost);
            BigDecimal ratio = variableCost.signum() == 0
                    ? null
                    : margin.divide(variableCost, 2, RoundingMode.HALF_UP);
            return new AgentProfitability(0, k, money(perf[0]), money(perf[1]), margin, variableCost,
                    contribution, ratio);
        }).sorted(Comparator.comparing(AgentProfitability::netContribution).reversed()).toList();

        java.util.ArrayList<AgentProfitability> ranked = new java.util.ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            AgentProfitability r = rows.get(i);
            ranked.add(new AgentProfitability(i + 1, r.commercialUsername(), r.salesAmount(), r.collectedAmount(),
                    r.generatedMargin(), r.variableCost(), r.netContribution(), r.marginToCostRatio()));
        }
        return ranked;
    }

    private static String key(CommercialPerformance p) {
        String v = p.getCommercialUsername() != null ? p.getCommercialUsername() : p.getCollector();
        return v == null ? null : v.toLowerCase();
    }

    private static double nz(Double v) {
        return v == null ? 0.0 : v;
    }

    private static BigDecimal money(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    public record AgentProfitability(
            int rank,
            String commercialUsername,
            BigDecimal salesAmount,
            BigDecimal collectedAmount,
            BigDecimal generatedMargin,
            BigDecimal variableCost,
            BigDecimal netContribution,
            BigDecimal marginToCostRatio) {
    }
}
