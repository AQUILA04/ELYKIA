package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineEnrolmentOrigin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class RmEnrolmentDtos {

    private RmEnrolmentDtos() {
    }

    /** {@code fieldControl} est obligatoire sur une session clôturée (RG-43). */
    public record EnrolRequest(@NotNull @Valid TontineMemberDto member,
                               @Valid CreateTontineMemberFieldControlDto fieldControl) {
    }

    public record RejectRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record ReassignRequest(@NotBlank String commercialUsername) {
    }

    public record SettingsView(boolean directAcceptance) {
    }

    public record EnrolmentView(
            Long memberId,
            Long sessionId,
            String sessionName,
            Long clientId,
            String clientName,
            String commercialUsername,
            String enrolledBy,
            TontineEnrolmentOrigin origin,
            boolean lateEnrolment,
            TontineAcknowledgementStatus status,
            String acknowledgedBy,
            LocalDateTime acknowledgedAt,
            String rejectedReason,
            LocalDateTime registrationDate,
            Double dailyStake) {
    }
}
