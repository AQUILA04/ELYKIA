package com.optimize.elykia.core.entity.carnet;

import com.optimize.common.entities.entity.BaseEntity;
import com.optimize.elykia.core.enumaration.CarnetEcartAlignmentAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "carnet_ecart_credit_alignment")
@Getter
@Setter
@NoArgsConstructor
public class CarnetEcartCreditAlignment extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "decision_id", nullable = false)
    private Long decisionId;

    @Column(name = "credit_id", nullable = false)
    private Long creditId;

    @Column(name = "timeline_id", nullable = false)
    private Long timelineId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CarnetEcartAlignmentAction action;

    @Column(nullable = false)
    private Double amount;

    @Column(length = 64)
    private String reference;

    @Column(name = "operation_date")
    private LocalDate operationDate;

    @Column(name = "commercial_username", nullable = false, length = 100)
    private String commercialUsername;

    @Column(name = "reliquat_generated_amount", nullable = false)
    private Double reliquatGeneratedAmount = 0d;

    @Column(name = "reliquat_used_amount", nullable = false)
    private Double reliquatUsedAmount = 0d;

    @Column(name = "reverted_at")
    private LocalDateTime revertedAt;

    @Column(name = "reverted_by", length = 100)
    private String revertedBy;
}
