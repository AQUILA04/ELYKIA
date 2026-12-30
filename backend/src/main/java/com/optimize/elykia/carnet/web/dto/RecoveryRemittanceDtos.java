package com.optimize.elykia.carnet.web.dto;

import com.optimize.elykia.carnet.domain.RmCancelRequestStatus;
import com.optimize.elykia.carnet.domain.RmRemittanceStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class RecoveryRemittanceDtos {

    private RecoveryRemittanceDtos() {}

    public record CommercialBreakdownItem(
            String commercialUsername,
            int operationsCount,
            BigDecimal amount
    ) {}

    public record PendingOperationItem(
            Long id,
            String reference,
            String receiptNumber,
            String authenticityCode,
            LocalDate operationDate,
            Long creditId,
            String creditReference,
            String clientName,
            String commercialUsername,
            BigDecimal amountCollected,
            boolean partial
    ) {}

    public record PendingBalanceView(
            String recoveryManagerUsername,
            Long agencyId,
            int operationsCount,
            BigDecimal totalCashInHand,
            List<CommercialBreakdownItem> byCommercial,
            List<PendingOperationItem> operations
    ) {}

    public record SubmitRemittanceRequest(
            @NotNull @DecimalMin("0.01") BigDecimal declaredAmount,
            String ticketingJson,
            String note
    ) {}

    public record ValidateRemittanceRequest(
            @NotNull @DecimalMin("0.01") BigDecimal receivedAmount,
            String note
    ) {}

    public record RejectRemittanceRequest(
            @NotBlank String reason
    ) {}

    public record RemittanceView(
            Long id,
            Long agencyId,
            String reference,
            String authenticityCode,
            String recoveryManagerUsername,
            LocalDate businessDate,
            int operationsCount,
            BigDecimal expectedAmount,
            BigDecimal declaredAmount,
            BigDecimal receivedAmount,
            BigDecimal gapAmount,
            String ticketingJson,
            List<CommercialBreakdownItem> commercialBreakdown,
            RmRemittanceStatus status,
            String receivedBy,
            LocalDateTime receivedAt,
            String rejectionReason,
            String note
    ) {}

    public record CreateCancelRequest(
            @NotBlank String reason
    ) {}

    public record DecideCancelRequest(
            String decisionNote
    ) {}

    public record CancelRequestView(
            Long id,
            Long agencyId,
            Long operationId,
            Long creditId,
            String creditReference,
            String clientName,
            BigDecimal amountCollected,
            String requestedBy,
            LocalDateTime requestedAt,
            String reason,
            RmCancelRequestStatus status,
            String decidedBy,
            LocalDateTime decidedAt,
            String decisionNote
    ) {}

    public record ReceiptVerificationView(
            boolean valid,
            String documentType,
            String reference,
            String authenticityCode,
            LocalDate date,
            String actorUsername,
            String clientName,
            BigDecimal amount,
            String status
    ) {}
}
