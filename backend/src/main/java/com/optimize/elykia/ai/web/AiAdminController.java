package com.optimize.elykia.ai.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.ai.application.AiAdminStatsService;
import com.optimize.elykia.ai.application.AiProviderConfigService;
import com.optimize.elykia.ai.application.AiUserContextBuilder;
import com.optimize.elykia.ai.web.dto.AiAdminStatsDto;
import com.optimize.elykia.ai.web.dto.AiProviderConfigDto;
import com.optimize.elykia.ai.web.dto.AiProviderConfigUpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("api/v1/ai/admin")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Elykia IA — Admin")
@CrossOrigin
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@PreAuthorize("hasRole('ROLE_AI_REPORT')")
public class AiAdminController {

    private final AiAdminStatsService adminStatsService;
    private final AiProviderConfigService providerConfigService;
    private final AiUserContextBuilder userContextBuilder;

    @GetMapping("/stats")
    @Operation(summary = "Statistiques IA (requêtes fréquentes, SQL rejetés, latence, tokens, coûts)")
    public ResponseEntity<Response> stats(@RequestParam(defaultValue = "30") int days) {
        int period = Math.min(Math.max(days, 1), 90);
        AiAdminStatsDto stats = adminStatsService.getStats(period);
        return new ResponseEntity<>(ResponseUtil.successResponse(stats), HttpStatus.OK);
    }

    @GetMapping("/providers")
    @PreAuthorize("hasAnyRole('ROLE_ADMIN', 'ROLE_SUPER_ADMIN', 'ROLE_AI_REPORT')")
    @Operation(summary = "Lister les fournisseurs LLM configurables (clés API masquées)")
    public ResponseEntity<Response> listProviders() {
        List<AiProviderConfigDto> providers = providerConfigService.listAll();
        return new ResponseEntity<>(ResponseUtil.successResponse(providers), HttpStatus.OK);
    }

    @PutMapping("/providers/{provider}")
    @PreAuthorize("hasAnyRole('ROLE_ADMIN', 'ROLE_SUPER_ADMIN')")
    @Operation(summary = "Mettre à jour la configuration d'un fournisseur LLM (modèle, clé API chiffrée, endpoint)")
    public ResponseEntity<Response> updateProvider(
            @PathVariable String provider,
            @Valid @RequestBody AiProviderConfigUpdateRequest request) {
        String username = userContextBuilder.build().getUsername();
        AiProviderConfigDto updated = providerConfigService.update(provider, request, username);
        return new ResponseEntity<>(ResponseUtil.successResponse(updated), HttpStatus.OK);
    }

    @PostMapping("/providers/{provider}/activate")
    @PreAuthorize("hasAnyRole('ROLE_ADMIN', 'ROLE_SUPER_ADMIN')")
    @Operation(summary = "Activer à chaud un fournisseur LLM configuré sans redémarrage")
    public ResponseEntity<Response> activateProvider(@PathVariable String provider) {
        String username = userContextBuilder.build().getUsername();
        AiProviderConfigDto activated = providerConfigService.activate(provider, username);
        return new ResponseEntity<>(ResponseUtil.successResponse(activated), HttpStatus.OK);
    }
}
