package com.optimize.elykia.bi.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.bi.infrastructure.persistence.BiCreditQueryRepository;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    private final BiCreditQueryRepository creditQueryRepository;
    private final PayrollReportingApi payrollReportingApi;

    public List<AgentProfitability> ranking(LocalDate from, LocalDate to, Long agencyId) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new CustomValidationException("La période est invalide.");
        }
        // La lecture paie passe en premier : elle refuse l'accès à une autre agence que la sienne.
        Map<String, BigDecimal> costs = new HashMap<>();
        for (PayrollReportingApi.AgentVariableCost c : payrollReportingApi.variableCostByCommercial(from, to, agencyId)) {
            costs.merge(c.commercialUsername().toLowerCase(), c.variableCost(), BigDecimal::add);
        }
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        Long scope = currentAgency != null ? currentAgency : agencyId;

        // Calcul à la source : les instantanés commercial_performance (hebdo et mensuels) se chevauchent.
        Map<String, double[]> performance = new LinkedHashMap<>(); // [ventes, recouvré, marge]
        for (Object[] row : creditQueryRepository.sumSalesByAgent(from, to, scope)) {
            double[] acc = performance.computeIfAbsent((String) row[0], k -> new double[3]);
            acc[0] += nz(row[1]);
            acc[2] += nz(row[2]);
        }
        for (Object[] row : creditQueryRepository.sumCollectionsByAgent(from, to, scope)) {
            performance.computeIfAbsent((String) row[0], k -> new double[3])[1] += nz(row[1]);
        }
        Set<String> keys = new LinkedHashSet<>(performance.keySet());
        keys.addAll(costs.keySet());

        List<AgentProfitability> rows = keys.stream().map(k -> {
            double[] perf = performance.getOrDefault(k, new double[3]);
            BigDecimal variableCost = costs.get(k);
            BigDecimal margin = money(perf[2]);
            BigDecimal contribution = variableCost == null ? null : margin.subtract(variableCost);
            BigDecimal ratio = variableCost == null || variableCost.signum() == 0
                    ? null
                    : margin.divide(variableCost, 2, RoundingMode.HALF_UP);
            return new AgentProfitability(0, k, money(perf[0]), money(perf[1]), margin, variableCost,
                    contribution, ratio);
        }).sorted(Comparator.comparing(
                (AgentProfitability row) -> row.netContribution() == null
                        ? row.generatedMargin()
                        : row.netContribution(),
                Comparator.nullsLast(Comparator.reverseOrder()))).toList();

        List<AgentProfitability> ranked = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            AgentProfitability r = rows.get(i);
            ranked.add(new AgentProfitability(i + 1, r.commercialUsername(), r.salesAmount(), r.collectedAmount(),
                    r.generatedMargin(), r.variableCost(), r.netContribution(), r.marginToCostRatio()));
        }
        return ranked;
    }

    private static double nz(Object v) {
        return v == null ? 0.0 : ((Number) v).doubleValue();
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
