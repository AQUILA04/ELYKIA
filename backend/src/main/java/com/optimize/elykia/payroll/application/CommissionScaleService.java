package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollCalcMode;
import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import com.optimize.elykia.payroll.domain.PayrollRoleScale;
import com.optimize.elykia.payroll.domain.PayrollScaleHistory;
import com.optimize.elykia.payroll.domain.PayrollScaleRule;
import com.optimize.elykia.payroll.domain.PayrollScaleStatus;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollContractRateOverrideRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollRoleScaleRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollScaleHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommissionScaleService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final PayrollRoleScaleRepository scaleRepository;
    private final PayrollContractRateOverrideRepository overrideRepository;
    private final PayrollScaleHistoryRepository historyRepository;
    private final StaffDirectoryService staffDirectoryService;
    private final UserService userService;
    private final Clock clock;

    public List<PayrollRoleScale> search(Long agencyId, String jobRoleCode, PayrollScaleStatus status) {
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        return scaleRepository.search(scopedAgency,
                StringUtils.hasText(jobRoleCode) ? jobRoleCode.trim() : null, status);
    }

    public PayrollRoleScale getById(Long id) {
        PayrollRoleScale scale = scaleRepository.findById(id)
                .filter(s -> s.getState() != State.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Barème de commission introuvable."));
        if (scale.getAgencyId() != null) {
            staffDirectoryService.assertAgencyAccess(scale.getAgencyId());
        }
        return scale;
    }

    public Optional<PayrollRoleScale> resolveEffectiveScale(String jobRoleCode, Long agencyId, LocalDate onDate) {
        LocalDate date = onDate != null ? onDate : LocalDate.now(clock);
        List<PayrollRoleScale> candidates = scaleRepository.findApplicableScales(jobRoleCode, agencyId, date);
        return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0));
    }

    @Transactional
    public PayrollRoleScale createDraft(ScaleWriteCommand cmd) {
        if (!StringUtils.hasText(cmd.code()) || !StringUtils.hasText(cmd.name()) || !StringUtils.hasText(cmd.jobRoleCode())) {
            throw new CustomValidationException("Le code, le libellé et le poste métier du barème sont obligatoires.");
        }
        String code = cmd.code().trim().toUpperCase();
        if (scaleRepository.existsByCodeIgnoreCase(code)) {
            throw new CustomValidationException("Un barème porte déjà le code " + code + ".");
        }
        if (cmd.effectiveFrom() == null) {
            throw new CustomValidationException("La date d'effet du barème est obligatoire.");
        }
        if (cmd.effectiveTo() != null && cmd.effectiveTo().isBefore(cmd.effectiveFrom())) {
            throw new CustomValidationException("La date de fin d'effet ne peut pas précéder la date de début.");
        }
        if (cmd.lateGraceDays() != null && cmd.lateGraceDays() < 0) {
            throw new CustomValidationException("Le délai de tolérance ne peut pas être négatif.");
        }
        Long targetAgency = staffDirectoryService.resolveAgencyScope(cmd.agencyId());

        PayrollRoleScale scale = new PayrollRoleScale();
        scale.setCode(code);
        scale.setName(cmd.name().trim());
        scale.setJobRoleCode(cmd.jobRoleCode().trim());
        scale.setAgencyId(targetAgency);
        scale.setVersionNumber(1);
        scale.setEffectiveFrom(cmd.effectiveFrom());
        scale.setEffectiveTo(cmd.effectiveTo());
        scale.setStatus(PayrollScaleStatus.DRAFT);
        scale.setNotes(cmd.notes());
        scale.setLateGraceDays(cmd.lateGraceDays());
        scale.setState(State.ENABLED);

        if (cmd.rules() != null) {
            if (cmd.rules().stream().map(RuleWriteCommand::activityType).distinct().count() != cmd.rules().size()) {
                throw new CustomValidationException("Un barème ne porte qu'un seul taux par activité.");
            }
            for (RuleWriteCommand r : cmd.rules()) {
                scale.addRule(toRuleEntity(r));
            }
        }
        PayrollRoleScale saved = scaleRepository.save(scale);
        recordHistory(saved.getId(), "CREATED", "Création brouillon " + saved.getCode());
        return saved;
    }

    @Transactional
    public PayrollRoleScale activate(Long scaleId) {
        PayrollRoleScale scale = getById(scaleId);
        if (scale.getStatus() == PayrollScaleStatus.ACTIVE) {
            return scale;
        }
        if (scale.getRules() == null || scale.getRules().isEmpty()) {
            throw new CustomValidationException("Impossible d'activer un barème sans aucune règle.");
        }
        scale.setStatus(PayrollScaleStatus.ACTIVE);
        PayrollRoleScale saved = scaleRepository.save(scale);
        recordHistory(saved.getId(), "ACTIVATED", "Activation du barème " + saved.getCode());
        return saved;
    }

    @Transactional
    public PayrollRoleScale archive(Long scaleId) {
        PayrollRoleScale scale = getById(scaleId);
        scale.setStatus(PayrollScaleStatus.ARCHIVED);
        PayrollRoleScale saved = scaleRepository.save(scale);
        recordHistory(saved.getId(), "ARCHIVED", "Archivage du barème " + saved.getCode());
        return saved;
    }

    @Transactional
    public PayrollContractRateOverride saveOverride(OverrideWriteCommand cmd) {
        if (cmd.staffContractId() == null || cmd.activityType() == null || cmd.effectiveFrom() == null) {
            throw new CustomValidationException("Contrat, activité et date d'effet sont obligatoires.");
        }
        PayrollContractRateOverride ov = new PayrollContractRateOverride();
        ov.setStaffContractId(cmd.staffContractId());
        ov.setActivityType(cmd.activityType());
        ov.setOverrideRate(cmd.overrideRate());
        ov.setOverrideFlat(cmd.overrideFlat());
        ov.setEffectiveFrom(cmd.effectiveFrom());
        ov.setEffectiveTo(cmd.effectiveTo());
        ov.setReason(cmd.reason());
        ov.setState(State.ENABLED);
        return overrideRepository.save(ov);
    }

    public List<PayrollContractRateOverride> activeOverrides(Long contractId, LocalDate onDate) {
        if (contractId == null) {
            return List.of();
        }
        return overrideRepository.findActiveOverrides(contractId, onDate != null ? onDate : LocalDate.now(clock));
    }

    public List<PayrollScaleHistory> history(Long scaleId) {
        getById(scaleId);
        return historyRepository.findByScaleIdOrderByOccurredAtDesc(scaleId);
    }

    /**
     * Simulateur de barème sans écriture en base : applique le barème actif ou ciblé sur des volumes simulés.
     */
    public SimulationResult simulate(SimulationRequest request) {
        PayrollRoleScale scale;
        if (request.scaleId() != null) {
            scale = getById(request.scaleId());
        } else {
            scale = resolveEffectiveScale(request.jobRoleCode(), request.agencyId(), request.onDate())
                    .orElseThrow(() -> new CustomValidationException("Aucun barème actif trouvé pour ce poste."));
        }
        List<SimulationLine> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        Map<PayrollActivityType, BigDecimal> volumes = request.volumes() != null ? request.volumes() : Map.of();

        for (PayrollScaleRule rule : scale.getRules()) {
            if (!rule.isActive()) {
                continue;
            }
            BigDecimal base = volumes.getOrDefault(rule.getActivityType(), BigDecimal.ZERO);
            BigDecimal earned = calculateAmount(rule, null, base, base.signum() > 0 ? 1 : 0);
            lines.add(new SimulationLine(rule.getActivityType(), base, rule.getRatePercent(), earned));
            total = total.add(earned);
        }
        return new SimulationResult(scale.getCode(), scale.getName(), lines, total.setScale(2, RoundingMode.HALF_UP));
    }

    public BigDecimal calculateAmount(
            PayrollScaleRule rule,
            PayrollContractRateOverride override,
            BigDecimal baseAmount,
            int operationCount) {
        BigDecimal safeBase = baseAmount != null ? baseAmount : BigDecimal.ZERO;
        if (rule.getMinThreshold() != null && safeBase.compareTo(rule.getMinThreshold()) < 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal earned;
        if (rule.getCalcMode() == PayrollCalcMode.FLAT_PER_OP) {
            BigDecimal unit = (override != null && override.getOverrideFlat() != null)
                    ? override.getOverrideFlat()
                    : rule.getFlatAmount();
            earned = unit.multiply(BigDecimal.valueOf(Math.max(operationCount, 0)));
        } else {
            BigDecimal rate = (override != null && override.getOverrideRate() != null)
                    ? override.getOverrideRate()
                    : rule.getRatePercent();
            // RG-31 : une commission au pourcentage est arrondie au franc inférieur.
            earned = safeBase.multiply(rate).divide(HUNDRED, 0, RoundingMode.DOWN);
        }
        if (rule.getMaxCap() != null && earned.compareTo(rule.getMaxCap()) > 0) {
            earned = rule.getMaxCap();
        }
        return earned.setScale(2, RoundingMode.HALF_UP);
    }

    private PayrollScaleRule toRuleEntity(RuleWriteCommand cmd) {
        if (cmd.activityType() == null) {
            throw new CustomValidationException("Le type d'activité est obligatoire sur chaque règle.");
        }
        BigDecimal rate = cmd.ratePercent() != null ? cmd.ratePercent() : BigDecimal.ZERO;
        if (rate.signum() < 0 || rate.compareTo(HUNDRED) > 0) {
            throw new CustomValidationException("Le taux de commission doit être compris entre 0 et 100 %.");
        }
        PayrollScaleRule rule = new PayrollScaleRule();
        rule.setActivityType(cmd.activityType());
        rule.setCalcMode(cmd.calcMode() != null ? cmd.calcMode() : PayrollCalcMode.PERCENTAGE);
        rule.setRatePercent(rate);
        rule.setFlatAmount(cmd.flatAmount() != null ? cmd.flatAmount() : BigDecimal.ZERO);
        rule.setMinThreshold(cmd.minThreshold() != null ? cmd.minThreshold() : BigDecimal.ZERO);
        rule.setMaxCap(cmd.maxCap());
        rule.setTierJson(cmd.tierJson());
        rule.setActive(true);
        return rule;
    }

    private void recordHistory(Long scaleId, String action, String summary) {
        PayrollScaleHistory h = new PayrollScaleHistory();
        h.setScaleId(scaleId);
        h.setAction(action);
        h.setSummary(summary);
        h.setPerformedBy(currentUsername());
        h.setOccurredAt(LocalDateTime.now(clock));
        historyRepository.save(h);
    }

    private String currentUsername() {
        try {
            User u = userService.getCurrentUser();
            if (u != null && StringUtils.hasText(u.getUsername())) {
                return u.getUsername();
            }
        } catch (Exception ignored) {
            // fallback
        }
        return "System";
    }

    public record RuleWriteCommand(
            PayrollActivityType activityType,
            PayrollCalcMode calcMode,
            BigDecimal ratePercent,
            BigDecimal flatAmount,
            BigDecimal minThreshold,
            BigDecimal maxCap,
            String tierJson
    ) {}

    public record ScaleWriteCommand(
            String code,
            String name,
            String jobRoleCode,
            Long agencyId,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String notes,
            List<RuleWriteCommand> rules,
            Integer lateGraceDays
    ) {}

    public record OverrideWriteCommand(
            Long staffContractId,
            PayrollActivityType activityType,
            BigDecimal overrideRate,
            BigDecimal overrideFlat,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String reason
    ) {}

    public record SimulationRequest(
            Long scaleId,
            String jobRoleCode,
            Long agencyId,
            LocalDate onDate,
            Map<PayrollActivityType, BigDecimal> volumes
    ) {}

    public record SimulationLine(
            PayrollActivityType activityType,
            BigDecimal baseAmount,
            BigDecimal appliedRate,
            BigDecimal earnedAmount
    ) {}

    public record SimulationResult(
            String scaleCode,
            String scaleName,
            List<SimulationLine> lines,
            BigDecimal totalEarned
    ) {}
}
