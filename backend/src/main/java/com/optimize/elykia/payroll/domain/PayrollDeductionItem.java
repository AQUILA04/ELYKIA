package com.optimize.elykia.payroll.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "payroll_deduction_item")
@Getter
@Setter
public class PayrollDeductionItem extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "staff_member_id", nullable = false)
    private Long staffMemberId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "payroll_month", nullable = false, length = 7)
    private String payrollMonth;

    @Enumerated(EnumType.STRING)
    @Column(name = "deduction_type", nullable = false, length = 40)
    private PayrollDeductionType deductionType;

    @Column(name = "priority_order", nullable = false)
    private int priorityOrder = 30;

    @Column(name = "label", nullable = false, length = 200)
    private String label;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "applied_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal appliedAmount = BigDecimal.ZERO;

    @Column(name = "carried_over_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal carriedOverAmount = BigDecimal.ZERO;

    @Column(name = "debt_document_id")
    private Long debtDocumentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PayrollDeductionStatus status = PayrollDeductionStatus.PENDING;

    @Column(name = "applied_in_run_id")
    private Long appliedInRunId;
}
