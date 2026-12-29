package com.optimize.elykia.client.dto;

import com.optimize.elykia.client.entity.ClientSecretaryVerificationHistory;
import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;

import java.time.LocalDateTime;

public record ClientSecretaryVerificationHistoryDto(
        Long id,
        Long clientId,
        String actor,
        LocalDateTime changedAt,
        SecretaryVerificationStatus previousStatus,
        SecretaryVerificationStatus newStatus,
        String reason
) {
    public static ClientSecretaryVerificationHistoryDto from(ClientSecretaryVerificationHistory row) {
        return new ClientSecretaryVerificationHistoryDto(
                row.getId(),
                row.getClientId(),
                row.getActor(),
                row.getChangedAt(),
                row.getPreviousStatus(),
                row.getNewStatus(),
                row.getReason());
    }
}
