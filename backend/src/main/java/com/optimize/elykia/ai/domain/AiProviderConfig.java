package com.optimize.elykia.ai.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "ai_provider_config")
@Getter
@Setter
@NoArgsConstructor
public class AiProviderConfig {

    @Id
    @Column(length = 40, nullable = false)
    private String provider;

    @Column(name = "display_name", length = 80, nullable = false)
    private String displayName;

    @Column(nullable = false)
    private boolean enabled;

    @Column(nullable = false)
    private boolean active;

    @Column(length = 120, nullable = false)
    private String model;

    @Column(name = "base_url", length = 255)
    private String baseUrl;

    @Column(name = "api_key_encrypted", columnDefinition = "TEXT")
    private String apiKeyEncrypted;

    @Column(name = "project_id", length = 120)
    private String projectId;

    @Column(length = 60)
    private String location;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;
}
