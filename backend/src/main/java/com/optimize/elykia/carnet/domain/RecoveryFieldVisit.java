package com.optimize.elykia.carnet.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "recovery_field_visit")
@Getter
@Setter
@NoArgsConstructor
public class RecoveryFieldVisit extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sync_uid", nullable = false, unique = true)
    private UUID syncUid;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "credit_id", nullable = false)
    private Long creditId;

    @Column(name = "client_id")
    private Long clientId;

    @Column(name = "recovery_manager_username", nullable = false, length = 100)
    private String recoveryManagerUsername;

    @Column(name = "commercial_username", length = 100)
    private String commercialUsername;

    @Column(name = "visit_date", nullable = false)
    private LocalDate visitDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 24)
    private RecoveryVisitChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 32)
    private RecoveryVisitOutcome outcome;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "photo_object_key", length = 255)
    private String photoObjectKey;
}
