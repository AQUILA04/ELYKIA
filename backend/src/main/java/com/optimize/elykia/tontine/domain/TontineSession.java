package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentMode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "tontine_session")
@Getter
@Setter
@NoArgsConstructor
public class TontineSession extends BaseEntity<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Multi-agency scope (FK agency.id). */
    @Column(name = "agency_id")
    private Long agencyId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TontineSessionKind kind = TontineSessionKind.ANNUAL;

    @Column(nullable = false)
    private Integer year;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TontineSessionStatus status = TontineSessionStatus.ACTIVE;

    @OneToMany(mappedBy = "tontineSession", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    @JsonIgnore
    private List<TontineMember> members = new ArrayList<>();

    @Column(precision = 19, scale = 2)
    private BigDecimal totalRevenue = TontineMoney.ZERO;

    /** Réajustement de la part société : obligatoire, facultatif ou désactivé pour cette session. */
    @Enumerated(EnumType.STRING)
    @Column(name = "society_share_adjustment_mode", length = 20)
    private TontineSocietyShareAdjustmentMode societyShareAdjustmentMode = TontineSocietyShareAdjustmentMode.DISABLED;

    /** Clôture automatique à la date de fin de collecte (paramètre de la session, décision q. 4). */
    @Column(name = "auto_close_enabled", nullable = false)
    private Boolean autoCloseEnabled = Boolean.TRUE;

    /** Règle de clôture automatique (END_DATE par défaut). */
    @Column(name = "closure_rule", nullable = false, length = 30)
    private String closureRule = "END_DATE";

    @Column(name = "extended_until")
    private LocalDate extendedUntil;

    @Column(name = "extension_reason", length = 500)
    private String extensionReason;

    @Column(name = "extended_by", length = 100)
    private String extendedBy;

    @Column(name = "extended_at")
    private java.time.LocalDateTime extendedAt;

    /** Droit d'entrée des inscriptions staff. {@code 0} = adhésion gratuite pour cette source. */
    @Column(name = "membership_fee_staff", nullable = false, precision = 19, scale = 2)
    private BigDecimal membershipFeeStaff = TontineMoney.ZERO;

    /** Droit d'entrée des demandes espace client. {@code 0} = adhésion gratuite pour cette source. */
    @Column(name = "membership_fee_customer_space", nullable = false, precision = 19, scale = 2)
    private BigDecimal membershipFeeCustomerSpace = TontineMoney.ZERO;

    public LocalDate effectiveEndDate() {
        if (extendedUntil != null && (endDate == null || extendedUntil.isAfter(endDate))) {
            return extendedUntil;
        }
        return endDate;
    }
}
