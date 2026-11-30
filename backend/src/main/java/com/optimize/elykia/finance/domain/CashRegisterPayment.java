package com.optimize.elykia.finance.domain;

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

import java.time.LocalDateTime;

/** Ligne de paiement d'une vente au comptoir (espèces ou Mobile Money). */
@Entity
@Table(name = "cash_register_payment")
@Getter
@Setter
public class CashRegisterPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "sale_id", nullable = false)
    private Long saleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    private CashRegisterPaymentMode mode;

    @Column(name = "amount", nullable = false)
    private Double amount;

    @Column(name = "external_reference", length = 80)
    private String externalReference;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
