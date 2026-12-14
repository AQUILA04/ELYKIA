package com.optimize.elykia.client.entity;

import com.optimize.elykia.client.enumeration.ClientChangeSource;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Historique des champs modifiés lors d'un renouvellement ou d'une mise à jour (RG-07).
 */
@Entity
@Table(name = "client_field_change_history")
@Getter
@Setter
public class ClientFieldChangeHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "renewal_batch_id", length = 64)
    private String renewalBatchId;

    @Column(name = "field_name", nullable = false, length = 80)
    private String fieldName;

    @Column(name = "old_value", columnDefinition = "TEXT")
    private String oldValue;

    @Column(name = "new_value", columnDefinition = "TEXT")
    private String newValue;

    @Column(name = "captured_at")
    private LocalDateTime capturedAt;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @Column(name = "changed_by", nullable = false, length = 100)
    private String changedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 30)
    private ClientChangeSource source;
}
