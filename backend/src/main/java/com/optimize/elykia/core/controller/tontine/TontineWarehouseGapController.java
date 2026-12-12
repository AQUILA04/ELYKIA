package com.optimize.elykia.core.controller.tontine;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapExportService;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapService;
import com.optimize.elykia.core.util.UserPermissionConstant;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/tontines/warehouse-gap")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Manques magasin des livraisons tontine")
@CrossOrigin
@PreAuthorize("hasAuthority('" + UserPermissionConstant.TONTINE_WAREHOUSE_GAP + "')")
public class TontineWarehouseGapController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final TontineStockGapService stockGapService;
    private final TontineStockGapExportService stockGapExportService;

    @GetMapping
    public ResponseEntity<Response> gap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String statuses) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                stockGapService.warehouse(date, unplanned, statuses)));
    }

    @GetMapping("/members")
    public ResponseEntity<Response> members(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                stockGapService.shortMembers(date, unplanned, commercial, statuses, page, size)));
    }

    @GetMapping(value = "/members/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> membersPdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        byte[] body = stockGapExportService.membersPdf(date, unplanned, commercial, statuses);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + stockGapExportService.membersFileName(date, unplanned, "pdf"))
                .contentType(MediaType.APPLICATION_PDF)
                .body(body);
    }

    @GetMapping("/members/excel")
    public ResponseEntity<StreamingResponseBody> membersExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        StreamingResponseBody body = out -> {
            try {
                stockGapExportService.membersExcel(date, unplanned, commercial, statuses, out);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + stockGapExportService.membersFileName(date, unplanned, "xlsx"))
                .contentType(XLSX)
                .body(body);
    }

    @GetMapping(value = "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> pdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String statuses) {
        byte[] body = stockGapExportService.warehousePdf(date, unplanned, statuses);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + stockGapExportService.warehouseFileName(date, unplanned, "pdf"))
                .contentType(MediaType.APPLICATION_PDF)
                .body(body);
    }

    @GetMapping("/excel")
    public ResponseEntity<StreamingResponseBody> excel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String statuses) {
        StreamingResponseBody body = out -> {
            try {
                stockGapExportService.warehouseExcel(date, unplanned, statuses, out);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + stockGapExportService.warehouseFileName(date, unplanned, "xlsx"))
                .contentType(XLSX)
                .body(body);
    }
}
