package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.tontine.domain.TontineAdminToolApproval;
import com.optimize.elykia.tontine.domain.TontineAdminToolStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineAdminToolApprovalRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Lot 6 (§5.9 q. 12) : double validation GES + ADM obligatoire pour les outils lourds d'administration
 * tontine (archivage / remise à zéro globale, annulation en masse d'un commercial).
 */
@Service
public class TontineAdminToolApprovalService {

    private final TontineAdminToolApprovalRepository repository;
    private final UserService userService;
    private Clock clock = Clock.systemDefaultZone();

    @Autowired
    public TontineAdminToolApprovalService(TontineAdminToolApprovalRepository repository, UserService userService) {
        this.repository = repository;
        this.userService = userService;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public TontineAdminToolApproval requestApproval(
            String toolType,
            String scopeLabel,
            String commercialUsername,
            Integer sessionYear,
            String previewSummary,
            String reason) {
        if (!StringUtils.hasText(toolType) || !StringUtils.hasText(scopeLabel)) {
            throw new CustomValidationException("Précisez le type d'opération et le périmètre.");
        }
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour demander une opération d'administration.");
        }
        if (!StringUtils.hasText(previewSummary)) {
            throw new CustomValidationException("Un aperçu chiffré est obligatoire avant toute demande d'opération lourde.");
        }
        TontineAdminToolApproval approval = new TontineAdminToolApproval();
        approval.setAgencyId(AgencyContext.getCurrentAgencyId());
        approval.setToolType(toolType.trim().toUpperCase());
        approval.setScopeLabel(scopeLabel.trim());
        approval.setCommercialUsername(StringUtils.hasText(commercialUsername) ? commercialUsername.trim() : null);
        approval.setSessionYear(sessionYear);
        approval.setPreviewSummary(previewSummary.trim());
        approval.setReason(reason.trim());
        approval.setStatus(TontineAdminToolStatus.REQUESTED);
        approval.setRequestedBy(currentUsername());
        approval.setRequestedAt(LocalDateTime.now(clock));
        return repository.save(approval);
    }

    @Transactional
    public TontineAdminToolApproval decide(Long approvalId, boolean approve, String decisionNote) {
        TontineAdminToolApproval approval = repository.findById(approvalId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'opération introuvable."));
        if (approval.getStatus() != TontineAdminToolStatus.REQUESTED) {
            throw new CustomValidationException("Cette demande a déjà été décidée.");
        }
        String actor = currentUsername();
        // Règle des 4 yeux : le demandeur ne peut pas approuver sa propre demande d'opération globale.
        if (approve && actor.equalsIgnoreCase(approval.getRequestedBy())) {
            throw new CustomValidationException(
                    "Double validation obligatoire : l'administrateur approbateur doit être distinct du demandeur.");
        }
        if (!approve && !StringUtils.hasText(decisionNote)) {
            throw new CustomValidationException("Indiquez le motif du refus.");
        }
        approval.setStatus(approve ? TontineAdminToolStatus.APPROVED : TontineAdminToolStatus.REJECTED);
        approval.setApprovedBy(actor);
        approval.setApprovedAt(LocalDateTime.now(clock));
        approval.setDecisionNote(StringUtils.hasText(decisionNote) ? decisionNote.trim() : null);
        return repository.save(approval);
    }

    @Transactional
    public TontineAdminToolApproval markExecuted(Long approvalId, String resultSummary) {
        TontineAdminToolApproval approval = repository.findById(approvalId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'opération introuvable."));
        if (approval.getStatus() != TontineAdminToolStatus.APPROVED) {
            throw new CustomValidationException("L'opération doit d'abord recevoir l'approbation administrateur.");
        }
        approval.setStatus(TontineAdminToolStatus.EXECUTED);
        approval.setExecutedAt(LocalDateTime.now(clock));
        approval.setExecutionResult(resultSummary);
        return repository.save(approval);
    }

    @Transactional(readOnly = true)
    public Page<TontineAdminToolApproval> search(Long agencyId, TontineAdminToolStatus status, Pageable pageable) {
        Long effectiveAgency = agencyId != null ? agencyId : AgencyContext.getCurrentAgencyId();
        return repository.search(effectiveAgency, status, pageable);
    }

    private String currentUsername() {
        User user = userService != null ? userService.getCurrentUser() : null;
        return user != null && StringUtils.hasText(user.getUsername()) ? user.getUsername() : "system";
    }
}
