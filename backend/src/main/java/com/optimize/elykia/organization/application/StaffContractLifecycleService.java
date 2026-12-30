package com.optimize.elykia.organization.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.domain.StaffAmendmentStatus;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffContractAmendment;
import com.optimize.elykia.organization.domain.StaffContractStatus;
import com.optimize.elykia.organization.domain.StaffContractTypeRef;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffRemunerationMode;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractAmendmentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractTypeRefRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffJobRoleRefRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffContractLifecycleService {

    private static final LocalDate INFINITY_DATE = LocalDate.of(9999, 12, 31);

    private final StaffContractRepository contractRepository;
    private final StaffContractAmendmentRepository amendmentRepository;
    private final StaffContractTypeRefRepository contractTypeRefRepository;
    private final StaffJobRoleRefRepository jobRoleRefRepository;
    private final StaffDirectoryService staffDirectoryService;
    private final UserService userService;
    private final StaffContractAlertScheduler alertScheduler;
    private final Clock clock;

    public List<StaffContract> search(Long agencyId, Long staffMemberId, StaffContractStatus status) {
        Long effectiveAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        return contractRepository.search(effectiveAgency, staffMemberId, status);
    }

    public StaffContract getById(Long contractId) {
        StaffContract contract = contractRepository.findById(contractId)
                .filter(c -> c.getState() != State.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Contrat introuvable."));
        staffDirectoryService.assertAgencyAccess(contract.getAgencyId());
        return contract;
    }

    public List<StaffContractAmendment> listAmendments(Long contractId) {
        getById(contractId);
        return amendmentRepository.findByStaffContractIdOrderByAmendmentNumberDesc(contractId);
    }

    @Transactional
    public StaffContract createDraft(Long staffMemberId, ContractCreateCommand cmd) {
        StaffMember member = staffDirectoryService.getById(staffMemberId);
        StaffContractTypeRef typeRef = contractTypeRefRepository.findById(cmd.contractTypeCode())
                .orElseThrow(() -> new CustomValidationException("Type de contrat inconnu : " + cmd.contractTypeCode()));
        if (typeRef.isRequiresEndDate() && cmd.endDate() == null) {
            throw new CustomValidationException("Une date de fin est obligatoire pour le type " + typeRef.getLabel() + ".");
        }
        if (cmd.startDate() == null) {
            throw new CustomValidationException("La date de début du contrat est obligatoire.");
        }
        if (cmd.endDate() != null && cmd.endDate().isBefore(cmd.startDate())) {
            throw new CustomValidationException("La date de fin ne peut pas précéder la date de début.");
        }
        String roleCode = StringUtils.hasText(cmd.jobRoleCode()) ? cmd.jobRoleCode().trim() : member.getJobRoleCode();
        if (!jobRoleRefRepository.existsById(roleCode)) {
            throw new CustomValidationException("Poste métier inconnu : " + roleCode);
        }
        BigDecimal baseSalary = cmd.baseSalary() != null ? cmd.baseSalary() : BigDecimal.ZERO;
        if (baseSalary.signum() < 0) {
            throw new CustomValidationException("Le salaire de base ne peut pas être négatif.");
        }

        StaffContract contract = new StaffContract();
        contract.setContractNumber(generateContractNumber(member.getMatricule()));
        contract.setStaffMemberId(member.getId());
        contract.setAgencyId(member.getAgencyId());
        contract.setContractTypeCode(typeRef.getCode());
        contract.setJobRoleCode(roleCode);
        contract.setRemunerationMode(cmd.remunerationMode() != null
                ? cmd.remunerationMode()
                : StaffRemunerationMode.FIXED_PLUS_VARIABLE);
        contract.setBaseSalary(baseSalary);
        contract.setCurrency("XOF");
        contract.setStartDate(cmd.startDate());
        contract.setEndDate(cmd.endDate());
        contract.setProbationEndDate(cmd.probationEndDate());
        contract.setNoticePeriodDays(cmd.noticePeriodDays() != null
                ? cmd.noticePeriodDays()
                : typeRef.getDefaultNoticeDays());
        contract.setStatus(StaffContractStatus.DRAFT);
        contract.setNotes(cmd.notes());
        contract.setState(State.ENABLED);

        StaffContract saved = contractRepository.save(contract);
        staffDirectoryService.recordHistory(member.getId(), "CONTRACT_CREATED", "contract",
                null, saved.getContractNumber(), "Création brouillon contrat");
        return saved;
    }

    @Transactional
    public StaffContract validateAndActivate(Long contractId) {
        StaffContract contract = getById(contractId);
        if (contract.getStatus() != StaffContractStatus.DRAFT
                && contract.getStatus() != StaffContractStatus.PENDING_VALIDATION) {
            throw new CustomValidationException("Seul un contrat brouillon ou en attente peut être validé.");
        }
        LocalDate endCheck = contract.getEndDate() != null ? contract.getEndDate() : INFINITY_DATE;
        boolean overlaps = contractRepository.existsOverlappingActiveContract(
                contract.getStaffMemberId(), contract.getId(), contract.getStartDate(), endCheck);
        if (overlaps) {
            throw new CustomValidationException(
                    "Un autre contrat actif ou suspendu chevauche déjà cette période pour ce collaborateur.");
        }
        contract.setStatus(StaffContractStatus.ACTIVE);
        contract.setValidatedBy(currentUsername());
        contract.setValidatedAt(LocalDateTime.now(clock));
        StaffContract saved = contractRepository.save(contract);
        staffDirectoryService.recordHistory(contract.getStaffMemberId(), "CONTRACT_ACTIVATED", "contract",
                null, saved.getContractNumber(), "Validation et activation du contrat");
        return saved;
    }

    @Transactional
    public StaffContract renew(Long contractId, LocalDate newStartDate, LocalDate newEndDate, BigDecimal newBaseSalary) {
        StaffContract previous = getById(contractId);
        if (!previous.getStatus().canBeRenewed()) {
            throw new CustomValidationException("Seul un contrat actif, bientôt échu ou expiré peut être renouvelé.");
        }
        LocalDate start = newStartDate != null
                ? newStartDate
                : (previous.getEndDate() != null ? previous.getEndDate().plusDays(1) : LocalDate.now(clock));
        if (newEndDate != null && newEndDate.isBefore(start)) {
            throw new CustomValidationException("La nouvelle date de fin doit être postérieure à la date de début.");
        }
        previous.setStatus(StaffContractStatus.RENEWED);
        if (previous.getEndDate() == null || !previous.getEndDate().isBefore(start)) {
            previous.setEndDate(start.minusDays(1));
        }
        contractRepository.save(previous);

        StaffMember member = staffDirectoryService.getById(previous.getStaffMemberId());
        StaffContract renewed = new StaffContract();
        renewed.setContractNumber(generateContractNumber(member.getMatricule()));
        renewed.setStaffMemberId(previous.getStaffMemberId());
        renewed.setAgencyId(previous.getAgencyId());
        renewed.setContractTypeCode(previous.getContractTypeCode());
        renewed.setJobRoleCode(previous.getJobRoleCode());
        renewed.setRemunerationMode(previous.getRemunerationMode());
        renewed.setBaseSalary(newBaseSalary != null ? newBaseSalary : previous.getBaseSalary());
        renewed.setCurrency(previous.getCurrency());
        renewed.setStartDate(start);
        renewed.setEndDate(newEndDate);
        renewed.setNoticePeriodDays(previous.getNoticePeriodDays());
        renewed.setPreviousContractId(previous.getId());
        renewed.setStatus(StaffContractStatus.ACTIVE);
        renewed.setValidatedBy(currentUsername());
        renewed.setValidatedAt(LocalDateTime.now(clock));
        renewed.setState(State.ENABLED);

        StaffContract saved = contractRepository.save(renewed);
        staffDirectoryService.recordHistory(previous.getStaffMemberId(), "CONTRACT_RENEWED", "contract",
                previous.getContractNumber(), saved.getContractNumber(), "Renouvellement de contrat");
        alertScheduler.resolveContractAlerts(previous.getId());
        return saved;
    }

    @Transactional
    public StaffContract terminate(Long contractId, LocalDate terminatedAt, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour résilier un contrat.");
        }
        StaffContract contract = getById(contractId);
        if (!contract.getStatus().canBeTerminated()) {
            throw new CustomValidationException("Seul un contrat actif, bientôt échu, suspendu ou expiré sans décision peut être résilié.");
        }
        LocalDate effectiveEnd = terminatedAt != null ? terminatedAt : LocalDate.now(clock);
        if (effectiveEnd.isBefore(contract.getStartDate())) {
            throw new CustomValidationException("La date de résiliation ne peut pas précéder la date de début.");
        }
        contract.setStatus(StaffContractStatus.TERMINATED);
        contract.setTerminatedAt(effectiveEnd);
        contract.setEndDate(effectiveEnd);
        contract.setTerminationReason(reason.trim());
        StaffContract saved = contractRepository.save(contract);
        staffDirectoryService.recordHistory(contract.getStaffMemberId(), "CONTRACT_TERMINATED", "contract",
                StaffContractStatus.ACTIVE.name(), StaffContractStatus.TERMINATED.name(), reason.trim());
        alertScheduler.resolveContractAlerts(saved.getId());
        return saved;
    }

    @Transactional
    public StaffContractAmendment requestAmendment(Long contractId, AmendmentCommand cmd) {
        StaffContract contract = getById(contractId);
        if (!contract.getStatus().isInForce()) {
            throw new CustomValidationException("Un avenant ne peut être demandé que sur un contrat actif.");
        }
        if (cmd.effectiveDate() == null || !StringUtils.hasText(cmd.reason())) {
            throw new CustomValidationException("La date d'effet et le motif de l'avenant sont obligatoires.");
        }
        if (cmd.newBaseSalary() == null && !StringUtils.hasText(cmd.newJobRoleCode())
                && cmd.newRemunerationMode() == null && cmd.newEndDate() == null) {
            throw new CustomValidationException("Indiquez au moins un changement : salaire, poste, mode ou date de fin.");
        }
        if (cmd.effectiveDate().isBefore(contract.getStartDate())) {
            throw new CustomValidationException("La date d'effet ne peut pas précéder le début du contrat.");
        }
        if (cmd.newEndDate() != null && cmd.newEndDate().isBefore(cmd.effectiveDate())) {
            throw new CustomValidationException("La nouvelle date de fin ne peut pas précéder la date d'effet.");
        }
        if (cmd.newBaseSalary() != null && cmd.newBaseSalary().signum() < 0) {
            throw new CustomValidationException("Le nouveau salaire de base ne peut pas être négatif.");
        }
        if (StringUtils.hasText(cmd.newJobRoleCode()) && !jobRoleRefRepository.existsById(cmd.newJobRoleCode())) {
            throw new CustomValidationException("Nouveau poste métier inconnu : " + cmd.newJobRoleCode());
        }

        int nextNumber = amendmentRepository.countByStaffContractId(contractId) + 1;
        StaffContractAmendment amendment = new StaffContractAmendment();
        amendment.setStaffContractId(contractId);
        amendment.setAmendmentNumber(nextNumber);
        amendment.setEffectiveDate(cmd.effectiveDate());
        amendment.setReason(cmd.reason().trim());
        amendment.setNewBaseSalary(cmd.newBaseSalary());
        amendment.setNewJobRoleCode(cmd.newJobRoleCode());
        amendment.setNewRemunerationMode(cmd.newRemunerationMode());
        amendment.setNewEndDate(cmd.newEndDate());
        amendment.setStatus(StaffAmendmentStatus.PENDING_VALIDATION);
        amendment.setRequestedBy(currentUsername());
        amendment.setState(State.ENABLED);
        return amendmentRepository.save(amendment);
    }

    @Transactional
    public StaffContractAmendment decideAmendment(Long amendmentId, boolean approved, String decisionNote) {
        StaffContractAmendment amendment = amendmentRepository.findById(amendmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Avenant introuvable."));
        StaffContract contract = getById(amendment.getStaffContractId());
        if (amendment.getStatus() != StaffAmendmentStatus.PENDING_VALIDATION) {
            throw new CustomValidationException("Cet avenant a déjà été statué.");
        }
        if (approved) {
            if (!contract.getStatus().isInForce()) {
                throw new CustomValidationException("Le contrat n'est plus actif : l'avenant ne peut qu'être rejeté.");
            }
            // Un avenant approuvé modifie le contrat tout de suite : pas avant sa date d'effet.
            if (amendment.getEffectiveDate().isAfter(LocalDate.now(clock))) {
                throw new CustomValidationException(
                        "Cet avenant ne peut être approuvé qu'à partir de sa date d'effet (" + amendment.getEffectiveDate() + ").");
            }
        } else if (!StringUtils.hasText(decisionNote)) {
            throw new CustomValidationException("Le motif du rejet est obligatoire.");
        }
        amendment.setDecidedBy(currentUsername());
        amendment.setDecidedAt(LocalDateTime.now(clock));
        amendment.setDecisionNote(decisionNote);
        if (approved) {
            amendment.setStatus(StaffAmendmentStatus.APPROVED);
            if (amendment.getNewBaseSalary() != null) {
                contract.setBaseSalary(amendment.getNewBaseSalary());
            }
            if (StringUtils.hasText(amendment.getNewJobRoleCode())) {
                contract.setJobRoleCode(amendment.getNewJobRoleCode());
            }
            if (amendment.getNewRemunerationMode() != null) {
                contract.setRemunerationMode(amendment.getNewRemunerationMode());
            }
            if (amendment.getNewEndDate() != null) {
                contract.setEndDate(amendment.getNewEndDate());
            }
            contractRepository.save(contract);
            staffDirectoryService.recordHistory(contract.getStaffMemberId(), "AMENDMENT_APPROVED", "contract",
                    contract.getContractNumber(), "Avenant #" + amendment.getAmendmentNumber(), amendment.getReason());
        } else {
            amendment.setStatus(StaffAmendmentStatus.REJECTED);
        }
        return amendmentRepository.save(amendment);
    }

    private String generateContractNumber(String matricule) {
        LocalDate today = LocalDate.now(clock);
        long seq = contractRepository.count() + 1;
        return String.format("CTR-%s-%d%02d-%04d", matricule, today.getYear(), today.getMonthValue(), seq);
    }

    private String currentUsername() {
        try {
            User current = userService.getCurrentUser();
            if (current != null && StringUtils.hasText(current.getUsername())) {
                return current.getUsername();
            }
        } catch (Exception ignored) {
            // fallback outside security context
        }
        return "System";
    }

    public record ContractCreateCommand(
            String contractTypeCode,
            String jobRoleCode,
            StaffRemunerationMode remunerationMode,
            BigDecimal baseSalary,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate probationEndDate,
            Integer noticePeriodDays,
            String notes
    ) {}

    public record AmendmentCommand(
            LocalDate effectiveDate,
            String reason,
            BigDecimal newBaseSalary,
            String newJobRoleCode,
            StaffRemunerationMode newRemunerationMode,
            LocalDate newEndDate
    ) {}
}
