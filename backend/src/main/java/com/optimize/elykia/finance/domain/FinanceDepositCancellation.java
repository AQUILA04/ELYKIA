package com.optimize.elykia.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "finance_deposit_cancellation")
@Getter
@Setter
public class FinanceDepositCancellation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "deposit_id", nullable = false, unique = true)
    private Long depositId;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "cancelled_by", nullable = false, length = 120)
    private String cancelledBy;

    @Column(name = "cancelled_at", nullable = false)
    private LocalDateTime cancelledAt;

    @Column(name = "window_days")
    private Integer windowDays;
}
