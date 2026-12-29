package com.optimize.elykia.client.entity;

import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Trace immuable de chaque décision de vérification secrétaire (vérifier, rejeter, revoir).
 */
@Entity
@Table(name = "client_secretary_verification_history")
@Getter
@Setter
public class ClientSecretaryVerificationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "actor", nullable = false, length = 100)
    private String actor;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 20)
    private SecretaryVerificationStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20)
    private SecretaryVerificationStatus newStatus;

    @Column(name = "reason", length = 500)
    private String reason;
}
