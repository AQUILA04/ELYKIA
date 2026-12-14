package com.optimize.elykia.client.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Configuration singleton des critères communs de validation des fiches clients (RG-03).
 */
@Entity
@Table(name = "client_validation_config")
@Getter
@Setter
public class ClientValidationConfig {

    public static final Long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(name = "min_age", nullable = false)
    private int minAge = 18;

    @Column(name = "contact_person_required", nullable = false)
    private boolean contactPersonRequired = false;

    @Column(name = "id_card_photo_required", nullable = false)
    private boolean idCardPhotoRequired = true;

    @Column(name = "strict_validation_enabled", nullable = false)
    private boolean strictValidationEnabled = true;

    @Column(name = "allowed_phone_prefixes", nullable = false, columnDefinition = "TEXT")
    private String allowedPhonePrefixes = "70,71,72,78,79,90,91,92,93,96,97,98,99";

    @Column(name = "forbidden_generic_phones", nullable = false, columnDefinition = "TEXT")
    private String forbiddenGenericPhones = "96666666,92190477,92942691,92654127";

    @Column(name = "forbidden_generic_card_ids", nullable = false, columnDefinition = "TEXT")
    private String forbiddenGenericCardIds = "215723491254,213545654333333341";

    @Column(name = "active_cycle_year", nullable = false)
    private int activeCycleYear = 2027;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    public List<String> allowedPhonePrefixList() {
        return splitCsv(allowedPhonePrefixes);
    }

    public List<String> forbiddenGenericPhoneList() {
        return splitCsv(forbiddenGenericPhones);
    }

    public List<String> forbiddenGenericCardIdList() {
        return splitCsv(forbiddenGenericCardIds);
    }

    public static String joinCsv(List<String> items) {
        if (items == null) {
            return "";
        }
        return items.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .collect(Collectors.joining(","));
    }

    private static List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }
}
