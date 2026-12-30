package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.organization.application.StaffContractLifecycleService;
import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollContractRateOverrideRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** Dérogations de barème par contrat : contrôles, liste et arrêt. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PayrollRateOverrideService {

    private final PayrollContractRateOverrideRepository overrideRepository;
    private final CommissionScaleService commissionScaleService;
    private final StaffContractLifecycleService contractLifecycleService;
    private final Clock clock;

    public List<PayrollContractRateOverride> list(Long contractId) {
        contractLifecycleService.getById(contractId);
        return overrideRepository.findByStaffContractIdAndStateOrderByEffectiveFromDesc(contractId, State.ENABLED);
    }

    @Transactional
    public PayrollContractRateOverride create(CommissionScaleService.OverrideWriteCommand cmd) {
        if (cmd.staffContractId() == null || cmd.activityType() == null || cmd.effectiveFrom() == null) {
            throw new CustomValidationException("Contrat, activité et date d'effet sont obligatoires.");
        }
        if ((cmd.overrideRate() == null) == (cmd.overrideFlat() == null)) {
            throw new CustomValidationException("Saisissez soit un taux, soit un montant par opération.");
        }
        BigDecimal rate = cmd.overrideRate();
        if (rate != null && (rate.signum() < 0 || rate.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new CustomValidationException("Le taux doit être compris entre 0 et 100 %.");
        }
        if (cmd.overrideFlat() != null && cmd.overrideFlat().signum() < 0) {
            throw new CustomValidationException("Le montant par opération ne peut pas être négatif.");
        }
        if (cmd.effectiveTo() != null && cmd.effectiveTo().isBefore(cmd.effectiveFrom())) {
            throw new CustomValidationException("La date de fin ne peut pas précéder la date d'effet.");
        }
        if (!StringUtils.hasText(cmd.reason()) || cmd.reason().length() > 400) {
            throw new CustomValidationException("Le motif est obligatoire (400 caractères au plus).");
        }
        contractLifecycleService.getById(cmd.staffContractId());
        boolean sameStart = list(cmd.staffContractId()).stream()
                .anyMatch(o -> o.getActivityType() == cmd.activityType()
                        && o.getEffectiveFrom().equals(cmd.effectiveFrom()));
        if (sameStart) {
            throw new CustomValidationException(
                    "Une dérogation commence déjà à cette date pour cette activité : arrêtez-la d'abord.");
        }
        return commissionScaleService.saveOverride(cmd);
    }

    /** Les journées passées gardent la dérogation ; elle ne s'applique plus à partir d'aujourd'hui. */
    @Transactional
    public PayrollContractRateOverride stop(Long overrideId) {
        PayrollContractRateOverride override = overrideRepository.findById(overrideId)
                .filter(o -> o.getState() == State.ENABLED)
                .orElseThrow(() -> new ResourceNotFoundException("Dérogation introuvable."));
        contractLifecycleService.getById(override.getStaffContractId());
        LocalDate today = LocalDate.now(clock);
        if (override.getEffectiveTo() != null && override.getEffectiveTo().isBefore(today)) {
            throw new CustomValidationException("Cette dérogation est déjà terminée.");
        }
        if (override.getEffectiveFrom().isBefore(today)) {
            override.setEffectiveTo(today.minusDays(1));
        } else {
            override.setState(State.DISABLED);
        }
        return overrideRepository.save(override);
    }
}
