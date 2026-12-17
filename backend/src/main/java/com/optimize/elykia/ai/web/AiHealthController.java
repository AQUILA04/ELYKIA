package com.optimize.elykia.ai.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.ai.application.AiProviderConfigService;
import com.optimize.elykia.ai.application.AiUserContextBuilder;
import com.optimize.elykia.ai.application.SchemaCatalogService;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("api/v1/ai")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Elykia IA — Santé")
@CrossOrigin
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@PreAuthorize("hasRole('ROLE_AI_CHAT')")
public class AiHealthController {

    private final AiProperties aiProperties;
    private final AiProviderConfigService providerConfigService;
    private final SchemaCatalogService schemaCatalogService;
    private final AiUserContextBuilder userContextBuilder;

    @GetMapping("/health")
    @Operation(summary = "Statut du module IA (provider et modèle réellement actifs)")
    public ResponseEntity<Response> health() {
        var active = providerConfigService.getActiveProvider();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", aiProperties.isEnabled());
        data.put("provider", active.provider());
        data.put("model", active.model());
        data.put("exposeSql", aiProperties.getSql().isExposeSqlToUser());
        data.put("streamingEnabled", true);
        data.put("agenticMode", aiProperties.isAgenticMode());
        data.put("schemaTables", schemaCatalogService.getAllowedTables().size());
        return new ResponseEntity<>(ResponseUtil.successResponse(data), HttpStatus.OK);
    }

    @GetMapping("/schema/domains")
    @Operation(summary = "Domaines de données interrogeables selon les droits de l'utilisateur")
    public ResponseEntity<Response> domains() {
        List<String> domains = schemaCatalogService.getDomainsForUser(userContextBuilder.build());
        return new ResponseEntity<>(ResponseUtil.successResponse(domains), HttpStatus.OK);
    }
}
