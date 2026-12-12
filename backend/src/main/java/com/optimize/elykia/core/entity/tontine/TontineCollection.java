package com.optimize.elykia.core.entity.tontine;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class TontineCollection extends BaseEntity<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "tontine_member_id", nullable = false)
    private TontineMember tontineMember;

    /**
     * Commande à laquelle ce complément est rattaché. Vide pour les collectes anciennes,
     * ou tant que la commande n'est pas arrivée.
     * Lazy : ne pas le sérialiser. Un proxy Hibernate fait échouer Jackson
     * (ByteBuddyInterceptor) dès que le lien est renseigné.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tontine_delivery_id")
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @JsonIgnore
    private TontineDelivery delivery;

    @JsonIgnore
    public TontineDelivery getDelivery() {
        return delivery;
    }

    public void setDelivery(TontineDelivery delivery) {
        this.delivery = delivery;
    }

    @JsonProperty("deliveryId")
    public Long getDeliveryId() {
        return delivery == null ? null : delivery.getId();
    }

    /**
     * Référence de la commande saisie sur le téléphone. Elle relie le complément à la commande
     * même si la synchro envoie la collecte avant la commande.
     */
    @Column(name = "delivery_client_reference", length = 80)
    private String deliveryClientReference;

    @Column(nullable = false)
    private Double amount;

    @Column(nullable = false)
    private LocalDateTime collectionDate;

    @Column(nullable = false)
    private String commercialUsername;
    private Boolean isDeliveryCollection = Boolean.FALSE;

    /**
     * Complément encaissé à la remise : crédite le solde disponible en entier.
     */
    @Column(name = "balance_top_up", nullable = false)
    private Boolean balanceTopUp = Boolean.FALSE;

    @Column(unique = true)
    private String reference;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "operation_consent_code")
    private String operationConsentCode;

    @Column(columnDefinition = "double precision default 0")
    private Double confirmedAmount;

    @Column(name = "sync_consent_code")
    private String syncConsentCode;

    @Column(name = "society_share_amount", columnDefinition = "double precision default 0")
    private Double societyShareAmount = 0.0;

    @Column(name = "advance_to_next_month", nullable = false)
    private Boolean advanceToNextMonth = Boolean.FALSE;

    @Column(name = "contribution_month")
    private java.time.LocalDate contributionMonth;

    /** Moment réel de l'opération (terminal si transmis, sinon enregistrement serveur). */
    @Column(name = "operation_date")
    private LocalDateTime operationDate;

    /** Journée comptable (de caisse) dans laquelle la cotisation est entrée. */
    @Column(name = "accounting_date")
    private java.time.LocalDate accountingDate;

    @PrePersist
    void fillOperationAndAccountingDates() {
        if (operationDate == null) {
            operationDate = LocalDateTime.now();
        }
        if (accountingDate == null) {
            accountingDate = operationDate.toLocalDate();
        }
    }
}
