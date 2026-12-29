package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pack prédéfini de tontine rattaché à une édition ({@link TontineSession}) — Lot 3.1.
 * Figé à la publication (RG-06, CH-09) ; quota protégé par verrou optimiste/pessimiste (RG-05).
 */
@Entity
@Table(name = "tontine_pack")
@Getter
@Setter
public class TontinePack {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tontine_session_id", nullable = false)
    private Long tontineSessionId;

    @Column(name = "catalog_pack_id", nullable = false)
    private Long catalogPackId;

    @Column(name = "catalog_pack_version_id", nullable = false)
    private Long catalogPackVersionId;

    @Column(name = "code", nullable = false, length = 60)
    private String code;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "image_object_key", length = 255)
    private String imageObjectKey;

    @Column(name = "scope_all_agencies", nullable = false)
    private boolean scopeAllAgencies = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "tontine_pack_agency", joinColumns = @JoinColumn(name = "pack_id"))
    @Column(name = "agency_id", nullable = false)
    private Set<Long> agencyIds = new HashSet<>();

    @Column(name = "retail_value", nullable = false, precision = 19, scale = 2)
    private BigDecimal retailValue = TontineMoney.ZERO;

    @Column(name = "pack_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal packPrice = TontineMoney.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal discountAmount = TontineMoney.ZERO;

    @Column(name = "discount_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal discountPercent = BigDecimal.ZERO;

    @Column(name = "associated_daily_stake", nullable = false, precision = 19, scale = 2)
    private BigDecimal associatedDailyStake = BigDecimal.valueOf(200);

    @Column(name = "estimated_cost", nullable = false, precision = 19, scale = 2)
    private BigDecimal estimatedCost = TontineMoney.ZERO;

    @Column(name = "estimated_margin", nullable = false, precision = 19, scale = 2)
    private BigDecimal estimatedMargin = TontineMoney.ZERO;

    @Column(name = "quota")
    private Integer quota;

    /** Fenêtre d'adhésion de l'offre ; une borne absente ne limite pas. */
    @Column(name = "enrollment_start_date")
    private LocalDate enrollmentStartDate;

    @Column(name = "enrollment_end_date")
    private LocalDate enrollmentEndDate;

    @Column(name = "enrolled_count", nullable = false)
    private int enrolledCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private TontinePackStatus status = TontinePackStatus.DRAFT;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "published_by", length = 120)
    private String publishedBy;

    @Column(name = "close_reason", length = 500)
    private String closeReason;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by", length = 120)
    private String createdBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 120)
    private String updatedBy;

    @OneToMany(mappedBy = "pack", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<TontinePackItem> items = new ArrayList<>();

    public boolean isAvailableForAgency(Long agencyId) {
        if (scopeAllAgencies) {
            return true;
        }
        return agencyId != null && agencyIds != null && agencyIds.contains(agencyId);
    }

    public boolean isOpenOn(LocalDate date) {
        return (enrollmentStartDate == null || !date.isBefore(enrollmentStartDate))
                && (enrollmentEndDate == null || !date.isAfter(enrollmentEndDate));
    }

    public boolean isQuotaReached() {
        return quota != null && quota > 0 && enrolledCount >= quota;
    }
}
