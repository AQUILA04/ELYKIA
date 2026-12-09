package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.entity.Auditable;
import com.optimize.elykia.client.entity.Client;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class ClientAccountMovement extends Auditable<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private String movementType; // e.g., "TONTINE_DELIVERY_DEPOSIT", "TONTINE_SETTLEMENT_DEPOSIT"

    @Column(nullable = false)
    private LocalDate creationDate;

    @OneToOne
    @JoinColumn(name = "tontine_delivery_id")
    private TontineDelivery tontineDelivery;

    /** Référence unique de la pièce (ex. REL-..., SOLDE-...). */
    @Column(name = "reference", unique = true, length = 80)
    private String reference;

    /** Pièce de trésorerie associée (obligatoire pour un solde sans livraison). */
    @Column(name = "treasury_voucher_reference", length = 80)
    private String treasuryVoucherReference;

    @Column(name = "settlement_id")
    private Long settlementId;
}
