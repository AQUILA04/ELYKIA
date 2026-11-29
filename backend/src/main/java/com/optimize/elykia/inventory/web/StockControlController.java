package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.application.StockAdjustmentService;
import com.optimize.elykia.inventory.application.StockCountService;
import com.optimize.elykia.inventory.application.document.StockDocument;
import com.optimize.elykia.inventory.application.document.StockDocumentRenderer;
import com.optimize.elykia.inventory.application.document.StockDocumentService;
import com.optimize.elykia.inventory.application.StockPeriodService;
import com.optimize.elykia.inventory.domain.*;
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
 * Contrôleur v2 de contrôle du stock : campagnes d'inventaire, ajustements motivés et clôtures mensuelles (Lots 4 & 6, §10.4).
 */
@RestController
@RequestMapping("api/v2/stock")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Tag(name = "API Contrôle Stock v2 (Inventaires, Ajustements, Clôtures)")
@CrossOrigin
public class StockControlController {

    private static final SortWhitelist COUNT_SORT = SortWhitelist.of("plannedDate", "reference", "status", "countType", "createdAt");
    private static final SortWhitelist COUNT_LINE_SORT = SortWhitelist.of("binLocation", "articleId", "status", "discrepancyValue", "id");
    private static final SortWhitelist ADJ_SORT = SortWhitelist.of("createdAt", "reference", "status", "reasonCode", "totalValue");

    private final StockCountService countService;
    private final StockAdjustmentService adjustmentService;
    private final StockPeriodService periodService;
    private final UserService userService;
    private final StockDocumentService documentService;
    private final StockDocumentRenderer documentRenderer;

    // ---- DOCUMENTS (PDF / Excel) ----

    @GetMapping("/counts/{id}/count-sheet.pdf")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_COUNT_STOCK','ROLE_PLAN_STOCK_COUNT')")
    @Operation(summary = "Feuille de comptage à l'aveugle (sans quantité système)")
    public ResponseEntity<byte[]> countSheetPdf(@PathVariable Long id) {
        StockDocument doc = documentService.countSheet(id);
        return StockFileResponses.pdf(documentRenderer.toPdf(doc), doc.fileBaseName());
    }

    @GetMapping("/counts/{id}/pdf")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_APPROVE_STOCK_COUNT')")
    @Operation(summary = "Rapport d'inventaire en PDF (écarts et décisions)")
    public ResponseEntity<byte[]> countReportPdf(@PathVariable Long id) {
        StockDocument doc = documentService.countReport(id);
        return StockFileResponses.pdf(documentRenderer.toPdf(doc), doc.fileBaseName());
    }

    @GetMapping("/counts/{id}/report.xlsx")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_APPROVE_STOCK_COUNT')")
    @Operation(summary = "Rapport d'inventaire en Excel")
    public ResponseEntity<byte[]> countReportXlsx(@PathVariable Long id) {
        StockDocument doc = documentService.countReport(id);
        return StockFileResponses.xlsx(documentRenderer.toXlsx(doc), doc.fileBaseName());
    }

    @GetMapping("/adjustments/{id}/pdf")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_STOCK_ADJUSTMENT','ROLE_APPROVE_STOCK_ADJUSTMENT')")
    @Operation(summary = "Bon d'ajustement en PDF")
    public ResponseEntity<byte[]> adjustmentPdf(@PathVariable Long id) {
        StockDocument doc = documentService.adjustment(id);
        return StockFileResponses.pdf(documentRenderer.toPdf(doc), doc.fileBaseName());
    }

    @GetMapping("/periods/{id}/report.pdf")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Rapport de clôture mensuelle en PDF (valorisation figée)")
    public ResponseEntity<byte[]> periodReportPdf(@PathVariable Long id) {
        StockDocument doc = documentService.periodReport(id);
        return StockFileResponses.pdf(documentRenderer.toPdf(doc), doc.fileBaseName());
    }

    @GetMapping("/periods/{id}/report.xlsx")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Rapport de clôture mensuelle en Excel (valorisation figée)")
    public ResponseEntity<byte[]> periodReportXlsx(@PathVariable Long id) {
        StockDocument doc = documentService.periodReport(id);
        return StockFileResponses.xlsx(documentRenderer.toXlsx(doc), doc.fileBaseName());
    }

    private String currentUsername() {
        return userService.getCurrentUser() != null ? userService.getCurrentUser().getUsername() : "SYSTEM";
    }

    // ---- INVENTAIRES (StockCount) ----

