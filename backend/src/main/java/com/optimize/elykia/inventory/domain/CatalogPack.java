package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "catalog_pack", uniqueConstraints = {
        @UniqueConstraint(name = "uq_catalog_pack_code", columnNames = "code")
})
@Getter
@Setter
public class CatalogPack {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, length = 60)
    private String code;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "image_object_key", length = 255)
    private String imageObjectKey;

    @Column(name = "category", length = 120)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private CatalogPackStatus status = CatalogPackStatus.DRAFT;

    @Column(name = "current_version_id")
    private Long currentVersionId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by", length = 120)
    private String createdBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 120)
    private String updatedBy;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "catalog_pack_usage", joinColumns = @JoinColumn(name = "catalog_pack_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "usage", nullable = false, length = 20)
    private Set<CatalogPackUsage> usages = new HashSet<>();
}
