package com.optimize.elykia.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Exercice (année civile) au niveau de l'entreprise. La ligne n'existe qu'une fois l'exercice paramétré ou clos. */
@Entity
@Table(name = "fiscal_year")
@Getter
@Setter
public class FiscalYear {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "fiscal_year", nullable = false, unique = true)
    private int year;

    @Column(name = "complementary_end")
    private LocalDate complementaryEnd;

    @Column(name = "closed_by", length = 120)
    private String closedBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "reopen_reason", length = 500)
    private String reopenReason;
}
