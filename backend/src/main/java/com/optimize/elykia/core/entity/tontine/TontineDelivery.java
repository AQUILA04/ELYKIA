package com.optimize.elykia.core.entity.tontine;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.optimize.common.entities.entity.BaseEntity;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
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
public class TontineDelivery extends BaseEntity<String> {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    /**
     * Plusieurs lignes peuvent exister (une annulée, puis une nouvelle).
     * L'unicité d'une commande ouverte est un index partiel en base, pas une contrainte JPA.
     */
    @ManyToOne(optional = false)
    @JoinColumn(name = "tontine_member_id", nullable = false)
    @JsonBackReference
    private TontineMember tontineMember;

    /** OPEN tant que la commande compte ; CANCELLED la conserve pour l'audit. */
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
    
    @Column(name = "total_amount", nullable = false, columnDefinition = "double precision default 0")
    private Double totalAmount;
    
    @Column(name = "remaining_balance", nullable = false, columnDefinition = "double precision default 0")
    private Double remainingBalance;

    @Column(name = "projected_balance")
    private Double projectedBalance;

    @Column(name = "available_at_order")
    private Double availableAtOrder;
    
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
}
