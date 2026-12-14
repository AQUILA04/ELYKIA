package com.optimize.elykia.client.entity;

import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Historique de chaque changement d'état d'une fiche client (RG-06).
 */
@Entity
@Table(name = "client_status_history")
@Getter
@Setter
public class ClientStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 20)
    private ClientActivationStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20)
    private ClientActivationStatus newStatus;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @Column(name = "changed_by", nullable = false, length = 100)
    private String changedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 30)
    private ClientChangeSource source;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "captured_at")
    private LocalDateTime capturedAt;
}
