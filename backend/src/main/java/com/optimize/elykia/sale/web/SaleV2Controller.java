package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.application.SaleV2QueryService;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.web.dto.SaleDashboardView;
import com.optimize.elykia.sale.web.dto.SaleListItemView;
import com.optimize.elykia.sale.web.dto.SaleListSummaryView;
import com.optimize.elykia.sale.web.dto.SaleSheetView;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v2/sales")
@CrossOrigin
@PreAuthorize("hasAuthority('" + UserPermissionConstant.CONSULT_CREDIT + "')")
public class SaleV2Controller {

    private final SaleV2QueryService service;

    public SaleV2Controller(SaleV2QueryService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<PageResponse<SaleListItemView>> list(
            @RequestParam(required = false) OperationType type,
            @RequestParam(required = false) CreditStatus status,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Pageable pageable) {
        return ResponseEntity.ok(service.list(type, status, commercial, from, to, pageable));
    }

    @GetMapping("/summary")
    public ResponseEntity<SaleListSummaryView> summary(
            @RequestParam(required = false) OperationType type,
            @RequestParam(required = false) CreditStatus status,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(service.summary(type, status, commercial, from, to));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<SaleDashboardView> dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(service.dashboard(from, to));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SaleSheetView> sheet(@PathVariable Long id) {
        return ResponseEntity.ok(service.sheet(id));
    }
}
