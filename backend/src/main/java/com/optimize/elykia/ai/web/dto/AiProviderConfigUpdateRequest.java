package com.optimize.elykia.ai.web.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AiProviderConfigUpdateRequest {
    @NotBlank(message = "Le nom du modèle est obligatoire.")
    private String model;
    private boolean enabled;
    private String baseUrl;
    /** Laisser vide/null pour conserver la clé API actuelle. */
    private String apiKey;
    private boolean clearApiKey;
    private String projectId;
    private String location;
}
