package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "catalog_pack_history")
@Getter
@Setter
public class CatalogPackHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "catalog_pack_id", nullable = false)
    private Long catalogPackId;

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
