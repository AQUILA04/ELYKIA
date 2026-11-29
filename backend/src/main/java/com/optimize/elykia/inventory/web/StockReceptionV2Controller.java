package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.inventory.application.StockReceptionV2Service;
import com.optimize.elykia.inventory.application.document.StockDocument;
import com.optimize.elykia.inventory.application.document.StockDocumentRenderer;
import com.optimize.elykia.inventory.application.document.StockDocumentService;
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

/**
 * Réception fournisseur v2 (écran 05) : saisie de ce qui est livré, refusé et accepté, soumission,
 * validation par un responsable. L'API v1 {@code /api/v1/stock-receptions} reste disponible.
 */
@RestController
@RequestMapping("api/v2/stock/receptions")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Tag(name = "API Réception fournisseur v2")
@CrossOrigin
public class StockReceptionV2Controller {

    private static final String READ = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_VALIDATE_RECEPTION',"
            + "'ROLE_REPORT','ROLE_ADMIN','ROLE_PURCHASE_ORDER')";
    private static final String WRITE = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_ADMIN')";
    private static final String DECIDE = "hasAnyAuthority('ROLE_VALIDATE_RECEPTION','ROLE_ADMIN')";
    private static final SortWhitelist SORT = SortWhitelist.of("receptionDate", "reference", "status", "totalAmount", "id");

    private final StockReceptionV2Service service;
    private final StockDocumentService documentService;
    private final StockDocumentRenderer documentRenderer;

    @GetMapping
    @PreAuthorize(READ)
    @Operation(summary = "Réceptions par étape (DRAFT, TO_VALIDATE, VALIDATED, REFUSED, CANCELLED)")
    public ResponseEntity<Response> search(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long purchaseOrderId,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(PageResponse.of(
                service.search(agencyId, stage, supplierId, purchaseOrderId, q, SORT.apply(pageable)))));
    }

    @GetMapping("/counters")
    @PreAuthorize(READ)
    @Operation(summary = "Nombre de réceptions par étape")
    public ResponseEntity<Response> counters(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.counters(agencyId)));
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public ResponseEntity<Response> get(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.get(id)));
    }

    @GetMapping("/{id}/validation-preview")
    @PreAuthorize(READ)
    @Operation(summary = "Effet de la validation : lots créés, reliquats servis, dépense, points bloquants")
    public ResponseEntity<Response> preview(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.validationPreview(id)));
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize(READ)
    @Operation(summary = "Bon de réception en PDF (commandé, reçu, refusé, motif, prix facturé)")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        boolean withPrices = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SHOW_PURCHASE_PRICE".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
        StockDocument doc = documentService.reception(id, withPrices);
        return StockFileResponses.pdf(documentRenderer.toPdf(doc), doc.fileBaseName());
    }

    @PostMapping
    @PreAuthorize(WRITE)
    @Operation(summary = "Créer une réception depuis un bon de commande (reliquats préremplis) ou libre avec un fournisseur")
    public ResponseEntity<Response> create(@RequestBody StockReceptionV2Service.CreateRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize(WRITE)
    @Operation(summary = "Mettre à jour la saisie : BL, facture, reçu, refusé, motif, prix")
    public ResponseEntity<Response> update(@PathVariable Long id, @RequestBody StockReceptionV2Service.UpdateRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.update(id, request)));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize(WRITE)
    public ResponseEntity<Response> submit(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.submit(id)));
    }

    @PostMapping("/{id}/validate")
    @PreAuthorize(DECIDE)
    @Operation(summary = "Valider : la quantité acceptée entre en stock, le bon de commande est mis à jour")
    public ResponseEntity<Response> validate(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.validate(id)));
    }

    @PostMapping("/{id}/refuse")
    @PreAuthorize(DECIDE)
    public ResponseEntity<Response> refuse(@PathVariable Long id, @RequestBody(required = false) RefuseRequest body) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.refuse(id, body != null ? body.reason() : null)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_VALIDATE_RECEPTION','ROLE_ADMIN')")
    @Operation(summary = "Annuler : en attente par l'auteur ou un responsable ; validée par un administrateur")
    public ResponseEntity<Response> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.cancel(id)));
    }

    public record RefuseRequest(String reason) {
    }
}
