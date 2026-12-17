package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FiscalYearService;
import com.optimize.elykia.finance.domain.FiscalYearCheckCode;
import com.optimize.elykia.finance.web.dto.FiscalYearViews;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/finance/fiscal-years")
@CrossOrigin
public class FiscalYearController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String AGENCY = "hasAnyAuthority('" + UserPermissionConstant.YEAR_CLOSE_AGENCY + "','"
            + UserPermissionConstant.YEAR_CLOSE + "')";
    private static final String COMPANY = "hasAuthority('" + UserPermissionConstant.YEAR_CLOSE + "')";
    private static final String REOPEN = "hasAuthority('" + UserPermissionConstant.YEAR_REOPEN + "')";

    private final FiscalYearService service;

    public FiscalYearController(FiscalYearService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(VIEW)
    public FiscalYearViews.Years years() {
        return service.years();
    }

    @GetMapping("/{year}")
    @PreAuthorize(VIEW)
    public FiscalYearViews.Overview overview(@PathVariable int year) {
        return service.overview(year);
    }

    @PutMapping("/{year}/agencies/{agencyId}/checks/{code}")
    @PreAuthorize(AGENCY)
    public FiscalYearViews.Overview confirm(@PathVariable int year, @PathVariable Long agencyId,
                                            @PathVariable FiscalYearCheckCode code,
                                            @RequestBody FiscalYearViews.CheckRequest request) {
        return service.confirm(year, agencyId, code, request.confirmed());
    }

    @PostMapping("/{year}/agencies/{agencyId}/close")
    @PreAuthorize(AGENCY)
    public FiscalYearViews.Overview closeAgency(@PathVariable int year, @PathVariable Long agencyId) {
        return service.closeAgency(year, agencyId);
    }

    @PostMapping("/{year}/agencies/{agencyId}/reopen")
    @PreAuthorize(REOPEN)
    public FiscalYearViews.Overview reopenAgency(@PathVariable int year, @PathVariable Long agencyId,
                                                 @RequestBody FiscalYearViews.ReasonRequest request) {
        return service.reopenAgency(year, agencyId, request.reason());
    }

    @PostMapping("/{year}/close")
    @PreAuthorize(COMPANY)
    public FiscalYearViews.Overview closeCompany(@PathVariable int year) {
        return service.closeCompany(year);
    }

    @PostMapping("/{year}/reopen")
    @PreAuthorize(REOPEN)
    public FiscalYearViews.Overview reopenCompany(@PathVariable int year,
                                                  @RequestBody FiscalYearViews.ReasonRequest request) {
        return service.reopenCompany(year, request.reason());
    }

    @PutMapping("/{year}/settings")
    @PreAuthorize(COMPANY)
    public FiscalYearViews.Overview settings(@PathVariable int year,
                                             @RequestBody FiscalYearViews.SettingsRequest request) {
        return service.updateSettings(year, request.complementaryEnd());
    }

    @GetMapping("/non-working-days")
    @PreAuthorize(VIEW)
    public List<FiscalYearViews.Holiday> holidays(@RequestParam int year) {
        return service.holidays(year);
    }

    @PostMapping("/non-working-days")
    @PreAuthorize(COMPANY)
    public List<FiscalYearViews.Holiday> addHoliday(@RequestBody FiscalYearViews.HolidayRequest request) {
        return service.addHoliday(request.date(), request.label());
    }

    @DeleteMapping("/non-working-days/{id}")
    @PreAuthorize(COMPANY)
    public void deleteHoliday(@PathVariable Long id) {
        service.deleteHoliday(id);
    }
}
