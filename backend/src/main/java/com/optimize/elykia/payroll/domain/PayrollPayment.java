package com.optimize.elykia.payroll.domain;

import com.optimize.elykia.organization.domain.StaffPaymentMode;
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
import java.time.LocalDateTime;

@Entity
@Table(name = "payroll_payment")
@Getter
@Setter
public class PayrollPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payslip_id", nullable = false)
    private Long payslipId;

    @Column(name = "payroll_run_id", nullable = false)
    private Long payrollRunId;

    @Column(name = "staff_member_id", nullable = false)
    private Long staffMemberId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 30)
    private StaffPaymentMode paymentMode;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "external_reference", length = 120)
    private String externalReference;

    @Column(name = "treasury_movement_ref", length = 120)
    private String treasuryMovementRef;

    @Column(name = "expense_id")
    private Long expenseId;

    @Column(name = "paid_by", nullable = false, length = 120)
    private String paidBy;

    @Column(name = "paid_at", nullable = false)
    private LocalDateTime paidAt;

    @Column(name = "notes", length = 400)
    private String notes;
}
