package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.domain.StockReturn;
import com.optimize.elykia.sale.domain.StockReturnItem;
import java.util.List;
import com.optimize.elykia.sale.application.StockReturnService;
import com.optimize.elykia.sale.api.SalePdfExportPort;
import org.springframework.data.domain.Page;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.sale.web.dto.StockReturnDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * @deprecated Le retour v1 s'appuie sur {@code CommercialMonthlyStock}. Remplacé par
 * {@code /api/v2/commercial-stock-returns}. Suppression avec le stock mensuel.
 */
@Deprecated(since = "2.21.0", forRemoval = true)
@RestController
@RequestMapping("/api/stock-returns")
public class StockReturnController  {

    private final StockReturnService service;
    private final SalePdfExportPort salePdfExportPort;

    public StockReturnController(StockReturnService service, SalePdfExportPort salePdfExportPort) {
        this.service = service;
        this.salePdfExportPort = salePdfExportPort;
    }

    @PostMapping("/create")
    public ResponseEntity<StockReturn> createReturn(@RequestBody StockReturn stockReturn) {
        throw new com.optimize.common.entities.exception.CustomValidationException(
                "Les retours de stock se créent désormais via /api/v2/commercial-stock-requests/returns.");
    }

    @PostMapping(value = { "/historique", "/v1/historique" })
    public ResponseEntity<Response> createHistoriqueReturn(@RequestBody @Valid StockReturnDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(service.createHistoriqueReturn(dto)),
                HttpStatus.CREATED);
    }

    @PutMapping("/{id}/validate")
    public ResponseEntity<StockReturn> validateReturn(@PathVariable Long id) {
        return ResponseEntity.ok(service.validateReturn(id));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<Void> cancelReturn(@PathVariable Long id) {
        service.cancelReturn(id);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/{id}/refuse")
    public ResponseEntity<Void> refuseReturn(@PathVariable Long id) {
        service.refuseReturn(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/collector/{collector}")
    public ResponseEntity<Page<StockReturn>> getByCollector(@PathVariable String collector, Pageable pageable) {
        return ResponseEntity.ok(((com.optimize.elykia.sale.infrastructure.persistence.StockReturnRepository)service.getRepository()).findByCollector(collector, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<StockReturn> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping("/{id}/items")
    public ResponseEntity<List<StockReturnItem>> getItems(@PathVariable Long id) {
        return ResponseEntity.ok(service.getItemsById(id));
    }

    @GetMapping
    public ResponseEntity<Page<com.optimize.elykia.sale.web.dto.StockReturnListDto>> getAll(
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Pageable pageable) {
        return ResponseEntity.ok(service.getAll(collector, startDate, endDate, pageable));
    }

    @GetMapping("/kpis")
    public ResponseEntity<com.optimize.elykia.sale.web.dto.StockReturnKpiDto> getKpis(
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(service.getKpis(collector, startDate, endDate));
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) List<Long> requestIds) {

        byte[] pdfContent = salePdfExportPort.generateStockReturnPdf(startDate, endDate, collector, requestIds);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment", "fiche-retours-stock-" + LocalDate.now() + ".pdf");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");

        return ResponseEntity.ok(pdfContent);
    }
}
