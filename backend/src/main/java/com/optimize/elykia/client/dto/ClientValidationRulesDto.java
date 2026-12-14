package com.optimize.elykia.client.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Règles communes de validation d'une fiche client (RG-01, RG-03), exposées au Web, Mobile et Espace client.
 */
public record ClientValidationRulesDto(
        int minAge,
        boolean contactPersonRequired,
        boolean idCardPhotoRequired,
        boolean strictValidationEnabled,
        int activeCycleYear,
        List<String> allowedPhonePrefixes,
        List<String> forbiddenGenericPhones,
        List<String> forbiddenGenericCardIds,
        List<IdCardTypeDto> idCardTypes,
        LocalDateTime updatedAt,
        String updatedBy
) {
    public record IdCardTypeDto(
            Long id,
            String code,
            String label,
            String regexPattern,
            int minLength,
            int maxLength,
            boolean active
    ) {
    }
}
