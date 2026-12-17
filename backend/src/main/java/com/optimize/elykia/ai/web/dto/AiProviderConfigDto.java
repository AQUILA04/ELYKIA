package com.optimize.elykia.ai.web.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class AiProviderConfigDto {
    private String provider;
    private String displayName;
    private boolean enabled;
    private boolean active;
    private boolean ready;
    private String model;
    private String baseUrl;
    private boolean apiKeyConfigured;
    private String apiKeyMasked;
    private String projectId;
    private String location;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
