package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.CommercialCashDayQueryService;
import com.optimize.elykia.finance.web.dto.CommercialCashDayDetailView;
import com.optimize.elykia.finance.web.dto.CommercialCashDaySummaryView;
import com.optimize.elykia.finance.web.dto.CommercialCashDayView;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v2/finance/commercial-days")
@CrossOrigin
public class CommercialCashDayController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";

    private final CommercialCashDayQueryService days;

    public CommercialCashDayController(CommercialCashDayQueryService days) {
        this.days = days;
    }

    @GetMapping
    @PreAuthorize(VIEW)
    public PageResponse<CommercialCashDayView> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String state,
            Pageable pageable) {
        return days.list(date, state, pageable);
    }

    @GetMapping("/summary")
    @PreAuthorize(VIEW)
    public CommercialCashDaySummaryView summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return days.summary(date);
    }

    @GetMapping("/{username}/{date}")
    @PreAuthorize(VIEW)
    public CommercialCashDayDetailView detail(
            @PathVariable String username,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return days.detail(username, date);
    }
}
