package com.optimize.elykia.organization.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.domain.StaffChangeHistory;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffContractStatus;
import com.optimize.elykia.organization.domain.StaffContractTypeRef;
import com.optimize.elykia.organization.domain.StaffDocument;
import com.optimize.elykia.organization.domain.StaffJobRoleRef;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffPaymentMode;
import com.optimize.elykia.organization.domain.StaffStatus;
import com.optimize.elykia.organization.infrastructure.persistence.StaffChangeHistoryRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractTypeRefRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffDocumentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffJobRoleRefRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffDirectoryService {

    private final StaffMemberRepository staffMemberRepository;
    private final StaffDocumentRepository staffDocumentRepository;
    private final StaffChangeHistoryRepository historyRepository;
    private final StaffJobRoleRefRepository jobRoleRefRepository;
    private final StaffContractTypeRefRepository contractTypeRefRepository;
    private final StaffContractRepository contractRepository;
    private final UserService userService;
    private final CommercialAccountAssignmentService assignmentService;
    private final Clock clock;

    public List<StaffJobRoleRef> listJobRoles() {
        return jobRoleRefRepository.findByActiveTrueOrderBySortOrderAsc();
    }

    public List<StaffContractTypeRef> listContractTypes() {
        return contractTypeRefRepository.findByActiveTrueOrderBySortOrderAsc();
    }

    public List<StaffMember> search(Long agencyId, StaffStatus status, String jobRoleCode, String search) {
        Long effectiveAgency = resolveAgencyScope(agencyId);
        String q = StringUtils.hasText(search) ? search.trim() : null;
        String role = StringUtils.hasText(jobRoleCode) ? jobRoleCode.trim() : null;
        return staffMemberRepository.search(effectiveAgency, status, role, q);
    }

    public StaffMember getById(Long id) {
        StaffMember member = staffMemberRepository.findById(id)
                .filter(m -> m.getState() != State.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Collaborateur introuvable."));
        assertAgencyAccess(member.getAgencyId());
        return member;
    }

    /** Fiche liée à un compte utilisateur, limitée à l'agence courante. */
    public Optional<StaffMember> findByUser(Long userId) {
        Long agency = resolveAgencyScope(null);
        return staffMemberRepository.findByUserId(userId)
                .filter(m -> m.getState() != State.DELETED)
                .filter(m -> agency == null || agency.equals(m.getAgencyId()));
    }

    public StaffMember getMyProfile() {
        User current = userService.getCurrentUser();
        if (current == null || current.getId() == null) {
            throw new CustomValidationException("Utilisateur connecté introuvable.");
        }
        return staffMemberRepository.findByUserId(current.getId())
                .filter(m -> m.getState() != State.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune fiche personnel liée à votre compte."));
    }

    public StaffContract getActiveContract(Long staffMemberId) {
        return contractRepository.findInForceByStaffMemberId(staffMemberId).stream().findFirst().orElse(null);
    }

    @Transactional
    public StaffMember create(StaffWriteCommand cmd) {
        if (!StringUtils.hasText(cmd.firstName()) || !StringUtils.hasText(cmd.lastName())) {
            throw new CustomValidationException("Le prénom et le nom sont obligatoires.");
        }
        String roleCode = StringUtils.hasText(cmd.jobRoleCode()) ? cmd.jobRoleCode().trim() : "COMMERCIAL";
        if (!jobRoleRefRepository.existsById(roleCode)) {
            throw new CustomValidationException("Poste métier inconnu : " + roleCode);
        }
        Long targetAgency = resolveAgencyScope(cmd.agencyId());
        String matricule = StringUtils.hasText(cmd.matricule())
                ? cmd.matricule().trim().toUpperCase()
                : generateMatricule();
        if (staffMemberRepository.existsByMatriculeIgnoreCase(matricule)) {
            throw new CustomValidationException("Un collaborateur porte déjà le matricule " + matricule + ".");
        }

        StaffMember member = new StaffMember();
        member.setMatricule(matricule);
        member.setAgencyId(targetAgency);
        member.setUserId(cmd.userId());
        member.setPromoterId(cmd.promoterId());
        applyEditableFields(member, cmd, roleCode);
        member.setStatus(StaffStatus.ACTIVE);
        member.setState(State.ENABLED);
        StaffMember saved = staffMemberRepository.save(member);
        recordHistory(saved.getId(), "CREATED", null, null, saved.getFullName(), "Création de la fiche personnel");
        return saved;
    }

    @Transactional
    public StaffMember update(Long id, StaffWriteCommand cmd) {
        StaffMember member = getById(id);
        String oldRole = member.getJobRoleCode();
        Long oldAgency = member.getAgencyId();
        String roleCode = StringUtils.hasText(cmd.jobRoleCode()) ? cmd.jobRoleCode().trim() : member.getJobRoleCode();
        if (!jobRoleRefRepository.existsById(roleCode)) {
            throw new CustomValidationException("Poste métier inconnu : " + roleCode);
        }
        if (cmd.agencyId() != null) {
            assertAgencyAccess(cmd.agencyId());
            member.setAgencyId(cmd.agencyId());
        }
        if (cmd.userId() != null) {
            member.setUserId(cmd.userId());
        }
        applyEditableFields(member, cmd, roleCode);
        StaffMember saved = staffMemberRepository.save(member);
        if (!Objects.equals(oldRole, saved.getJobRoleCode())) {
            recordHistory(saved.getId(), "ROLE_CHANGED", "jobRoleCode", oldRole, saved.getJobRoleCode(), "Changement de poste");
        }
        if (!Objects.equals(oldAgency, saved.getAgencyId())) {
            recordHistory(saved.getId(), "AGENCY_CHANGED", "agencyId",
                    oldAgency != null ? oldAgency.toString() : null,
                    saved.getAgencyId() != null ? saved.getAgencyId().toString() : null,
                    "Changement d'agence");
        }
        return saved;
    }

    /**
     * Suspend un collaborateur et révoque immédiatement son compte utilisateur et ses refresh tokens (RG-05).
     */
    @Transactional
    public StaffMember suspend(Long id, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour suspendre un collaborateur.");
        }
        StaffMember member = getById(id);
        if (member.getStatus() == StaffStatus.EXITED) {
            throw new CustomValidationException("Impossible de suspendre un collaborateur déjà sorti.");
        }
        String oldStatus = member.getStatus().name();
        member.setStatus(StaffStatus.SUSPENDED);
        member.setSuspendedAt(LocalDateTime.now(clock));
        member.setSuspensionReason(reason.trim());
        StaffMember saved = staffMemberRepository.save(member);

        if (member.getUserId() != null) {
            userService.setActive(member.getUserId(), false);
        }
        closeCommercialAssignment(member, LocalDate.now(clock));
        recordHistory(saved.getId(), "SUSPENDED", "status", oldStatus, StaffStatus.SUSPENDED.name(), reason.trim());
        return saved;
    }

    @Transactional
    public StaffMember reactivate(Long id, String reason) {
        StaffMember member = getById(id);
        if (member.getStatus() != StaffStatus.SUSPENDED && member.getStatus() != StaffStatus.ON_LEAVE) {
            throw new CustomValidationException("Seul un collaborateur suspendu ou en congé peut être réactivé.");
        }
        String oldStatus = member.getStatus().name();
        member.setStatus(StaffStatus.ACTIVE);
        member.setSuspendedAt(null);
        member.setSuspensionReason(null);
        StaffMember saved = staffMemberRepository.save(member);

        if (member.getUserId() != null) {
            userService.setActive(member.getUserId(), true);
        }
        recordHistory(saved.getId(), "REACTIVATED", "status", oldStatus, StaffStatus.ACTIVE.name(),
                StringUtils.hasText(reason) ? reason.trim() : "Réactivation du collaborateur");
        return saved;
    }

    @Transactional
    public StaffMember markExited(Long id, LocalDate exitDate, String reason) {
        StaffMember member = getById(id);
        String oldStatus = member.getStatus().name();
        member.setStatus(StaffStatus.EXITED);
        member.setExitedAt(exitDate != null ? exitDate : LocalDate.now(clock));
        member.setExitReason(reason);
        StaffMember saved = staffMemberRepository.save(member);
        if (member.getUserId() != null) {
            userService.setActive(member.getUserId(), false);
        }
        closeCommercialAssignment(member, saved.getExitedAt());
        recordHistory(saved.getId(), "EXITED", "status", oldStatus, StaffStatus.EXITED.name(), reason);
        return saved;
    }

    private void closeCommercialAssignment(StaffMember member, LocalDate effectiveDate) {
        if (member.getPromoterId() == null) {
            return;
        }
        assignmentService.closeOpenAssignmentsForPerson(member.getPromoterId(), effectiveDate);
    }

    public List<StaffChangeHistory> listHistory(Long staffMemberId) {
        getById(staffMemberId);
        return historyRepository.findByStaffMemberIdOrderByOccurredAtDesc(staffMemberId);
    }

    public List<StaffDocument> listDocuments(Long staffMemberId) {
        getById(staffMemberId);
        return staffDocumentRepository.findByStaffMemberIdOrderByIdDesc(staffMemberId);
    }

    @Transactional
    public StaffDocument addDocument(Long staffMemberId, StaffDocumentCommand cmd) {
        getById(staffMemberId);
        if (!StringUtils.hasText(cmd.documentType()) || !StringUtils.hasText(cmd.title())) {
            throw new CustomValidationException("Le type et le titre du document sont obligatoires.");
        }
        StaffDocument doc = new StaffDocument();
        doc.setStaffMemberId(staffMemberId);
        doc.setDocumentType(cmd.documentType().trim().toUpperCase());
        doc.setTitle(cmd.title().trim());
        doc.setFileName(cmd.fileName());
        doc.setContentType(cmd.contentType());
        doc.setObjectKey(cmd.objectKey());
        doc.setExpiresOn(cmd.expiresOn());
        doc.setNotes(cmd.notes());
        doc.setState(State.ENABLED);
        StaffDocument saved = staffDocumentRepository.save(doc);
        recordHistory(staffMemberId, "DOCUMENT_ADDED", "document", null, saved.getTitle(), saved.getDocumentType());
        return saved;
    }

    public Long resolveAgencyScope(Long requestedAgencyId) {
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (currentAgency != null) {
            if (requestedAgencyId != null && !currentAgency.equals(requestedAgencyId)) {
                throw new CustomValidationException("Accès refusé aux données d'une autre agence.");
            }
            return currentAgency;
        }
        return requestedAgencyId;
    }

    public void assertAgencyAccess(Long entityAgencyId) {
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (currentAgency != null && entityAgencyId != null && !currentAgency.equals(entityAgencyId)) {
            throw new CustomValidationException("Accès refusé aux données d'une autre agence.");
        }
    }

    public void recordHistory(Long staffMemberId, String eventType, String field,
                              String oldValue, String newValue, String reason) {
        StaffChangeHistory entry = new StaffChangeHistory();
        entry.setStaffMemberId(staffMemberId);
        entry.setEventType(eventType);
        entry.setFieldName(field);
        entry.setOldValue(oldValue);
        entry.setNewValue(newValue);
        entry.setReason(reason);
        entry.setPerformedBy(currentUsername());
        entry.setOccurredAt(LocalDateTime.now(clock));
        historyRepository.save(entry);
    }

    private void applyEditableFields(StaffMember member, StaffWriteCommand cmd, String roleCode) {
        if (StringUtils.hasText(cmd.firstName())) {
            member.setFirstName(cmd.firstName().trim());
        }
        if (StringUtils.hasText(cmd.lastName())) {
            member.setLastName(cmd.lastName().trim());
        }
        member.setFullName((member.getFirstName() + " " + member.getLastName()).trim());
        member.setGender(cmd.gender());
        member.setDateOfBirth(cmd.dateOfBirth());
        member.setPhoneNumber(cmd.phoneNumber());
        member.setSecondaryPhone(cmd.secondaryPhone());
        member.setEmail(cmd.email());
        member.setAddress(cmd.address());
        member.setNationalIdType(cmd.nationalIdType());
        member.setNationalIdNumber(cmd.nationalIdNumber());
        member.setEmergencyContactName(cmd.emergencyContactName());
        member.setEmergencyContactPhone(cmd.emergencyContactPhone());
        member.setJobRoleCode(roleCode);
        if (cmd.hireDate() != null) {
            member.setHireDate(cmd.hireDate());
        }
        if (cmd.preferredPaymentMode() != null) {
            member.setPreferredPaymentMode(cmd.preferredPaymentMode());
        }
        member.setMobileMoneyNumber(cmd.mobileMoneyNumber());
        member.setMobileMoneyProvider(cmd.mobileMoneyProvider());
        member.setBankAccountIban(cmd.bankAccountIban());
        member.setBankName(cmd.bankName());
        member.setNotes(cmd.notes());
    }

    private String generateMatricule() {
        long count = staffMemberRepository.count() + 1;
        String candidate = String.format("EMP-%05d", count);
        while (staffMemberRepository.existsByMatriculeIgnoreCase(candidate)) {
            count++;
            candidate = String.format("EMP-%05d", count);
        }
        return candidate;
    }

    private String currentUsername() {
        try {
            User current = userService.getCurrentUser();
            if (current != null && StringUtils.hasText(current.getUsername())) {
                return current.getUsername();
            }
        } catch (Exception ignored) {
            // fallback when invoked outside web security context
        }
        return "System";
    }

    public record StaffWriteCommand(
            String matricule,
            Long agencyId,
            Long userId,
            Long promoterId,
            String firstName,
            String lastName,
            String gender,
            LocalDate dateOfBirth,
            String phoneNumber,
            String secondaryPhone,
            String email,
            String address,
            String nationalIdType,
            String nationalIdNumber,
            String emergencyContactName,
            String emergencyContactPhone,
            String jobRoleCode,
            LocalDate hireDate,
            StaffPaymentMode preferredPaymentMode,
            String mobileMoneyNumber,
            String mobileMoneyProvider,
            String bankAccountIban,
            String bankName,
            String notes
    ) {}

    public record StaffDocumentCommand(
            String documentType,
            String title,
            String fileName,
            String contentType,
            String objectKey,
            LocalDate expiresOn,
            String notes
    ) {}
}
