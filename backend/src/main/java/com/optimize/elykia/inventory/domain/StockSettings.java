package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Paramètres de contrôle et de tolérance du stock magasin (valeur entreprise si {@code agencyId == null},
 * surcharge agence sinon).
 */
@Entity
@Table(name = "stock_settings")
@Getter
@Setter
@NoArgsConstructor
public class StockSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", unique = true)
    private Long agencyId;

    @Column(name = "blind_count_default", nullable = false)
    private Boolean blindCountDefault = true;

    @Column(name = "second_count_enabled", nullable = false)
    private Boolean secondCountEnabled = true;

    @Column(name = "freeze_on_count_default", nullable = false)
    private Boolean freezeOnCountDefault = true;

    @Column(name = "tolerance_qty", nullable = false)
    private Integer toleranceQty = 1;

    @Column(name = "tolerance_percent", nullable = false)
    private Double tolerancePercent = 2.0;

    @Column(name = "tolerance_amount", nullable = false)
    private Double toleranceAmount = 5000.0;

    @Column(name = "manager_approval_threshold", nullable = false)
    private Double managerApprovalThreshold = 100000.0;

    @Column(name = "po_manager_approval_threshold", nullable = false)
    private Double poManagerApprovalThreshold = 500000.0;

    @Column(name = "reservation_expiry_days", nullable = false)
    private Integer reservationExpiryDays = 7;

    @Column(name = "default_lead_time_days", nullable = false)
    private Integer defaultLeadTimeDays = 7;

    /** Écart de prix (en %) au-delà duquel une réception exige un commentaire. */
    @Column(name = "price_tolerance_percent", nullable = false)
    private Double priceTolerancePercent = 20.0;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now(ZoneOffset.UTC);

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    public static StockSettings defaults(Long agencyId) {
        StockSettings s = new StockSettings();
        s.agencyId = agencyId;
        s.updatedAt = LocalDateTime.now(ZoneOffset.UTC);
        return s;
    }
}
