package com.optimize.elykia.finance.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.Set;

/**
 * @deprecated bascule automatique de la journée comptable. Remplacée par {@code FinanceDay}.
 */
@Deprecated(since = "2.27.0", forRemoval = true)
@Entity
@Getter
@Setter
public class DailyAccounting extends BaseEntity<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Double totalAmount;
    private LocalDate accountingDate = LocalDate.now();
    @Enumerated(EnumType.STRING)
    private AccountingDayStatus status = AccountingDayStatus.CURRENT;
    @OneToMany
    private Set<DailyAccountancy> accounts;
}
