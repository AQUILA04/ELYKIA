package com.optimize.elykia.client.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Opération acceptée alors que le renouvellement local a été refusé (CH-05 A).
 * Le client reste dormant. Le gestionnaire voit la ligne pour corriger la fiche.
 */
@Entity
@Table(name = "client_renewal_anomaly")
@Getter
@Setter
public class ClientRenewalAnomaly {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "local_renewal_attempt_id", nullable = false, length = 64)
    private String localRenewalAttemptId;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @Column(name = "client_status", length = 20)
    private String clientStatus;
}
