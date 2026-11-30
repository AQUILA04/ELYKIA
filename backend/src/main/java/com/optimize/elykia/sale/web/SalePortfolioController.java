package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.application.SalePortfolioService;
import com.optimize.elykia.sale.web.dto.RecoveryPromiseBody;
import com.optimize.elykia.sale.web.dto.RecoveryPromiseView;
import com.optimize.elykia.sale.web.dto.SaleAgingView;
import com.optimize.elykia.sale.web.dto.SaleDecisionBody;
import com.optimize.elykia.sale.web.dto.SaleLateItemView;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/sales")
@CrossOrigin
public class SalePortfolioController {

    private static final String READ = "hasAuthority('" + UserPermissionConstant.CONSULT_CREDIT + "')";
    private static final String PROMISE = "hasAuthority('" + UserPermissionConstant.RECOVERY_PROMISE + "')";

    private final SalePortfolioService service;

    public SalePortfolioController(SalePortfolioService service) {
        this.service = service;
    }

    @GetMapping("/portfolio/aging")
    @PreAuthorize(READ)
    public SaleAgingView aging() {
        return service.aging();
    }

    @GetMapping("/late")
    @PreAuthorize(READ)
    public PageResponse<SaleLateItemView> late(
            @RequestParam(required = false) String commercial,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.late(commercial, page, size);
    }

    /** Échéances : crédits en cours dont la fin prévue tombe entre {@code from} et {@code to} (SQL, paginé). */
    @GetMapping("/closing")
    @PreAuthorize(READ)
    public PageResponse<com.optimize.elykia.sale.web.dto.SaleClosingItemView> closing(
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to,
            @RequestParam(required = false) String commercial,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.closing(from, to, commercial, page, size);
    }

    @GetMapping("/{id}/promises")
    @PreAuthorize(READ)
    public List<RecoveryPromiseView> promises(@PathVariable Long id) {
        return service.promises(id);
    }

    @PostMapping("/{id}/promises")
    @PreAuthorize(PROMISE)
    public ResponseEntity<RecoveryPromiseView> promise(@PathVariable Long id, @RequestBody RecoveryPromiseBody body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.promise(id, body));
    }

    @PostMapping("/{id}/promises/{promiseId}/outcome")
    @PreAuthorize(PROMISE)
    public RecoveryPromiseView closePromise(
            @PathVariable Long id,
            @PathVariable Long promiseId,
            @RequestBody SaleDecisionBody body) {
        return service.closePromise(id, promiseId, body == null ? null : body.decision());
    }
}
