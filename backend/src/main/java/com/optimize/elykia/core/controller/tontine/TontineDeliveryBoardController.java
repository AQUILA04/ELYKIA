package com.optimize.elykia.core.controller.tontine;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.core.service.tontine.board.TontineDeliveryBoardPdfSection;
import com.optimize.elykia.core.service.tontine.board.TontineDeliveryBoardPdfService;
import com.optimize.elykia.core.service.tontine.board.TontineDeliveryBoardService;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapExportService;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapService;
import com.optimize.elykia.core.util.UserPermissionConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.UncheckedIOException;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/tontines/delivery-board")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Board de pilotage des livraisons tontine")
@CrossOrigin
@PreAuthorize("hasAuthority('" + UserPermissionConstant.TONTINE_DELIVERY_BOARD + "')")
public class TontineDeliveryBoardController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final TontineDeliveryBoardService boardService;
    private final TontineDeliveryBoardPdfService pdfService;
    private final TontineStockGapService stockGapService;
    private final TontineStockGapExportService stockGapExportService;

    @GetMapping("/summary")
    @Operation(summary = "Indicateurs du board : étapes, montants livrés, part société, commerciaux, demandes de sortie")
    public ResponseEntity<Response> summary(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String locality) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(boardService.summary(year, commercial, locality)), HttpStatus.OK);
    }

    @GetMapping("/members")
    @Operation(summary = "Membres du board, paginés : étape (ou REMAINING, DIRECT, ALL), commercial, localité, recherche, date de livraison prévue (plannedFrom, plannedTo, bornes incluses)")
    public ResponseEntity<Response> members(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false, defaultValue = "REMAINING") String stage,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String locality,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            Pageable pageable) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(boardService.members(year, stage, commercial, locality, search,
                        plannedFrom, plannedTo, pageable)),
                HttpStatus.OK);
    }

    @GetMapping("/pdf")
    @Operation(summary = "PDF d'une catégorie du board : SUMMARY, COMMERCIALS, REQUESTS, ARTICLES ou une liste de membres")
    public ResponseEntity<byte[]> downloadPdf(
            @RequestParam String section,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String locality,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo) {
        TontineDeliveryBoardPdfSection parsed = TontineDeliveryBoardPdfSection.parse(section);
        byte[] pdf = pdfService.generate(parsed, year, commercial, locality, search, plannedFrom, plannedTo);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + pdfService.fileName(parsed, year))
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/stock-gap")
    @Operation(summary = "Manque de stock tontine pour une date de livraison, ou le jour Non planifié")
    public ResponseEntity<Response> stockGap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                stockGapService.gap(date, unplanned, commercial, statuses)));
    }

    @GetMapping("/stock-gap/members")
    @Operation(summary = "Membres dont au moins un article de la commande manque au magasin")
    public ResponseEntity<Response> stockGapMembers(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                stockGapService.shortMembers(date, unplanned, commercial, statuses, page, size)));
    }

    @GetMapping(value = "/stock-gap/members/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> stockGapMembersPdf(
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

    @GetMapping("/stock-gap/members/excel")
    public ResponseEntity<StreamingResponseBody> stockGapMembersExcel(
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

    @GetMapping(value = "/stock-gap/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> stockGapPdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        byte[] body = stockGapExportService.gapPdf(date, unplanned, commercial, statuses);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + stockGapExportService.gapFileName(date, unplanned, "pdf"))
                .contentType(MediaType.APPLICATION_PDF)
                .body(body);
    }

    @GetMapping(value = "/stock-gap/excel")
    public ResponseEntity<StreamingResponseBody> stockGapExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        StreamingResponseBody body = out -> {
            try {
                stockGapExportService.gapExcel(date, unplanned, commercial, statuses, out);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + stockGapExportService.gapFileName(date, unplanned, "xlsx"))
                .contentType(XLSX)
                .body(body);
    }
}
