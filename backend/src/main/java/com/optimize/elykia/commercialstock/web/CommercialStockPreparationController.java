package com.optimize.elykia.commercialstock.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.commercialstock.application.CommercialStockPreparationService;
import com.optimize.elykia.inventory.application.document.StockDocument;
import com.optimize.elykia.inventory.application.document.StockDocumentRenderer;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Écrans Demandes et Préparation (maquettes 06 et 07). Les actions historiques (création, validation unitaire,
 * livraison sans préparation, annulation, refus) restent sur {@link CommercialStockRequestController}.
 */
@RestController
@RequestMapping("/api/v2/commercial-stock-requests")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Demandes de sortie : préparation et remise (v2)")
@CrossOrigin
public class CommercialStockPreparationController {

    private static final String READ = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_STOCK_MANAGEMENT','ROLE_REPORT','ROLE_ADMIN')";
    private static final String ACT = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_STOCK_MANAGEMENT','ROLE_ADMIN')";
    private static final String HAND_OVER = "hasAuthority('ROLE_HAND_OVER_COMMERCIAL_STOCK')";
    private static final String MANAGE = "hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_ADMIN')";
    private static final SortWhitelist SORT = SortWhitelist.of("requestDate", "validationDate", "deliveryDate", "reference", "id");

    private final CommercialStockPreparationService service;
    private final StockDocumentRenderer renderer;

    @GetMapping("/board")
    @PreAuthorize(READ)
    @Operation(summary = "Demandes par étape (TO_VALIDATE, TO_PREPARE, READY, BACKORDER, DELIVERED, CLOSED) avec couverture")
    public ResponseEntity<Response> board(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "requestDate", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(service.board(agencyId, stage, q, SORT.apply(pageable)))));
    }

    @GetMapping("/counters")
    @PreAuthorize(READ)
    public ResponseEntity<Response> counters(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.counters(agencyId)));
    }

    @GetMapping("/kpis")
    @PreAuthorize(READ)
    @Operation(summary = "Taux de service, délai validation → remise et reliquats ouverts (30 jours)")
    public ResponseEntity<Response> kpis(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.kpis(agencyId)));
    }

    @PostMapping("/bulk-validate")
    @PreAuthorize(ACT)
    @Operation(summary = "Valider plusieurs demandes ; un résultat par demande")
    public ResponseEntity<Response> bulkValidate(@RequestBody BulkValidateRequest body) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.bulkValidate(body != null ? body.ids() : null)));
    }

    @PatchMapping("/{id}/priority")
    @PreAuthorize(MANAGE)
    @Operation(summary = "Rendre un reliquat prioritaire (ou non), motif obligatoire")
    public ResponseEntity<Response> priority(@PathVariable Long id, @RequestBody PriorityRequest body) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                service.setPriority(id, body != null && body.priority(), body != null ? body.reason() : null)));
    }

    @GetMapping("/{id}/preparation")
    @PreAuthorize(READ)
    @Operation(summary = "Bon de préparation : lignes par rayon, réservé et lots FIFO proposés")
    public ResponseEntity<Response> preparation(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.preparation(id)));
    }

    @GetMapping("/{id}/picking-list.pdf")
    @PreAuthorize(READ)
    @Operation(summary = "Bon de préparation imprimable (sans prix)")
    public ResponseEntity<byte[]> pickingList(@PathVariable Long id) {
        StockDocument doc = service.pickingList(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(doc.fileBaseName() + ".pdf", StandardCharsets.UTF_8).build().toString())
                .body(renderer.toPdf(doc));
    }

    @PostMapping("/{id}/prepare")
    @PreAuthorize(ACT)
    @Operation(summary = "Saisir le prélevé (aucune sortie de stock) ; décision sur l'écart : BACKORDER ou TARGETED_COUNT")
    public ResponseEntity<Response> prepare(@PathVariable Long id, @RequestBody PrepareRequest body) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.prepare(id, body != null ? body.lines() : null)));
    }

    @PostMapping("/{id}/hand-over")
    @PreAuthorize(HAND_OVER)
    @Operation(summary = "Remettre au commercial la quantité préparée (sortie de stock), avec « reçu par »")
    public ResponseEntity<Response> handOver(@PathVariable Long id, @RequestBody HandOverRequest body) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.handOver(id, body != null ? body.receivedBy() : null)));
    }

    public record BulkValidateRequest(List<Long> ids) {
    }

    public record PriorityRequest(boolean priority, String reason) {
    }

    public record PrepareRequest(List<CommercialStockPreparationService.PrepareLine> lines) {
    }

    public record HandOverRequest(String receivedBy) {
    }
}
