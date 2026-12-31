package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollCalcMode;
import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDailyEarningLine;
import com.optimize.elykia.payroll.domain.PayrollDisputeStatus;
import com.optimize.elykia.payroll.domain.PayrollEarningAdjustment;
import com.optimize.elykia.payroll.domain.PayrollEarningDispute;
import com.optimize.elykia.payroll.domain.PayrollEarningStatus;
import com.optimize.elykia.payroll.domain.PayrollRoleScale;
import com.optimize.elykia.payroll.domain.PayrollScaleRule;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningAdjustmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningDisputeRepository;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DailyEarningsCalculator {

    private final PayrollDailyEarningRepository dailyEarningRepository;
    private final PayrollEarningAdjustmentRepository adjustmentRepository;
    private final PayrollEarningDisputeRepository disputeRepository;
    private final CommissionScaleService commissionScaleService;
    private final StaffDirectoryService staffDirectoryService;
    private final UserService userService;
    private final Clock clock;

    public List<PayrollDailyEarning> listEarnings(Long agencyId, Long staffMemberId, LocalDate from, LocalDate to) {
        LocalDate start = from != null ? from : LocalDate.now(clock).withDayOfMonth(1);
        LocalDate end = to != null ? to : LocalDate.now(clock);
        if (staffMemberId != null) {
            staffDirectoryService.getById(staffMemberId);
            return dailyEarningRepository.findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(
                    staffMemberId, start, end);
        }
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        if (scopedAgency != null) {
            return dailyEarningRepository.findByAgencyIdAndBusinessDateBetweenOrderByBusinessDateDesc(
                    scopedAgency, start, end);
        }
        return dailyEarningRepository.findByBusinessDateBetweenOrderByBusinessDateDesc(start, end);
    }

    /**
     * Calcule ou recalcule les gains d'un collaborateur pour une journée donnée.
     * Ne modifie jamais un gain déjà figé (FROZEN).
     */
    @Transactional
    public PayrollDailyEarning computeForDay(ComputeDailyEarningCommand cmd) {
        if (cmd.staffMemberId() == null || cmd.businessDate() == null) {
            throw new CustomValidationException("Collaborateur et date métier sont obligatoires.");
        }
        StaffMember member = staffDirectoryService.getById(cmd.staffMemberId());
        PayrollDailyEarning earning = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDate(member.getId(), cmd.businessDate())
                .orElseGet(() -> {
                    PayrollDailyEarning e = new PayrollDailyEarning();
                    e.setStaffMemberId(member.getId());
                    e.setAgencyId(member.getAgencyId());
                    e.setBusinessDate(cmd.businessDate());
                    e.setStatus(PayrollEarningStatus.PROVISIONAL);
                    return e;
                });

        if (earning.getStatus() == PayrollEarningStatus.FROZEN) {
            throw new CustomValidationException(
                    "Les gains du " + cmd.businessDate() + " sont figés.");
        }

        ComputeDailyEarningCommand effective = withEffectiveActivities(member, cmd);
        earning.setCommercialUsername(cmd.commercialUsername());
        earning.getLines().clear();

        BigDecimal grossVariable = BigDecimal.ZERO;
        for (PayrollDailyEarningLine line : computeLines(member, effective)) {
            earning.addLine(line);
            grossVariable = grossVariable.add(line.getEarnedAmount());
        }

        BigDecimal adjTotal = adjustmentRepository
                .findByStaffMemberIdAndTargetDateBetweenOrderByCreatedAtDesc(
                        member.getId(), cmd.businessDate(), cmd.businessDate())
                .stream()
                .map(PayrollEarningAdjustment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        earning.setGrossVariable(grossVariable.setScale(2, RoundingMode.HALF_UP));
        earning.setAdjustmentsTotal(adjTotal.setScale(2, RoundingMode.HALF_UP));
        earning.setNetVariable(grossVariable.add(adjTotal).setScale(2, RoundingMode.HALF_UP));
        earning.setCalculatedAt(LocalDateTime.now(clock));
        return dailyEarningRepository.save(earning);
    }

    /**
     * Journée déjà figée : les lignes d'origine ne changent pas. Quand les pièces du jour ont changé
     * (annulation, synchronisation tardive), l'écart est ajouté en ligne de correction (RG-22, RG-30) ;
     * la campagne suivante le paie ou le reprend.
     */
    @Transactional
    public PayrollDailyEarning correctFrozenDay(PayrollDailyEarning earning, ComputeDailyEarningCommand cmd) {
        StaffMember member = staffDirectoryService.getById(earning.getStaffMemberId());
        ComputeDailyEarningCommand effective = withEffectiveActivities(member, cmd);
        Map<PayrollActivityType, PayrollDailyEarningLine> fresh = computeLines(member, effective).stream()
                .collect(Collectors.toMap(PayrollDailyEarningLine::getActivityType, Function.identity()));
        BigDecimal delta = BigDecimal.ZERO;
        boolean changed = false;
        for (PayrollActivityType type : PayrollActivityType.values()) {
            BigDecimal volume = effective.activityVolumes() == null ? BigDecimal.ZERO
                    : effective.activityVolumes().getOrDefault(type, BigDecimal.ZERO);
            List<PayrollDailyEarningLine> known = earning.getLines().stream()
                    .filter(l -> l.getActivityType() == type)
                    .toList();
            BigDecimal knownBase = known.stream().map(PayrollDailyEarningLine::getBaseAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            PayrollDailyEarningLine now = fresh.get(type);
            if (volume.compareTo(knownBase) == 0 || (now == null && known.isEmpty())) {
                continue;
            }
            BigDecimal knownEarned = known.stream().map(PayrollDailyEarningLine::getEarnedAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal earned = (now != null ? now.getEarnedAmount() : BigDecimal.ZERO).subtract(knownEarned);
            PayrollDailyEarningLine correction = new PayrollDailyEarningLine();
            correction.setActivityType(type);
            correction.setSourceReference("CORRECTION-" + cmd.businessDate());
            correction.setBaseAmount(volume.subtract(knownBase).setScale(2, RoundingMode.HALF_UP));
            correction.setAppliedRate(now != null ? now.getAppliedRate() : known.get(0).getAppliedRate());
            correction.setEarnedAmount(earned.setScale(2, RoundingMode.HALF_UP));
            correction.setScaleRuleId(now != null ? now.getScaleRuleId() : known.get(0).getScaleRuleId());
            correction.setCorrection(true);
            earning.addLine(correction);
            delta = delta.add(earned);
            changed = true;
        }
        if (!changed) {
            return earning;
        }
        earning.setAdjustmentsTotal(earning.getAdjustmentsTotal().add(delta));
        earning.setNetVariable(earning.getNetVariable().add(delta));
        earning.setCalculatedAt(LocalDateTime.now(clock));
        return dailyEarningRepository.save(earning);
    }

    /** Délai de tolérance du barème applicable au collaborateur ce jour-là, s'il en fixe un. */
    public Optional<Integer> lateGraceDays(StaffMember member, LocalDate day) {
        return effectiveScale(member, day).map(PayrollRoleScale::getLateGraceDays);
    }

    /**
     * Sans taux propre au barème ni au contrat, un crédit échu encaissé par le chef compte comme un
     * recouvrement ordinaire, et une cotisation payée en ligne comme une collecte ordinaire : le montant
     * n'est jamais perdu ni compté deux fois.
     */
    ComputeDailyEarningCommand withEffectiveActivities(StaffMember member, ComputeDailyEarningCommand cmd) {
        ComputeDailyEarningCommand merged = mergeIfNoRate(member, cmd,
                PayrollActivityType.RM_LATE_RECOVERY, PayrollActivityType.CREDIT_RECOVERY);
        return mergeIfNoRate(member, merged,
                PayrollActivityType.TONTINE_ONLINE, PayrollActivityType.TONTINE_COLLECTION);
    }

    private ComputeDailyEarningCommand mergeIfNoRate(StaffMember member, ComputeDailyEarningCommand cmd,
                                                     PayrollActivityType specific, PayrollActivityType ordinary) {
        Map<PayrollActivityType, BigDecimal> volumes = cmd.activityVolumes();
        if (volumes == null || !volumes.containsKey(specific) || hasRate(member, cmd.businessDate(), specific)) {
            return cmd;
        }
        Map<PayrollActivityType, BigDecimal> merged = new EnumMap<>(volumes);
        merged.merge(ordinary, merged.remove(specific), BigDecimal::add);
        Map<PayrollActivityType, Integer> counts = null;
        if (cmd.operationCounts() != null) {
            counts = new EnumMap<>(PayrollActivityType.class);
            counts.putAll(cmd.operationCounts());
            Integer moved = counts.remove(specific);
            if (moved != null) {
                counts.merge(ordinary, moved, Integer::sum);
            }
        }
        return new ComputeDailyEarningCommand(cmd.staffMemberId(), cmd.businessDate(), cmd.commercialUsername(),
                cmd.sourceReference(), merged, counts);
    }

    private Optional<PayrollRoleScale> effectiveScale(StaffMember member, LocalDate day) {
        StaffContract contract = staffDirectoryService.getActiveContract(member.getId());
        String roleCode = contract != null ? contract.getJobRoleCode() : member.getJobRoleCode();
        return commissionScaleService.resolveEffectiveScale(roleCode, member.getAgencyId(), day);
    }

    private boolean hasRate(StaffMember member, LocalDate day, PayrollActivityType type) {
        PayrollScaleRule rule = effectiveScale(member, day)
                .flatMap(scale -> scale.getRules().stream()
                        .filter(r -> r.isActive() && r.getActivityType() == type)
                        .findFirst())
                .orElse(null);
        if (rule == null) {
            return false;
        }
        StaffContract contract = staffDirectoryService.getActiveContract(member.getId());
        PayrollContractRateOverride override = contract == null ? null
                : commissionScaleService.activeOverrides(contract.getId(), day).stream()
                        .filter(o -> o.getActivityType() == type)
                        .findFirst().orElse(null);
        // Un barème au forfait garde sa ligne ; au pourcentage il faut un taux non nul.
        BigDecimal rate = override != null && override.getOverrideRate() != null
                ? override.getOverrideRate() : rule.getRatePercent();
        return rule.getCalcMode() == PayrollCalcMode.FLAT_PER_OP || (rate != null && rate.signum() > 0);
    }

    private List<PayrollDailyEarningLine> computeLines(StaffMember member, ComputeDailyEarningCommand cmd) {
        StaffContract activeContract = staffDirectoryService.getActiveContract(member.getId());
        String roleCode = activeContract != null ? activeContract.getJobRoleCode() : member.getJobRoleCode();
        PayrollRoleScale scale = commissionScaleService
                .resolveEffectiveScale(roleCode, member.getAgencyId(), cmd.businessDate())
                .orElse(null);
        if (scale == null || cmd.activityVolumes() == null) {
            return List.of();
        }

        Map<PayrollActivityType, PayrollContractRateOverride> overrides = activeContract != null
                ? commissionScaleService.activeOverrides(activeContract.getId(), cmd.businessDate()).stream()
                        .collect(Collectors.toMap(PayrollContractRateOverride::getActivityType, Function.identity(), (a, b) -> a))
                : Map.of();

        List<PayrollDailyEarningLine> lines = new ArrayList<>();
        for (PayrollScaleRule rule : scale.getRules()) {
            if (!rule.isActive()) {
                continue;
            }
            BigDecimal volume = cmd.activityVolumes().get(rule.getActivityType());
            if (volume == null || volume.signum() <= 0) {
                continue;
            }
            PayrollContractRateOverride override = overrides.get(rule.getActivityType());
            int opCount = cmd.operationCounts() != null
                    ? cmd.operationCounts().getOrDefault(rule.getActivityType(), 1)
                    : 1;
            BigDecimal earned = commissionScaleService.calculateAmount(rule, override, volume, opCount);
            if (earned.signum() <= 0) {
                continue;
            }
            PayrollDailyEarningLine line = new PayrollDailyEarningLine();
            line.setActivityType(rule.getActivityType());
            line.setSourceReference(cmd.sourceReference());
            line.setBaseAmount(volume.setScale(2, RoundingMode.HALF_UP));
            line.setAppliedRate(override != null && override.getOverrideRate() != null
                    ? override.getOverrideRate()
                    : rule.getRatePercent());
            line.setEarnedAmount(earned);
            line.setScaleRuleId(rule.getId());
            lines.add(line);
        }
        return lines;
    }

    /**
     * Enregistre un ajustement positif ou négatif (ex: annulation de collecte après clôture, RG-22).
     */
    @Transactional
    public PayrollEarningAdjustment recordAdjustment(AdjustmentCommand cmd) {
        if (cmd.staffMemberId() == null || cmd.amount() == null || cmd.amount().signum() == 0
                || !StringUtils.hasText(cmd.reason())) {
            throw new CustomValidationException("Collaborateur, montant non nul et motif sont obligatoires.");
        }
        StaffMember member = staffDirectoryService.getById(cmd.staffMemberId());
        PayrollEarningAdjustment adj = new PayrollEarningAdjustment();
        adj.setStaffMemberId(member.getId());
        adj.setAgencyId(member.getAgencyId());
        adj.setTargetDate(cmd.targetDate() != null ? cmd.targetDate() : LocalDate.now(clock));
        adj.setAmount(cmd.amount().setScale(2, RoundingMode.HALF_UP));
        adj.setReason(cmd.reason().trim());
        adj.setSourceReference(cmd.sourceReference());
        adj.setCreatedBy(currentUsername());
        adj.setCreatedAt(LocalDateTime.now(clock));
        return adjustmentRepository.save(adj);
    }

    /**
     * Contestation d'un gain journalier par le collaborateur lui-même (RG-31).
     */
    @Transactional
    public PayrollEarningDispute openMyDispute(Long dailyEarningId, String reason, BigDecimal expectedAmount) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Le motif de contestation est obligatoire.");
        }
        StaffMember me = staffDirectoryService.getMyProfile();
        PayrollDailyEarning earning = dailyEarningRepository.findById(dailyEarningId)
                .orElseThrow(() -> new ResourceNotFoundException("Gain journalier introuvable."));
        if (!me.getId().equals(earning.getStaffMemberId())) {
            throw new CustomValidationException("Vous ne pouvez contester que vos propres gains.");
        }
        if (reason.trim().length() > 600) {
            throw new CustomValidationException("Le motif ne doit pas dépasser 600 caractères.");
        }
        if (expectedAmount != null && expectedAmount.signum() < 0) {
            throw new CustomValidationException("Le montant attendu ne peut pas être négatif.");
        }
        if (disputeRepository.existsByDailyEarningIdAndStatus(dailyEarningId, PayrollDisputeStatus.OPEN)) {
            // Renvoi après une réponse perdue : la même demande rend la contestation déjà ouverte.
            return disputeRepository.findByStaffMemberIdOrderByCreatedAtDesc(me.getId()).stream()
                    .filter(d -> d.getStatus() == PayrollDisputeStatus.OPEN
                            && dailyEarningId.equals(d.getDailyEarningId())
                            && reason.trim().equals(d.getReason()))
                    .findFirst()
                    .orElseThrow(() -> new CustomValidationException(
                            "Une contestation est déjà ouverte sur cette journée."));
        }
        PayrollEarningDispute dispute = new PayrollEarningDispute();
        dispute.setDailyEarningId(dailyEarningId);
        dispute.setStaffMemberId(me.getId());
        dispute.setReason(reason.trim());
        dispute.setExpectedAmount(expectedAmount);
        dispute.setStatus(PayrollDisputeStatus.OPEN);
        dispute.setCreatedAt(LocalDateTime.now(clock));
        return disputeRepository.save(dispute);
    }

    @Transactional
    public PayrollEarningDispute resolveDispute(Long disputeId, boolean approved, String resolutionNote, BigDecimal adjustmentAmount) {
        PayrollEarningDispute dispute = disputeRepository.findById(disputeId)
                .orElseThrow(() -> new ResourceNotFoundException("Contestation introuvable."));
        StaffMember claimant = staffDirectoryService.getById(dispute.getStaffMemberId());
        if (dispute.getStatus() != PayrollDisputeStatus.OPEN) {
            throw new CustomValidationException("Cette contestation a déjà été traitée.");
        }
        User current = userService.getCurrentUser();
        if (current != null && current.getId() != null && current.getId().equals(claimant.getUserId())) {
            throw new CustomValidationException("Vous ne pouvez pas décider votre propre contestation.");
        }
        if (!approved && !StringUtils.hasText(resolutionNote)) {
            throw new CustomValidationException("Le motif du rejet est obligatoire.");
        }
        dispute.setStatus(approved ? PayrollDisputeStatus.APPROVED : PayrollDisputeStatus.REJECTED);
        dispute.setResolutionNote(resolutionNote);
        dispute.setResolvedBy(currentUsername());
        dispute.setResolvedAt(LocalDateTime.now(clock));

        if (approved && adjustmentAmount != null && adjustmentAmount.signum() != 0) {
            PayrollDailyEarning earning = dailyEarningRepository.findById(dispute.getDailyEarningId()).orElse(null);
            recordAdjustment(new AdjustmentCommand(
                    dispute.getStaffMemberId(),
                    earning != null ? earning.getBusinessDate() : LocalDate.now(clock),
                    adjustmentAmount,
                    "Résolution contestation #" + dispute.getId() + " : " + (resolutionNote != null ? resolutionNote : ""),
                    "DISPUTE-" + dispute.getId()
            ));
        }
        return disputeRepository.save(dispute);
    }

    private String currentUsername() {
        User u = userService.getCurrentUser();
        if (u != null && StringUtils.hasText(u.getUsername())) {
            return u.getUsername();
        }
        return "System";
    }

    public record ComputeDailyEarningCommand(
            Long staffMemberId,
            LocalDate businessDate,
            String commercialUsername,
            String sourceReference,
            Map<PayrollActivityType, BigDecimal> activityVolumes,
            Map<PayrollActivityType, Integer> operationCounts
    ) {}

    public record AdjustmentCommand(
            Long staffMemberId,
            LocalDate targetDate,
            BigDecimal amount,
            String reason,
            String sourceReference
    ) {}
}
