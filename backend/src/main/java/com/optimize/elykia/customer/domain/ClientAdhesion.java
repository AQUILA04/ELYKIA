package com.optimize.elykia.customer.domain;

import com.optimize.common.entities.entity.BaseEntity;
import com.optimize.elykia.client.entity.Client;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "client_adhesion")
@Getter
@Setter
@NoArgsConstructor
public class ClientAdhesion extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Enumerated(EnumType.STRING)
    @Column(name = "adhesion_type", nullable = false, length = 20)
    private AdhesionType adhesionType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AdhesionStatus status;

    @Column(name = "adhesion_fee", nullable = false)
    private double adhesionFee;

    @Column(name = "fee_waived", nullable = false)
    private boolean feeWaived;

    @Column(nullable = false)
    private double balance;

    @Column(name = "activated_at")
    private LocalDateTime activatedAt;

    @Column(name = "activated_by")
    private String activatedBy;

    /** Commercial crédité du carnet ; vide pour une adhésion offerte, reprise ou antérieure au suivi. */
    @Column(name = "booklet_commercial_username", length = 120)
    private String bookletCommercialUsername;

    @Column(name = "booklet_sold_on")
    private java.time.LocalDate bookletSoldOn;

    @Column(name = "booklet_cash_key", length = 200)
    private String bookletCashKey;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AdhesionSource source;
}
