package com.optimize.elykia.commercialstock.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.commercialstock.application.CommercialStockReturnControlService;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Écran Retours (maquette 08) : contrôle (bon, abîmé, périmé, manquant), validation et refus motivé.
 * Les actions historiques (création, validation sans contrôle) restent sur {@link CommercialStockRequestController}.
 */
@RestController
@RequestMapping("/api/v2/commercial-stock-returns")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Retours commerciaux : contrôle et validation (v2)")
@CrossOrigin
public class CommercialStockReturnControlController {

    private static final String READ = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_STOCK_MANAGEMENT','ROLE_REPORT','ROLE_ADMIN')";
    private static final String ACT = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_STOCK_MANAGEMENT','ROLE_ADMIN')";
    private static final SortWhitelist SORT = SortWhitelist.of("returnDate", "receivedDate", "reference", "id");

    private final CommercialStockReturnControlService service;

    @GetMapping("/board")
    @PreAuthorize(READ)
    @Operation(summary = "Retours par étape (TO_INSPECT, TO_VALIDATE, VALIDATED, REFUSED) avec ventilation du contrôle")
    public ResponseEntity<Response> board(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "returnDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(service.board(agencyId, stage, q, SORT.apply(pageable)))));
    }

    @GetMapping("/counters")
    @PreAuthorize(READ)
    public ResponseEntity<Response> counters(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.counters(agencyId)));
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public ResponseEntity<Response> detail(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.detail(id)));
    }

    @PostMapping("/{id}/inspect")
    @PreAuthorize(ACT)
    @Operation(summary = "Saisir le contrôle : par ligne, bon + abîmé + périmé + manquant = déclaré (aucun mouvement de stock)")
    public ResponseEntity<Response> inspect(@PathVariable Long id, @RequestBody InspectRequest body) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.inspect(id, body != null ? body.lines() : null)));
    }

    @PostMapping("/{id}/validate")
    @PreAuthorize(ACT)
    @Operation(summary = "Valider un retour contrôlé : bon au stock, abîmé et périmé en quarantaine, manquant imputé ; ajustements soumis")
    public ResponseEntity<Response> validate(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.validate(id)));
    }

    @PostMapping("/{id}/refuse")
    @PreAuthorize(ACT)
    @Operation(summary = "Refuser un retour non validé, motif obligatoire")
    public ResponseEntity<Response> refuse(@PathVariable Long id, @RequestBody RefuseRequest body) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.refuse(id, body != null ? body.reason() : null)));
    }

    @GetMapping("/commercials/{username}/stats")
    @PreAuthorize(READ)
    @Operation(summary = "Qualité des retours d'un commercial sur la période (90 jours par défaut)")
    public ResponseEntity<Response> stats(@PathVariable String username, @RequestParam(required = false) Integer days) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.stats(username, days)));
    }

    public record InspectRequest(List<CommercialStockReturnControlService.InspectLine> lines) {
    }

    public record RefuseRequest(String reason) {
    }
}
