package com.optimize.elykia.core.controller.stock;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import java.util.List;
import com.optimize.elykia.core.dto.CreateStockRequestFromDeliveriesDto;
import com.optimize.elykia.core.dto.PartialDeliveryResponseDTO;
import com.optimize.elykia.core.dto.PendingOrderStockPreviewDto;
import com.optimize.elykia.core.service.stock.StockExportService;
import com.optimize.elykia.core.service.stock.StockTontineRequestManualCreateService;
import com.optimize.elykia.core.service.stock.StockTontineRequestService;
import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapCreatedDto;
import com.optimize.elykia.core.service.tontine.TontineDeliveryStockRequestService;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapService;
import com.optimize.elykia.core.util.StockTontineDeliveryErrors;
import com.optimize.elykia.core.util.UserPermissionConstant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@RestController
@RequestMapping("/api/v1/stock-tontine-request")
@RequiredArgsConstructor
@Slf4j
public class StockTontineRequestController {

    private final StockTontineRequestService service;
    private final StockTontineRequestManualCreateService manualCreateService;
    private final StockExportService stockExportService;
    private final TontineDeliveryStockRequestService deliveryStockRequestService;
    private final TontineStockGapService stockGapService;

    @PostMapping("/create")
    public ResponseEntity<StockTontineRequest> createRequest(@RequestBody StockTontineRequest request) {
        return ResponseEntity.ok(manualCreateService.create(request));
    }

    @PostMapping("/from-deliveries/preview")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ORDER_STOCK_REQUEST + "')")
    public ResponseEntity<PendingOrderStockPreviewDto> previewFromDeliveries(
            @RequestBody @Valid CreateStockRequestFromDeliveriesDto dto) {
        return ResponseEntity.ok(deliveryStockRequestService.preview(dto.getDeliveryIds()));
    }

    @PostMapping("/from-deliveries")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ORDER_STOCK_REQUEST + "')")
    public ResponseEntity<List<StockTontineRequest>> createFromDeliveries(
            @RequestBody @Valid CreateStockRequestFromDeliveriesDto dto) {
        return ResponseEntity.ok(deliveryStockRequestService.create(dto.getDeliveryIds()));
    }

    @PostMapping("/from-pending-deliveries/preview")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ORDER_STOCK_REQUEST + "')")
    public ResponseEntity<PendingOrderStockPreviewDto> previewPendingDeliveries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(deliveryStockRequestService.previewPending(
                startOf(dateFrom), endOf(dateTo), plannedFrom, plannedTo, commercial, search));
    }

    @PostMapping("/from-filtered-deliveries/preview")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ORDER_STOCK_REQUEST + "')")
    public ResponseEntity<PendingOrderStockPreviewDto> previewFilteredDeliveries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(deliveryStockRequestService.previewFiltered(
                startOf(dateFrom), endOf(dateTo), plannedFrom, plannedTo, commercial, search));
    }

    @PostMapping("/from-filtered-deliveries")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ORDER_STOCK_REQUEST + "')")
    public ResponseEntity<List<StockTontineRequest>> createFromFilteredDeliveries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(deliveryStockRequestService.createFromFiltered(
                startOf(dateFrom), endOf(dateTo), plannedFrom, plannedTo, commercial, search));
    }

    @PostMapping("/from-stock-gap")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ORDER_STOCK_REQUEST + "')")
    public ResponseEntity<List<TontineStockGapCreatedDto>> createFromStockGap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        return ResponseEntity.ok(stockGapService.create(date, unplanned, commercial, statuses));
    }

    @PostMapping("/from-pending-deliveries")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ORDER_STOCK_REQUEST + "')")
    public ResponseEntity<List<StockTontineRequest>> createFromPendingDeliveries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(deliveryStockRequestService.createFromPending(
                startOf(dateFrom), endOf(dateTo), plannedFrom, plannedTo, commercial, search));
    }

    @PutMapping("/{id}/validate")
    public ResponseEntity<StockTontineRequest> validateRequest(@PathVariable Long id) {
        return ResponseEntity.ok(service.validate(id));
    }

    @PutMapping("/{id}/deliver")
    public ResponseEntity<PartialDeliveryResponseDTO> deliverRequest(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(service.deliver(id));
        } catch (RuntimeException ex) {
            if (!StockTontineDeliveryErrors.isPersistenceConflict(ex)) {
                throw ex;
            }
            log.error("Livraison de la demande de stock tontine {} refusée par la base", id, ex);
            throw new CustomValidationException(StockTontineDeliveryErrors.PERSISTENCE_MESSAGE);
        }
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<Void> cancelRequest(@PathVariable Long id) {
        service.cancelRequest(id);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/{id}/refuse")
    public ResponseEntity<Void> refuseRequest(@PathVariable Long id) {
        service.refuseRequest(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/collector/{collector}")
    public ResponseEntity<Page<com.optimize.elykia.core.dto.stock.StockTontineRequestListDto>> getByCollector(@PathVariable String collector, Pageable pageable) {
        return ResponseEntity.ok(service.getAll(collector, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<StockTontineRequest> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping("/{id}/linked-orders")
    public ResponseEntity<List<com.optimize.elykia.core.dto.stock.LinkedTontineOrderDto>> linkedOrders(
            @PathVariable Long id) {
        return ResponseEntity.ok(service.linkedOrders(id));
    }

    @GetMapping("/{id}/items")
    public ResponseEntity<List<StockTontineRequestItem>> getItems(@PathVariable Long id) {
        return ResponseEntity.ok(service.getItemsById(id));
    }

    @GetMapping
    public ResponseEntity<Page<com.optimize.elykia.core.dto.stock.StockTontineRequestListDto>> getAll(
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Pageable pageable) {
        return ResponseEntity.ok(service.getAll(collector, startDate, endDate, pageable));
    }

    @GetMapping("/kpis")
    public ResponseEntity<com.optimize.elykia.core.dto.stock.StockRequestKpiDto> getKpis(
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

        byte[] pdfContent = stockExportService.generateStockTontineRequestSortiePdfExport(startDate, endDate, collector, requestIds);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        String filename = "fiche-sortie-stock-tontine-" + LocalDate.now() + ".pdf";
        headers.setContentDispositionFormData("attachment", filename);
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");

        return new ResponseEntity<>(pdfContent, headers, org.springframework.http.HttpStatus.OK);
    }

    private LocalDateTime startOf(LocalDate date) {
        return date != null ? date.atStartOfDay() : null;
    }

    private LocalDateTime endOf(LocalDate date) {
        return date != null ? date.atTime(LocalTime.MAX) : null;
    }
}
