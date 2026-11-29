package com.optimize.elykia.inventory.domain;

import com.optimize.common.entities.exception.CustomValidationException;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "stock_period",
        uniqueConstraints = @UniqueConstraint(name = "uq_stock_period_agency_ym",
                columnNames = {"agency_id", "period_year", "period_month"}))
@Getter
@Setter
@NoArgsConstructor
public class StockPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "period_year", nullable = false)
    private Integer periodYear;

    @Column(name = "period_month", nullable = false)
    private Integer periodMonth;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StockPeriodStatus status = StockPeriodStatus.OPEN;

    @Column(name = "closing_started_at")
    private LocalDateTime closingStartedAt;

    @Column(name = "closing_started_by", length = 100)
    private String closingStartedBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "closed_by", length = 100)
    private String closedBy;

    @Column(name = "reopened_at")
    private LocalDateTime reopenedAt;

    @Column(name = "reopened_by", length = 100)
    private String reopenedBy;

    @Column(name = "reopen_reason", length = 500)
    private String reopenReason;

    @Column(name = "total_valuation", nullable = false)
    private Double totalValuation = 0.0;

    @Column(name = "total_articles", nullable = false)
    private Integer totalArticles = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now(ZoneOffset.UTC);

    public void startClosing(String actor) {
        if (status != StockPeriodStatus.OPEN) {
            throw new CustomValidationException("Seule une période ouverte peut passer en clôture.");
        }
        this.status = StockPeriodStatus.CLOSING;
        this.closingStartedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.closingStartedBy = actor;
    }

    public void close(String actor, double totalValuation, int totalArticles) {
        if (status != StockPeriodStatus.CLOSING && status != StockPeriodStatus.OPEN) {
            throw new CustomValidationException("Cette période est déjà clôturée.");
        }
        this.status = StockPeriodStatus.CLOSED;
        this.closedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.closedBy = actor;
        this.totalValuation = totalValuation;
        this.totalArticles = totalArticles;
    }

    public void reopen(String actor, String reason) {
        if (status != StockPeriodStatus.CLOSED) {
            throw new CustomValidationException("Seule une période clôturée peut être rouverte.");
        }
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException("Un motif est obligatoire pour rouvrir une période clôturée.");
        }
        this.status = StockPeriodStatus.OPEN;
        this.reopenedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.reopenedBy = actor;
        this.reopenReason = reason;
    }
}
