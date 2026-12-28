package com.optimize.elykia.tontine.web;

import com.optimize.elykia.tontine.domain.StockTontineReturn;
import com.optimize.elykia.tontine.domain.StockTontineReturnItem;
import java.util.List;
import com.optimize.elykia.tontine.application.StockExportService;
import com.optimize.elykia.tontine.application.StockTontineReturnService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * @deprecated Remplacé par les retours de stock unifiés ({@code /api/v2/commercial-stock-returns}, activité {@code TONTINE}).
 * Conservé jusqu'au lot 8 avec permissions rétablies.
 */
@Deprecated(since = "2.35.0", forRemoval = true)
@RestController
@RequestMapping("/api/v1/stock-tontine-return")
@RequiredArgsConstructor
public class StockTontineReturnController {

    private final StockTontineReturnService service;
    private final StockExportService stockExportService;

    @PostMapping("/create")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_STOCK_MANAGEMENT', 'ROLE_EDIT_TONTINE', 'ROLE_ADMIN')")
    public ResponseEntity<StockTontineReturn> createReturn(@RequestBody StockTontineReturn stockReturn) {
        throw new com.optimize.common.entities.exception.CustomValidationException(
                "Les retours tontine se créent désormais via /api/v2/commercial-stock-requests/returns.");
    }

    @PutMapping("/{id}/validate")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_ADMIN')")
    public ResponseEntity<StockTontineReturn> validateReturn(@PathVariable Long id) {
        return ResponseEntity.ok(service.validate(id));
    }

    @PutMapping("/{id}/cancel")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_ADMIN')")
    public ResponseEntity<Void> cancelReturn(@PathVariable Long id) {
        service.cancelReturn(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/collector/{collector}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_CONSULT_TONTINE', 'ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_ADMIN')")
    public ResponseEntity<Page<StockTontineReturn>> getByCollector(@PathVariable String collector, Pageable pageable) {
        return ResponseEntity.ok(service.getByCollector(collector, pageable));
    }

    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_CONSULT_TONTINE', 'ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_ADMIN')")
    public ResponseEntity<StockTontineReturn> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping("/{id}/items")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_CONSULT_TONTINE', 'ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_ADMIN')")
    public ResponseEntity<List<StockTontineReturnItem>> getItems(@PathVariable Long id) {
        return ResponseEntity.ok(service.getItemsById(id));
    }

    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_CONSULT_TONTINE', 'ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_ADMIN')")
    public ResponseEntity<Page<com.optimize.elykia.tontine.web.dto.StockTontineReturnListDto>> getAll(
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Pageable pageable) {
        return ResponseEntity.ok(service.getAll(collector, startDate, endDate, pageable));
    }

    @GetMapping("/kpis")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_CONSULT_TONTINE', 'ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_ADMIN')")
    public ResponseEntity<com.optimize.elykia.sale.web.dto.StockReturnKpiDto> getKpis(
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(service.getKpis(collector, startDate, endDate));
    }

    @GetMapping("/export/pdf")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_CONSULT_TONTINE', 'ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_ADMIN')")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) List<Long> requestIds) {

        byte[] pdfContent = stockExportService.generateStockTontineReturnPdfExport(startDate, endDate, collector, requestIds);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        String filename = "fiche-retours-stock-tontine-" + LocalDate.now() + ".pdf";
        headers.setContentDispositionFormData("attachment", filename);
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");

        return new ResponseEntity<>(pdfContent, headers, org.springframework.http.HttpStatus.OK);
    }
}