    @GetMapping("/counts")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_PLAN_STOCK_COUNT','ROLE_COUNT_STOCK')")
    public ResponseEntity<Response> listCounts(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) StockCountStatus status,
            @RequestParam(required = false) StockCountType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "plannedDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(countService.search(agencyId, status, type, from, to, COUNT_SORT.apply(pageable)))));
    }

    @PostMapping("/counts")
    @PreAuthorize("hasAnyAuthority('ROLE_PLAN_STOCK_COUNT','ROLE_ADMIN')")
    public ResponseEntity<Response> createCount(@RequestBody Map<String, Object> body) {
        Long agencyId = body.get("agencyId") != null ? ((Number) body.get("agencyId")).longValue() : null;
        StockCountType type = body.get("type") != null ? StockCountType.valueOf(body.get("type").toString()) : StockCountType.FULL;
        LocalDate plannedDate = body.get("plannedDate") != null ? LocalDate.parse(body.get("plannedDate").toString()) : null;
        Boolean blind = body.get("blind") != null ? (Boolean) body.get("blind") : null;
        Boolean recount = body.get("recount") != null ? (Boolean) body.get("recount") : null;
        Boolean freeze = body.get("freeze") != null ? (Boolean) body.get("freeze") : null;
        @SuppressWarnings("unchecked")
        List<Long> articleIds = body.get("articleIds") != null
                ? ((List<Number>) body.get("articleIds")).stream().map(Number::longValue).toList() : null;
        String scope = body.get("scope") != null ? body.get("scope").toString() : null;
        String notes = body.get("notes") != null ? body.get("notes").toString() : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseUtil.successResponse(
                countService.createCampaign(agencyId, type, plannedDate, blind, recount, freeze, articleIds, scope, notes, currentUsername())));
    }

    @PostMapping("/counts/{id}/start")
    @PreAuthorize("hasAnyAuthority('ROLE_PLAN_STOCK_COUNT','ROLE_ADMIN')")
    public ResponseEntity<Response> startCount(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(countService.start(id, currentUsername())));
    }

    @GetMapping("/counts/{id}/lines")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_COUNT_STOCK')")
    public ResponseEntity<Response> countLines(
            @PathVariable Long id,
            @RequestParam(required = false) StockCountLineStatus status,
            @RequestParam(required = false) String bin,
            @PageableDefault(size = 50, sort = "binLocation") Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(countService.getLines(id, status, bin, COUNT_LINE_SORT.apply(pageable)))));
    }

    @PutMapping("/counts/{id}/lines/{lineId}/count")
    @PreAuthorize("hasAnyAuthority('ROLE_COUNT_STOCK','ROLE_ADMIN')")
    public ResponseEntity<Response> recordLineCount(
            @PathVariable Long id,
            @PathVariable Long lineId,
            @RequestBody Map<String, Object> body) {
        int round = body.get("round") != null ? ((Number) body.get("round")).intValue() : 1;
        int qty = body.get("quantity") != null ? ((Number) body.get("quantity")).intValue()
                : (body.get("units") != null ? ((Number) body.get("units")).intValue() : 0);
        String note = body.get("note") != null ? body.get("note").toString() : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(
                countService.recordCount(id, lineId, round, qty, note, currentUsername())));
    }

    @PostMapping("/counts/{id}/finish-counting")
    @PreAuthorize("hasAnyAuthority('ROLE_COUNT_STOCK','ROLE_PLAN_STOCK_COUNT','ROLE_ADMIN')")
    public ResponseEntity<Response> finishCounting(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(countService.finishCounting(id)));
    }

    @GetMapping("/counts/{id}/discrepancies")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_APPROVE_STOCK_COUNT')")
    public ResponseEntity<Response> countDiscrepancies(
            @PathVariable Long id,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(countService.getDiscrepancies(id, COUNT_LINE_SORT.apply(pageable)))));
    }

    @GetMapping("/counts/{id}/summary")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> countSummary(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(countService.getSummary(id)));
    }

    @PutMapping("/counts/{id}/lines/{lineId}/decision")
    @PreAuthorize("hasAnyAuthority('ROLE_APPROVE_STOCK_COUNT','ROLE_ADMIN')")
    public ResponseEntity<Response> decideCountLine(
            @PathVariable Long id,
            @PathVariable Long lineId,
            @RequestBody Map<String, Object> body) {
        StockCountDecision decision = StockCountDecision.valueOf(body.get("decision").toString());
        String reason = body.get("reason") != null ? body.get("reason").toString() : null;
        String impute = body.get("imputeUsername") != null ? body.get("imputeUsername").toString() : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(
                countService.decideLine(id, lineId, decision, reason, impute)));
    }

    @PostMapping("/counts/{id}/submit")
    @PreAuthorize("hasAnyAuthority('ROLE_PLAN_STOCK_COUNT','ROLE_APPROVE_STOCK_COUNT','ROLE_ADMIN')")
    public ResponseEntity<Response> submitCount(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(countService.submit(id, currentUsername())));
    }

    @PostMapping("/counts/{id}/approve")
    @PreAuthorize("hasAnyAuthority('ROLE_APPROVE_STOCK_COUNT','ROLE_ADMIN')")
    public ResponseEntity<Response> approveCount(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(countService.approveAndPost(id, currentUsername())));
    }

    @PostMapping("/counts/{id}/cancel")
    @PreAuthorize("hasAnyAuthority('ROLE_PLAN_STOCK_COUNT','ROLE_ADMIN')")
    public ResponseEntity<Response> cancelCount(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(countService.cancel(id, currentUsername())));
    }

    // ---- AJUSTEMENTS (StockAdjustment) ----

    @GetMapping("/adjustments")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_STOCK_ADJUSTMENT')")
    public ResponseEntity<Response> listAdjustments(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) StockAdjustmentStatus status,
            @RequestParam(required = false) String reasonCode,
            @RequestParam(required = false) StockAdjustmentOrigin origin,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(adjustmentService.search(agencyId, status, reasonCode, origin, from, to, ADJ_SORT.apply(pageable)))));
    }

    @GetMapping("/adjustments/kpis")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> adjustmentKpis(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(adjustmentService.getKpis(agencyId)));
    }

    @PostMapping("/adjustments")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_ADJUSTMENT','ROLE_ADMIN')")
    public ResponseEntity<Response> createAdjustment(@RequestBody Map<String, Object> body) {
        Long agencyId = body.get("agencyId") != null ? ((Number) body.get("agencyId")).longValue() : null;
        String reasonCode = body.get("reasonCode").toString();
        String notes = body.get("notes") != null ? body.get("notes").toString() : null;
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lines = (List<Map<String, Object>>) body.getOrDefault("lines", List.of());
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseUtil.successResponse(
                adjustmentService.createAdjustment(agencyId, reasonCode, StockAdjustmentOrigin.MANUAL, null, notes, lines, currentUsername())));
    }

    @PostMapping("/adjustments/{id}/submit")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_ADJUSTMENT','ROLE_ADMIN')")
    public ResponseEntity<Response> submitAdjustment(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(adjustmentService.submit(id, currentUsername())));
    }

    @PostMapping("/adjustments/{id}/approve")
    @PreAuthorize("hasAnyAuthority('ROLE_APPROVE_STOCK_ADJUSTMENT','ROLE_ADMIN')")
    public ResponseEntity<Response> approveAdjustment(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(adjustmentService.approveAndPost(id, currentUsername())));
    }

    @PostMapping("/adjustments/{id}/reject")
    @PreAuthorize("hasAnyAuthority('ROLE_APPROVE_STOCK_ADJUSTMENT','ROLE_ADMIN')")
    public ResponseEntity<Response> rejectAdjustment(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body != null && body.get("reason") != null ? body.get("reason").toString() : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(adjustmentService.reject(id, reason, currentUsername())));
    }

    // ---- CLÔTURES MENSUELLES (StockPeriod) ----

    @GetMapping("/periods")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> listPeriods(
            @RequestParam(required = false) Long agencyId,
            @PageableDefault(size = 20) Pageable pageable) {
        int size = Math.min(Math.max(pageable.getPageSize(), 1), SortWhitelist.MAX_PAGE_SIZE);
        Pageable safe = PageRequest.of(Math.max(0, pageable.getPageNumber()), size);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(periodService.search(agencyId, safe))));
    }

    @PostMapping("/periods/current")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_ADMIN')")
    public ResponseEntity<Response> ensureCurrentPeriod(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(periodService.ensureCurrentPeriod(agencyId)));
    }

    @GetMapping("/periods/{id}/checklist")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> periodChecklist(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(periodService.getClosingChecklist(id)));
    }

    @GetMapping("/periods/{id}/valuation")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> periodValuation(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(periodService.getProvisionalValuation(id)));
    }

    @PostMapping("/periods/{id}/start-closing")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_ADMIN')")
    public ResponseEntity<Response> startClosing(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(periodService.startClosing(id, currentUsername())));
    }

    @PostMapping("/periods/{id}/close")
    @PreAuthorize("hasAnyAuthority('ROLE_CLOSE_STOCK_PERIOD','ROLE_ADMIN')")
    public ResponseEntity<Response> closePeriod(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(periodService.close(id, currentUsername())));
    }

    @PostMapping("/periods/{id}/reopen")
    @PreAuthorize("hasAnyAuthority('ROLE_REOPEN_STOCK_PERIOD','ROLE_ADMIN')")
    public ResponseEntity<Response> reopenPeriod(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String reason = body.get("reason") != null ? body.get("reason").toString() : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(periodService.reopen(id, reason, currentUsername())));
    }
}
