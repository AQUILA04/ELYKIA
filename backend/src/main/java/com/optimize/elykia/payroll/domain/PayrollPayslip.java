package com.optimize.elykia.payroll.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "payroll_payslip")
@Getter
@Setter
public class PayrollPayslip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payroll_run_id", nullable = false)
    private Long payrollRunId;

    @Column(name = "staff_member_id", nullable = false)
    private Long staffMemberId;

    @Column(name = "staff_contract_id")
    private Long staffContractId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "payroll_month", nullable = false, length = 7)
    private String payrollMonth;

    @Column(name = "matricule", nullable = false, length = 40)
    private String matricule;

    @Column(name = "staff_full_name", nullable = false, length = 255)
    private String staffFullName;

    @Column(name = "job_role_code", nullable = false, length = 40)
    private String jobRoleCode;

    @Column(name = "authenticity_code", nullable = false, unique = true, length = 40)
    private String authenticityCode;

    @Column(name = "base_salary_prorated", nullable = false, precision = 15, scale = 2)
    private BigDecimal baseSalaryProrated = BigDecimal.ZERO;

    @Column(name = "variable_earnings", nullable = false, precision = 15, scale = 2)
    private BigDecimal variableEarnings = BigDecimal.ZERO;

    @Column(name = "bonuses", nullable = false, precision = 15, scale = 2)
    private BigDecimal bonuses = BigDecimal.ZERO;

    @Column(name = "gross_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal grossTotal = BigDecimal.ZERO;

    @Column(name = "deductions_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal deductionsTotal = BigDecimal.ZERO;

    @Column(name = "carried_over_deductions", nullable = false, precision = 15, scale = 2)
    private BigDecimal carriedOverDeductions = BigDecimal.ZERO;

    @Column(name = "net_payable", nullable = false, precision = 15, scale = 2)
    private BigDecimal netPayable = BigDecimal.ZERO;

    @Column(name = "paid_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 30)
    private PayrollPaymentStatus paymentStatus = PayrollPaymentStatus.UNPAID;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    @OneToMany(mappedBy = "payslip", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("sortOrder ASC, id ASC")
    private List<PayrollPayslipLine> lines = new ArrayList<>();

    public void addLine(PayrollPayslipLine line) {
        line.setPayslip(this);
        this.lines.add(line);
    }
}
