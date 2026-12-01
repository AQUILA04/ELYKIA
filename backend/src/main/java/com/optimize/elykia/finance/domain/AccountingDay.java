package com.optimize.elykia.finance.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * @deprecated journée unique par date. Remplacée par {@code FinanceDay} (une journée par agence).
 */
@Deprecated(since = "2.27.0", forRemoval = true)
@Entity
@Getter
@Setter
public class AccountingDay extends BaseEntity<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Multi-agency scope (FK agency.id). */
    @Column(name = "agency_id")
    private Long agencyId;
    @Column(unique = true, updatable = false)
    private LocalDate accountingDate = LocalDate.now();
    @Enumerated(EnumType.STRING)
    private AccountingDayStatus status = AccountingDayStatus.OPENED;

    public void close() {
        this.status = AccountingDayStatus.CLOSED;
    }
}
