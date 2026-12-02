package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FinanceAgencyCloseService;
import com.optimize.elykia.finance.web.dto.AgencyClosureSheet;
import com.optimize.elykia.finance.web.dto.CashAccountClosureView;
import com.optimize.elykia.finance.web.dto.CloseCashAccountRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v2/finance/agency-closure")
@CrossOrigin
public class FinanceAgencyCloseController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String CLOSE_ONE = "hasAnyAuthority('"
            + UserPermissionConstant.FINANCE_CASH_COUNT + "','"
            + UserPermissionConstant.FINANCE_DAY_CLOSE + "')";

    private final FinanceAgencyCloseService closures;

    public FinanceAgencyCloseController(FinanceAgencyCloseService closures) {
        this.closures = closures;
    }

    @GetMapping
    @PreAuthorize(VIEW)
    public AgencyClosureSheet sheet(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return closures.sheet(date);
    }

    @PostMapping("/accounts")
    @PreAuthorize(CLOSE_ONE)
    public CashAccountClosureView closeAccount(@RequestBody CloseCashAccountRequest request) {
        return closures.closeAccount(request);
    }

    @GetMapping("/sheet.pdf")
    @PreAuthorize(VIEW)
    public ResponseEntity<byte[]> pdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"arrete-caisse.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(closures.pdf(date));
    }
}
