package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.optimize.common.entities.entity.BaseEntity;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.shared.carnet.CarnetVerifiable;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource;
import com.optimize.elykia.tontine.domain.TontineSocietyShareStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class TontineMember extends BaseEntity<String> implements CarnetVerifiable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "tontine_session_id", nullable = false)
    @JsonBackReference
    private TontineSession tontineSession;

    @ManyToOne(optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(precision = 19, scale = 2)
    private BigDecimal totalContribution = TontineMoney.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(50)", nullable = false)
    private TontineMemberDeliveryStatus deliveryStatus = TontineMemberDeliveryStatus.SESSION_INPROGRESS;

    @Column(nullable = false)
    private LocalDateTime registrationDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "registration_source", nullable = false, length = 30)
    private TontineMemberRegistrationSource registrationSource = TontineMemberRegistrationSource.STAFF;

    @OneToMany(mappedBy = "tontineMember", cascade = CascadeType.ALL)
    @JsonManagedReference
    @Getter(lombok.AccessLevel.NONE)
    @Setter(lombok.AccessLevel.NONE)
    private java.util.List<TontineDelivery> deliveries = new java.util.ArrayList<>();

    /**
     * Commande encore ouverte du membre. Une ligne annulée reste en base et n'est pas retenue.
     */
    public TontineDelivery getDelivery() {
        if (deliveries == null || deliveries.isEmpty()) {
            return null;
        }
        return deliveries.stream()
                .filter(item -> item.getOrderStatus() != TontineDeliveryOrderStatus.CANCELLED)
                .max(java.util.Comparator.comparingLong(item -> item.getId() == null ? Long.MIN_VALUE : item.getId()))
                .orElse(null);
    }

    public void setDelivery(TontineDelivery value) {
        if (this.deliveries == null) {
            this.deliveries = new java.util.ArrayList<>();
        }
        if (value == null) {
            return;
        }
        boolean present = this.deliveries.stream().anyMatch(existing -> existing == value
                || (value.getId() != null && value.getId().equals(existing.getId())));
        if (!present) {
            this.deliveries.add(value);
        }
        if (value.getTontineMember() != this) {
            value.setTontineMember(this);
        }
    }

    @Enumerated(EnumType.STRING)
    private TontineMemberFrequency frequency;

    private BigDecimal amount;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(precision = 19, scale = 2)
    private BigDecimal societyShare = TontineMoney.ZERO;

    @Column(precision = 19, scale = 2)
    private BigDecimal availableContribution = TontineMoney.ZERO;

    /**
     * Part société saisie (réajustement). Non nulle : elle remplace le calcul automatique,
     * quelles que soient les collectes qui suivent (voir {@code TontineSocietyShareOverride}).
     */
    @Column(name = "society_share_override")
    private BigDecimal societyShareOverride;

    /** Dernière part société calculée par l'application, gardée même quand elle est remplacée. */
    @Column(name = "society_share_computed", precision = 19, scale = 2)
    private BigDecimal societyShareComputed = TontineMoney.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "society_share_status", length = 20)
    private TontineSocietyShareStatus societyShareStatus = TontineSocietyShareStatus.AUTO;

    /** Validée ou corrigée par le chef de recouvrement : la saisie d'un commercial est alors refusée. */
    @Column(name = "society_share_locked")
    private Boolean societyShareLocked = Boolean.FALSE;

    @Column(name = "society_share_reviewed_at")
    private LocalDateTime societyShareReviewedAt;

    @Column(name = "society_share_reviewed_by", length = 100)
    private String societyShareReviewedBy;

    @Column(columnDefinition = "integer default 0")
    private Integer validatedMonths = 0;

    @Column(columnDefinition = "integer default 0")
    private Integer currentMonthDays = 0;

    @Transient
    private BigDecimal totalDeliveryCollections = TontineMoney.ZERO;

    @Column(name = "enrolled_by", length = 100)
    private String enrolledBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "enrolment_origin", length = 20)
    private TontineEnrolmentOrigin enrolmentOrigin;

    @Column(name = "late_enrolment", nullable = false)
    private Boolean lateEnrolment = Boolean.FALSE;

    @Enumerated(EnumType.STRING)
    @Column(name = "acknowledgement_status", nullable = false, length = 20)
    private TontineAcknowledgementStatus acknowledgementStatus = TontineAcknowledgementStatus.NOT_REQUIRED;

    @Column(name = "acknowledged_by", length = 100)
    private String acknowledgedBy;

    @Column(name = "acknowledged_at")
    private LocalDateTime acknowledgedAt;

    @Column(name = "rejected_reason", length = 500)
    private String rejectedReason;

    @Column(name = "reassigned_by", length = 100)
    private String reassignedBy;

    /** RG-38 : ni commande, ni remise, ni solde tant que le commercial n'a pas pris l'inscription en charge. */
    public boolean awaitsTakeCharge() {
        return acknowledgementStatus == TontineAcknowledgementStatus.PENDING
                || acknowledgementStatus == TontineAcknowledgementStatus.REJECTED;
    }

    public void requireTakenCharge() {
        if (awaitsTakeCharge()) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    acknowledgementStatus == TontineAcknowledgementStatus.REJECTED
                            ? "Cette inscription a été refusée : le gestionnaire doit la réattribuer ou l'annuler."
                            : "Cette inscription attend la prise en charge du commercial : commande et remise sont bloquées.");
        }
    }

    @Column(name = "operation_consent_code")
    private String operationConsentCode;

    @Column(name = "sync_consent_code")
    private String syncConsentCode;

    @Column(name = "carnet_verified", nullable = false)
    private Boolean carnetVerified = Boolean.FALSE;

    @Column(name = "carnet_verified_at")
    private LocalDateTime carnetVerifiedAt;

    @Column(name = "carnet_verified_by", length = 100)
    private String carnetVerifiedBy;

    @Column(name = "tontine_pack_id")
    private Long tontinePackId;

    @Enumerated(EnumType.STRING)
    @Column(name = "formula_type", nullable = false, length = 20)
    private TontineFormulaType formulaType = TontineFormulaType.FREE;

    /** Noms des packs suivis (V2-K2), pour les listes et fiches. Lecture seule. */
    @org.hibernate.annotations.Formula("coalesce((select string_agg(p.name, ', ' order by mp.id) "
            + "from tontine_member_pack mp join tontine_pack p on p.id = mp.pack_id "
            + "where mp.tontine_member_id = id and mp.ended_at is null), "
            + "(select tp.name from tontine_pack tp where tp.id = tontine_pack_id))")
    private String packNames;

    @Column(name = "pack_chosen_at")
    private LocalDateTime packChosenAt;

    /** Droit d'entrée figé à l'inscription. N'entre pas dans le solde cotisé. */
    @Column(name = "membership_fee_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal membershipFeeAmount = TontineMoney.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "membership_fee_source", length = 30)
    private TontineMemberRegistrationSource membershipFeeSource;

    @OneToMany(mappedBy = "tontineMember", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<TontineMemberAmountHistory> amountHistory = new ArrayList<>();
}
