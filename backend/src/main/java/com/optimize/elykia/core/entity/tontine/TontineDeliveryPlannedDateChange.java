package com.optimize.elykia.core.entity.tontine;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Trace d'un changement de date de livraison prévue : qui, ancienne date, nouvelle date. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "tontine_delivery_planned_date_change")
public class TontineDeliveryPlannedDateChange extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "delivery_id", nullable = false)
    private Long deliveryId;

    @Column(name = "previous_date")
    private LocalDate previousDate;

    @Column(name = "new_date", nullable = false)
    private LocalDate newDate;

    @Column(name = "changed_by", nullable = false, length = 100)
    private String changedBy;
}
