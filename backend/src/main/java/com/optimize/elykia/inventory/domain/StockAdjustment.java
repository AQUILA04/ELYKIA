package com.optimize.elykia.inventory.domain;

import com.optimize.common.entities.exception.CustomValidationException;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "stock_adjustment")
@Getter
@Setter
@NoArgsConstructor
public class StockAdjustment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference", nullable = false, unique = true, length = 60)
    private String reference;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "reason_code", nullable = false, length = 40)
    private String reasonCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin_type", nullable = false, length = 30)
    private StockAdjustmentOrigin originType = StockAdjustmentOrigin.MANUAL;

    @Column(name = "origin_id")
    private Long originId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StockAdjustmentStatus status = StockAdjustmentStatus.DRAFT;

    @Column(name = "total_value", nullable = false)
    private Double totalValue = 0.0;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "attachment_object_key", length = 500)
    private String attachmentObjectKey;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now(ZoneOffset.UTC);

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "submitted_by", length = 100)
    private String submittedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(name = "posted_at")
    private LocalDateTime postedAt;

    @Column(name = "posted_by", length = 100)
    private String postedBy;

    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;

    @Column(name = "rejected_by", length = 100)
    private String rejectedBy;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @OneToMany(mappedBy = "adjustment", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StockAdjustmentLine> lines = new ArrayList<>();

    public void addLine(StockAdjustmentLine line) {
        line.setAdjustment(this);
        this.lines.add(line);
        recalculateTotal();
    }

    public void recalculateTotal() {
        this.totalValue = this.lines.stream()
                .mapToDouble(l -> l.getTotalCost() != null ? l.getTotalCost() : 0.0)
                .sum();
    }

    public void submit(String actor) {
        if (status != StockAdjustmentStatus.DRAFT) {
            throw new CustomValidationException("Seul un ajustement en brouillon peut être soumis.");
        }
        if (lines.isEmpty()) {
            throw new CustomValidationException("Un ajustement doit contenir au moins une ligne.");
        }
        this.status = StockAdjustmentStatus.SUBMITTED;
        this.submittedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.submittedBy = actor;
    }

    public void approve(String actor) {
        if (status != StockAdjustmentStatus.SUBMITTED) {
            throw new CustomValidationException("Seul un ajustement soumis peut être approuvé.");
        }
        // Inventaire : la séparation est contrôlée sur la campagne (soumission ≠ approbation)
        if (actor != null && (actor.equals(this.createdBy) || actor.equals(this.submittedBy))
                && originType != StockAdjustmentOrigin.STOCK_COUNT) {
            throw new CustomValidationException("L'auteur d'un ajustement ne peut pas l'approuver (séparation des rôles).");
        }
        this.status = StockAdjustmentStatus.APPROVED;
        this.approvedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.approvedBy = actor;
    }

    public void markPosted(String actor) {
        if (status != StockAdjustmentStatus.APPROVED) {
            throw new CustomValidationException("Seul un ajustement approuvé peut être passé en stock.");
        }
        this.status = StockAdjustmentStatus.POSTED;
        this.postedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.postedBy = actor;
    }

    public void reject(String actor, String reason) {
        if (status != StockAdjustmentStatus.SUBMITTED && status != StockAdjustmentStatus.DRAFT) {
            throw new CustomValidationException("Cet ajustement ne peut pas être rejeté dans l'état " + status);
        }
        this.status = StockAdjustmentStatus.REJECTED;
        this.rejectedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.rejectedBy = actor;
        this.rejectionReason = reason;
    }
}
