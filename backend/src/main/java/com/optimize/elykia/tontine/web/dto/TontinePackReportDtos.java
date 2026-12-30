package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class TontinePackReportDtos {

    private TontinePackReportDtos() {
    }

    public record ControlRow(
            Long memberId,
            String clientName,
            String commercialUsername,
            String enrolledBy,
            LocalDateTime registrationDate,
            TontineAcknowledgementStatus status,
            boolean late,
            Long confirmationDelayHours,
            String rejectedReason,
            int carnetGaps,
            int packCount) {
    }

    /** {@code packsPerMember} : nombre de packs suivis → nombre de membres de la session (0 = formule libre). */
    public record ControlReport(
            long pending,
            long acknowledged,
            long rejected,
            long late,
            Double averageConfirmationDelayHours,
            Map<Integer, Long> packsPerMember,
            List<ControlRow> rows) {
    }

    public record LifeEdition(
            Long packId,
            Long sessionId,
            String name,
            Long catalogVersionId,
            String status,
            int enrolledCount,
            Integer quota) {
    }

    public record LifeEvent(String action, String actor, LocalDateTime occurredAt, String reason) {
    }

    public record PackLife(Long packId, String name, List<LifeEvent> history, List<LifeEdition> editions) {
    }
}
