package com.optimize.elykia.inventory.domain;

import com.optimize.common.entities.exception.CustomValidationException;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "stock_count")
@Getter
@Setter
@NoArgsConstructor
public class StockCount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference", nullable = false, unique = true, length = 60)
    private String reference;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "count_type", nullable = false, length = 20)
    private StockCountType countType = StockCountType.FULL;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StockCountStatus status = StockCountStatus.PLANNED;

    @Column(name = "planned_date", nullable = false)
    private LocalDate plannedDate = LocalDate.now(ZoneOffset.UTC);

    @Column(name = "blind_count", nullable = false)
    private Boolean blindCount = true;

    @Column(name = "second_count_enabled", nullable = false)
    private Boolean secondCountEnabled = true;

    @Column(name = "freeze_positions", nullable = false)
    private Boolean freezePositions = true;

    @Column(name = "scope_description", length = 500)
    private String scopeDescription;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now(ZoneOffset.UTC);

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "started_by", length = 100)
    private String startedBy;

    @Column(name = "counting_finished_at")
    private LocalDateTime countingFinishedAt;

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

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @OneToMany(mappedBy = "stockCount", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StockCountLine> lines = new ArrayList<>();

    public void start(String actor) {
        if (status != StockCountStatus.PLANNED) {
            throw new CustomValidationException("Seule une campagne planifiée peut être démarrée.");
        }
        this.status = StockCountStatus.COUNTING;
        this.startedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.startedBy = actor;
    }

    public void finishCounting() {
        if (status != StockCountStatus.COUNTING) {
            throw new CustomValidationException("La campagne n'est pas en cours de comptage.");
        }
        this.status = StockCountStatus.REVIEW;
        this.countingFinishedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public void submit(String actor) {
        if (status != StockCountStatus.REVIEW) {
            throw new CustomValidationException("La campagne doit être en revue avant soumission.");
        }
        this.submittedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.submittedBy = actor;
    }

    public void approve(String actor) {
        if (status != StockCountStatus.REVIEW) {
            throw new CustomValidationException("Seule une campagne en revue peut être approuvée.");
        }
        if (actor != null && actor.equals(this.submittedBy)) {
            throw new CustomValidationException("L'auteur de la soumission ne peut pas approuver son propre inventaire.");
        }
        this.status = StockCountStatus.APPROVED;
        this.approvedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.approvedBy = actor;
    }

    public void markPosted(String actor) {
        if (status != StockCountStatus.APPROVED) {
            throw new CustomValidationException("Seule une campagne approuvée peut être passée en stock.");
        }
        this.status = StockCountStatus.POSTED;
        this.postedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.postedBy = actor;
    }

    public void returnToCounting() {
        if (status != StockCountStatus.REVIEW) {
            throw new CustomValidationException("Impossible de renvoyer en comptage depuis l'état " + status);
        }
        this.status = StockCountStatus.COUNTING;
    }

    public void cancel(String actor) {
        if (status == StockCountStatus.POSTED || status == StockCountStatus.CANCELLED) {
            throw new CustomValidationException("Cette campagne ne peut plus être annulée.");
        }
        this.status = StockCountStatus.CANCELLED;
        this.cancelledAt = LocalDateTime.now(ZoneOffset.UTC);
        this.cancelledBy = actor;
    }
}
