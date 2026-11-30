package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.application.SaleDayClosureService;
import com.optimize.elykia.sale.web.dto.SaleDayClosureView;
import com.optimize.elykia.sale.web.dto.SaleDayNoteBody;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v2/sales/day-closures")
@CrossOrigin
public class SaleDayClosureController {

    private static final String CLOSE = "hasAuthority('" + UserPermissionConstant.SALE_DAY_CLOSE + "')";
    private static final String REOPEN = "hasAuthority('" + UserPermissionConstant.SALE_DAY_REOPEN + "')";

    private final SaleDayClosureService service;

    public SaleDayClosureController(SaleDayClosureService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(CLOSE)
    public SaleDayClosureView sheet(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.sheet(date);
    }

    @GetMapping("/recent")
    @PreAuthorize(CLOSE)
    public List<SaleDayClosureView> recent() {
        return service.recent();
    }

    @PostMapping("/{date}/close")
    @PreAuthorize(CLOSE)
    public SaleDayClosureView close(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestBody(required = false) SaleDayNoteBody body) {
        return service.close(date, body == null ? null : body.note());
    }

    @PostMapping("/{date}/reopen")
    @PreAuthorize(REOPEN)
    public SaleDayClosureView reopen(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestBody SaleDayNoteBody body) {
        return service.reopen(date, body == null ? null : body.note());
    }

    @GetMapping(value = "/{date}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize(CLOSE)
    public ResponseEntity<byte[]> pdf(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=cloture-ventes-" + date + ".pdf")
                .body(service.pdf(date));
    }
}
