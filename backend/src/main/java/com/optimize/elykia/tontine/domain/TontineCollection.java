package com.optimize.elykia.tontine.domain;

import com.optimize.elykia.shared.fiscal.FiscalDated;
import com.optimize.elykia.shared.fiscal.FiscalDatedListener;
import java.math.BigDecimal;
import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
@EntityListeners(FiscalDatedListener.class)
public class TontineCollection extends BaseEntity<String> implements FiscalDated {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "tontine_member_id", nullable = false)
    private TontineMember tontineMember;

    @Column(nullable = false)
    private BigDecimal amount;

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

    @Column(precision = 19, scale = 2)
    private BigDecimal confirmedAmount;

    @Column(name = "sync_consent_code")
    private String syncConsentCode;

    @Column(name = "society_share_amount", precision = 19, scale = 2)
    private BigDecimal societyShareAmount = TontineMoney.ZERO;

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

    /** Jour de cotisation (épargne soldée : aujourd'hui ou jour passé pour un rattrapage). */
    @Column(name = "cotisation_date")
    private java.time.LocalDate cotisationDate;

    @Column(name = "tontine_delivery_id")
    private Long tontineDeliveryId;

    /** Référence de commande portée par le complément, même si la commande n'est pas encore synchronisée. */
    @Column(name = "delivery_client_reference", length = 80)
    private String deliveryClientReference;

    /** Jour réel d'encaissement (date d'entrée en caisse / registre Finance). */
    @Column(name = "received_on")
    private java.time.LocalDate receivedOn;

    /** Code d'authenticité imprimé sur le reçu de cotisation (ELY-XXXX-XXXX). */
    @Column(name = "authenticity_code", unique = true, length = 20)
    private String authenticityCode;

    @PrePersist
    void fillOperationAndAccountingDates() {
        if (operationDate == null && collectionDate != null) {
            operationDate = collectionDate;
        }
        if (cotisationDate == null) {
            if (accountingDate != null) {
                cotisationDate = accountingDate;
            } else if (collectionDate != null) {
                cotisationDate = collectionDate.toLocalDate();
            }
        }
        if (receivedOn == null) {
            if (operationDate != null) {
                receivedOn = operationDate.toLocalDate();
            } else if (cotisationDate != null) {
                receivedOn = cotisationDate;
            }
        }
        if (accountingDate == null) {
            accountingDate = cotisationDate != null ? cotisationDate : receivedOn;
        }
    }

    @Override
    public java.time.LocalDate fiscalDate() {
        return collectionDate == null ? null : collectionDate.toLocalDate();
    }

    @Override
    public boolean fiscalCancelled() {
        return com.optimize.common.entities.enums.State.DELETED.equals(getState());
    }
}
