package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FinanceMonthClosureService;
import com.optimize.elykia.finance.web.dto.CloseMonthRequest;
import com.optimize.elykia.finance.web.dto.MonthClosureView;
import com.optimize.elykia.finance.web.dto.ReopenMonthRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/finance/month-closures")
@CrossOrigin
public class FinanceMonthClosureController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String CLOSE = "hasAuthority('" + UserPermissionConstant.FINANCE_MONTH_CLOSE + "')";
    private static final String REOPEN = "hasAuthority('" + UserPermissionConstant.FINANCE_DAY_REOPEN + "')";

    private final FinanceMonthClosureService months;

    public FinanceMonthClosureController(FinanceMonthClosureService months) {
        this.months = months;
    }

    @GetMapping("/{month}")
    @PreAuthorize(VIEW)
    public MonthClosureView review(@PathVariable String month) {
        return months.review(month);
    }

    @PostMapping("/{month}/close")
    @PreAuthorize(CLOSE)
    public MonthClosureView close(@PathVariable String month, @RequestBody CloseMonthRequest request) {
        return months.close(month, request);
    }

    @PostMapping("/{month}/reopen")
    @PreAuthorize(REOPEN)
    public MonthClosureView reopen(@PathVariable String month, @RequestBody ReopenMonthRequest request) {
        return months.reopen(month, request);
    }

    @GetMapping("/{month}/sheet.pdf")
    @PreAuthorize(VIEW)
    public ResponseEntity<byte[]> pdf(@PathVariable String month) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"cloture-mois.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(months.pdf(month));
    }

    @GetMapping("/{month}/sheet.xlsx")
    @PreAuthorize(VIEW)
    public ResponseEntity<byte[]> excel(@PathVariable String month) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cloture-mois.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(months.excel(month));
    }
}
