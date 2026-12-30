package com.optimize.elykia.carnet.web.dto;

import com.optimize.elykia.carnet.domain.RecoveryCaseStage;
import com.optimize.elykia.carnet.domain.RecoveryPromiseStatus;
import com.optimize.elykia.carnet.domain.RecoveryVisitChannel;
import com.optimize.elykia.carnet.domain.RecoveryVisitOutcome;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public final class RecoveryCrmDtos {

    private RecoveryCrmDtos() {}

    public record CreateVisitRequest(
            UUID syncUid,
            @NotNull Long creditId,
            LocalDate visitDate,
            @NotNull RecoveryVisitChannel channel,
            @NotNull RecoveryVisitOutcome outcome,
            String note,
            Double latitude,
            Double longitude,
            String photoObjectKey,
            BigDecimal promisedAmount,
            LocalDate promiseDueDate
    ) {}

    public record VisitView(
            Long id,
            UUID syncUid,
            Long agencyId,
            Long creditId,
            Long clientId,
            String recoveryManagerUsername,
            String commercialUsername,
            LocalDate visitDate,
            RecoveryVisitChannel channel,
            RecoveryVisitOutcome outcome,
            String note,
            Double latitude,
            Double longitude,
            String photoObjectKey,
            Long createdPromiseId
    ) {}

    public record CreatePromiseRequest(
            UUID syncUid,
            @NotNull Long creditId,
            Long visitId,
            @NotNull @DecimalMin("1") BigDecimal promisedAmount,
            @NotNull LocalDate dueDate,
            String note
    ) {}

    public record PromiseView(
            Long id,
            UUID syncUid,
            Long agencyId,
            Long creditId,
            Long clientId,
            Long visitId,
            String recoveryManagerUsername,
            String commercialUsername,
            String clientName,
            String creditReference,
            BigDecimal promisedAmount,
            LocalDate dueDate,
            RecoveryPromiseStatus status,
            LocalDateTime resolvedAt,
            BigDecimal amountRealized,
            String note
    ) {}

    public record UpdateCaseStageRequest(
            @NotNull RecoveryCaseStage stage,
            String reason,
            String assignedRmUsername
    ) {}

    public record DecideCaseRequest(
            @NotNull RecoveryCaseStage stage,
            String decisionNote
    ) {}

    public record CaseStatusView(
            Long creditId,
            Long agencyId,
            Long clientId,
            String clientName,
            String creditReference,
            String commercialUsername,
            RecoveryCaseStage stage,
            String assignedRmUsername,
            LocalDateTime escalatedAt,
            String escalatedBy,
            String escalationReason,
            String managerDecision,
            String managerDecidedBy,
            LocalDateTime managerDecidedAt
    ) {}
}
