package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.application.StockProcurementService;
import com.optimize.elykia.inventory.application.document.StockDocument;
import com.optimize.elykia.inventory.application.document.StockDocumentRenderer;
import com.optimize.elykia.inventory.application.document.StockDocumentService;
import com.optimize.elykia.inventory.domain.PurchaseOrderStatus;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Contrôleur v2 de réapprovisionnement et bons de commande fournisseur (Lot 3, §10.4).
 */
@RestController
@RequestMapping("api/v2/stock")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Tag(name = "API Réapprovisionnement & Commandes Fournisseur v2")
@CrossOrigin
public class StockProcurementController {

    private static final SortWhitelist PO_SORT = SortWhitelist.of(
            "orderDate", "reference", "status", "totalAmount", "expectedDeliveryDate");

    private final StockProcurementService procurementService;
    private final UserService userService;
    private final StockDocumentService documentService;
    private final StockDocumentRenderer documentRenderer;

    @GetMapping("/purchase-orders/{id}/pdf")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_PURCHASE_ORDER')")
    @Operation(summary = "Bon de commande fournisseur en PDF")
    public ResponseEntity<byte[]> purchaseOrderPdf(@PathVariable Long id) {
        StockDocument doc = documentService.purchaseOrder(id);
        return StockFileResponses.pdf(documentRenderer.toPdf(doc), doc.fileBaseName());
    }

    private String currentUsername() {
        return userService.getCurrentUser() != null ? userService.getCurrentUser().getUsername() : "SYSTEM";
    }

    @GetMapping("/replenishment/suggestions")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_PURCHASE_ORDER')")
    @Operation(summary = "Suggestions paginées de réapprovisionnement par agence")
    public ResponseEntity<Response> suggestions(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String reason,
            @PageableDefault(size = 20) Pageable pageable) {
        int size = Math.min(Math.max(pageable.getPageSize(), 1), SortWhitelist.MAX_PAGE_SIZE);
        Pageable safe = PageRequest.of(Math.max(0, pageable.getPageNumber()), size);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(procurementService.getSuggestions(agencyId, reason, safe))));
    }

    @GetMapping("/replenishment/suggestions/summary")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_PURCHASE_ORDER')")
    public ResponseEntity<Response> suggestionsSummary(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(procurementService.summarizeSuggestions(agencyId)));
    }

    @GetMapping("/purchase-orders")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_PURCHASE_ORDER')")
    public ResponseEntity<Response> listPurchaseOrders(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "orderDate", direction = Sort.Direction.DESC) Pageable pageable) {
        Pageable safe = PO_SORT.apply(pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(procurementService.searchPurchaseOrders(agencyId, status, supplierId, from, to, q, safe))));
    }

    @GetMapping("/purchase-orders/kpis")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_PURCHASE_ORDER')")
    public ResponseEntity<Response> purchaseOrderKpis(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(procurementService.getPurchaseOrderKpis(agencyId)));
    }

    @PostMapping("/purchase-orders")
    @PreAuthorize("hasAnyAuthority('ROLE_PURCHASE_ORDER','ROLE_ADMIN')")
    public ResponseEntity<Response> createPurchaseOrder(@RequestBody Map<String, Object> body) {
        Long agencyId = body.get("agencyId") != null ? ((Number) body.get("agencyId")).longValue() : null;
        Long supplierId = ((Number) body.get("supplierId")).longValue();
        LocalDate expected = body.get("expectedDeliveryDate") != null
                ? LocalDate.parse(body.get("expectedDeliveryDate").toString()) : null;
        String notes = body.get("notes") != null ? body.get("notes").toString() : null;
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lines = (List<Map<String, Object>>) body.getOrDefault("lines", List.of());
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseUtil.successResponse(
                procurementService.createPurchaseOrder(agencyId, supplierId, expected, notes, lines, currentUsername())));
    }

    @PostMapping("/purchase-orders/{id}/{action}")
    @PreAuthorize("hasAnyAuthority('ROLE_PURCHASE_ORDER','ROLE_ADMIN')")
    public ResponseEntity<Response> transitionPurchaseOrder(
            @PathVariable Long id,
            @PathVariable String action) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                procurementService.transitionPurchaseOrder(id, action, currentUsername())));
    }
}
