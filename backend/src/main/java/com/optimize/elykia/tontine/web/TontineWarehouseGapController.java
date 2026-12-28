package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.application.gap.TontineStockGapService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/tontines/warehouse-gap")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Manques magasin des livraisons tontine")
@CrossOrigin
public class TontineWarehouseGapController {

    private final TontineStockGapService stockGapService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_WAREHOUSE_GAP + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> gap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String statuses) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                stockGapService.warehouse(date, unplanned, statuses)));
    }

    @GetMapping("/members")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_WAREHOUSE_GAP + "', '" + UserPermissionConstant.ADMIN + "')")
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

    @GetMapping("/commercial")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_DELIVERY_BOARD + "', '"
            + UserPermissionConstant.TONTINE_WAREHOUSE_GAP + "')")
    public ResponseEntity<Response> commercialGap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                stockGapService.gap(date, unplanned, commercial, statuses)));
    }

    @PostMapping("/commercial/requests")
    @PreAuthorize("hasAnyAuthority('ROLE_ORDER_STOCK_REQUEST', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> createRequests(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean unplanned,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String statuses) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                stockGapService.create(date, unplanned, commercial, statuses)));
    }
}
