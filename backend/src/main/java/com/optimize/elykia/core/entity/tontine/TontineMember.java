package com.optimize.elykia.core.entity.tontine;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.optimize.common.entities.entity.BaseEntity;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineMemberRegistrationSource;
import com.optimize.elykia.core.enumaration.TontineSocietyShareStatus;
import com.optimize.elykia.core.service.carnet.CarnetVerifiable;
import jakarta.persistence.*;
import org.hibernate.annotations.SQLRestriction;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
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

    @Column(columnDefinition = "double precision default 0")
    private Double totalContribution = 0.0;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(50)", nullable = false)
    private TontineMemberDeliveryStatus deliveryStatus = TontineMemberDeliveryStatus.SESSION_INPROGRESS;

    @Column(nullable = false)
    private LocalDateTime registrationDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "registration_source", nullable = false, length = 30)
    private TontineMemberRegistrationSource registrationSource = TontineMemberRegistrationSource.STAFF;

    /** Commandes ouvertes seulement. Les annulées restent en base, hors de cette liste. */
    @OneToMany(mappedBy = "tontineMember", cascade = CascadeType.ALL)
    @SQLRestriction("order_status = 'OPEN'")
    @JsonManagedReference
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private List<TontineDelivery> delivery = new ArrayList<>();

    /**
     * Commande ouverte du membre. La collection est déjà filtrée sur {@code OPEN}.
     * Si une ligne annulée est encore en mémoire à côté de la nouvelle, c'est la plus
     * récente qui compte : {@code get(0)} suivrait l'ordre d'insertion, donc l'ancienne.
     */
    public TontineDelivery getDelivery() {
        if (delivery == null || delivery.isEmpty()) {
            return null;
        }
        return delivery.stream()
                .filter(item -> item.getOrderStatus() != TontineDeliveryOrderStatus.CANCELLED)
                .max(Comparator.comparingLong(item -> item.getId() == null ? Long.MIN_VALUE : item.getId()))
                .orElse(null);
    }

    public void setDelivery(TontineDelivery value) {
        if (this.delivery == null) {
            this.delivery = new ArrayList<>();
        }
        if (value == null) {
            return;
        }
        boolean present = this.delivery.stream().anyMatch(existing -> existing == value
                || (value.getId() != null && value.getId().equals(existing.getId())));
        if (!present) {
            this.delivery.add(value);
        }
        if (value.getTontineMember() != this) {
            value.setTontineMember(this);
        }
    }

    @Enumerated(EnumType.STRING)
    private TontineMemberFrequency frequency;

    private Double amount;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(columnDefinition = "double precision default 0")
    private Double societyShare = 0.0;

    @Column(columnDefinition = "double precision default 0")
    private Double availableContribution = 0.0;

    /**
     * Part société saisie (réajustement). Non nulle : elle remplace le calcul automatique,
     * quelles que soient les collectes qui suivent (voir {@code TontineSocietyShareOverride}).
     */
    @Column(name = "society_share_override")
    private Double societyShareOverride;

    /** Dernière part société calculée par l'application, gardée même quand elle est remplacée. */
    @Column(name = "society_share_computed", columnDefinition = "double precision default 0")
    private Double societyShareComputed = 0.0;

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
    private Double totalDeliveryCollections = 0.0;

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

    @OneToMany(mappedBy = "tontineMember", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<TontineMemberAmountHistory> amountHistory = new ArrayList<>();
}
