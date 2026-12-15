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
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "staff_exit_settlement")
@Getter
@Setter
public class StaffExitSettlement extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "staff_member_id", nullable = false)
    private Long staffMemberId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "exit_date", nullable = false)
    private LocalDate exitDate;

    @Column(name = "exit_reason", nullable = false, length = 500)
    private String exitReason;

    @Column(name = "chk_contract_terminated", nullable = false)
    private boolean chkContractTerminated = false;

    @Column(name = "chk_account_revoked", nullable = false)
    private boolean chkAccountRevoked = false;

    @Column(name = "chk_stock_returned", nullable = false)
    private boolean chkStockReturned = false;

    @Column(name = "chk_cash_gaps_cleared", nullable = false)
    private boolean chkCashGapsCleared = false;

    @Column(name = "chk_credit_balance_refunded", nullable = false)
    private boolean chkCreditBalanceRefunded = false;

    @Column(name = "chk_loans_and_debts_settled", nullable = false)
    private boolean chkLoansAndDebtsSettled = false;

    @Column(name = "prorated_salary", nullable = false, precision = 15, scale = 2)
    private BigDecimal proratedSalary = BigDecimal.ZERO;

    @Column(name = "unpaid_commissions", nullable = false, precision = 15, scale = 2)
    private BigDecimal unpaidCommissions = BigDecimal.ZERO;

    @Column(name = "credit_balance_refund", nullable = false, precision = 15, scale = 2)
    private BigDecimal creditBalanceRefund = BigDecimal.ZERO;

    @Column(name = "exit_indemnity", nullable = false, precision = 15, scale = 2)
    private BigDecimal exitIndemnity = BigDecimal.ZERO;

    @Column(name = "remaining_deductions", nullable = false, precision = 15, scale = 2)
    private BigDecimal remainingDeductions = BigDecimal.ZERO;

    @Column(name = "net_exit_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal netExitAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StaffExitSettlementStatus status = StaffExitSettlementStatus.DRAFT;

    @Column(name = "validated_by", length = 120)
    private String validatedBy;

    @Column(name = "validated_at")
    private LocalDateTime validatedAt;

    @Column(name = "paid_by", length = 120)
    private String paidBy;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    public boolean isChecklistComplete() {
        return chkContractTerminated
                && chkAccountRevoked
                && chkStockReturned
                && chkCashGapsCleared
                && chkCreditBalanceRefunded
                && chkLoansAndDebtsSettled;
    }
}
