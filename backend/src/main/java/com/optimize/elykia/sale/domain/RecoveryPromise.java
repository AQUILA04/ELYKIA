package com.optimize.elykia.sale.domain;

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

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "recovery_promise")
@Getter
@Setter
public class RecoveryPromise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "sale_id", nullable = false)
    private Long saleId;

    @Column(nullable = false)
    private Double amount;

    @Column(name = "promised_on", nullable = false)
    private LocalDate promisedOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecoveryPromiseChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecoveryPromiseStatus status;

    @Column(length = 500)
    private String note;

    @Column(name = "created_by", nullable = false, length = 120)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
