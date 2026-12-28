package com.optimize.elykia.tontine.domain;

import com.optimize.elykia.shared.fiscal.FiscalDated;
import com.optimize.elykia.shared.fiscal.FiscalDatedListener;
import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "tontine_delivery")
@EntityListeners(FiscalDatedListener.class)
public class TontineDelivery extends BaseEntity<String> implements FiscalDated {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(optional = false)
    @JoinColumn(name = "tontine_member_id", nullable = false)
    @JsonBackReference
    private TontineMember tontineMember;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_status", nullable = false, length = 20)
    private TontineDeliveryOrderStatus orderStatus = TontineDeliveryOrderStatus.OPEN;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancellation_note", columnDefinition = "TEXT")
    private String cancellationNote;
    
    @Column(name = "delivery_date", nullable = false)
    private LocalDateTime deliveryDate;

    @Column(name = "request_date")
    private LocalDateTime requestDate;

    /** Date de livraison prévue, choisie à la commande (optionnelle). */
    @Column(name = "planned_delivery_date")
    private LocalDate plannedDeliveryDate;
    
    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;
    
    @Column(name = "remaining_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal remainingBalance;

    @Column(name = "projected_balance")
    private BigDecimal projectedBalance;

    @Column(name = "available_at_order")
    private BigDecimal availableAtOrder;
    
    @Column(name = "commercial_username", nullable = false)
    private String commercialUsername;

    @Column(unique = true)
    private String reference;

    /** Code imprimé sur le reçu. Permet de vérifier que le document vient d'Elykia. */
    @Column(name = "authenticity_code", unique = true, nullable = false, length = 20)
    private String authenticityCode;
    
    @Column(name = "operation_consent_code")
    private String operationConsentCode;

    @Column(name = "sync_consent_code")
    private String syncConsentCode;

    @Column(name = "ready_at")
    private LocalDateTime readyAt;

    @Column(name = "ready_by", length = 100)
    private String readyBy;

    @Column(name = "stock_request_id")
    private Long stockRequestId;

    @Column(name = "tontine_pack_id")
    private Long tontinePackId;

    @Column(name = "pack_retail_value", precision = 19, scale = 2)
    private BigDecimal packRetailValue;

    @Column(name = "pack_discount_amount", precision = 19, scale = 2)
    private BigDecimal packDiscountAmount;

    @Column(name = "surplus_amount", precision = 19, scale = 2)
    private BigDecimal surplusAmount;

    @Column(name = "surplus_payout_mode", length = 20)
    private String surplusPayoutMode;

    @Column(name = "surplus_treasury_movement_id")
    private Long surplusTreasuryMovementId;

    @Column(name = "topup_amount", precision = 19, scale = 2)
    private BigDecimal topupAmount;

    @Column(name = "downgraded_from_pack_id")
    private Long downgradedFromPackId;

    @OneToMany(mappedBy = "delivery", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<TontineDeliveryItem> items = new ArrayList<>();
    
    public void addItem(TontineDeliveryItem item) {
        items.add(item);
        item.setDelivery(this);
    }
    
    public void removeItem(TontineDeliveryItem item) {
        items.remove(item);
        item.setDelivery(null);
    }

    @Override
    public java.time.LocalDate fiscalDate() {
        return deliveryDate == null ? null : deliveryDate.toLocalDate();
    }

    @Override
    public boolean fiscalCancelled() {
        return com.optimize.common.entities.enums.State.DELETED.equals(getState());
    }
}
