package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Journal des actions de cycle de vie d'un pack tontine (création, modification, publication, fermeture, duplication — RG-06).
 */
@Entity
@Table(name = "tontine_pack_history")
@Getter
@Setter
public class TontinePackHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pack_id", nullable = false)
    private Long packId;

    @Column(name = "action", nullable = false, length = 40)
    private String action;

    @Column(name = "old_json", columnDefinition = "TEXT")
    private String oldJson;

    @Column(name = "new_json", columnDefinition = "TEXT")
    private String newJson;

    @Column(name = "actor", nullable = false, length = 120)
    private String actor;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "reason", length = 500)
    private String reason;
}
