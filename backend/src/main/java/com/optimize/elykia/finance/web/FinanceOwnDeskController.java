package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FinanceOwnDeskService;
import com.optimize.elykia.finance.web.dto.DaySheetView;
import com.optimize.elykia.finance.web.dto.OwnDeskView;
import com.optimize.elykia.finance.web.dto.SignDaySheetRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/v2/finance")
@CrossOrigin
public class FinanceOwnDeskController {

    private static final String OWN = "hasAnyAuthority('"
            + UserPermissionConstant.PROMOTER + "','"
            + UserPermissionConstant.RECOVERY_MANAGER + "','"
            + UserPermissionConstant.FINANCE_VIEW + "','"
            + UserPermissionConstant.OPEN_CASH_DESK + "','"
            + UserPermissionConstant.CLOSE_CASH_DESK + "')";
    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";

    private final FinanceOwnDeskService desk;

    public FinanceOwnDeskController(FinanceOwnDeskService desk) {
        this.desk = desk;
    }

    @GetMapping("/own-desk")
    @PreAuthorize(OWN)
    public OwnDeskView ownDesk() {
        return desk.ownDesk();
    }

    @GetMapping("/day-status")
    @PreAuthorize(OWN)
    public java.util.Map<String, Object> dayStatus() {
        return desk.dayStatus();
    }

    @PostMapping("/day-ticketing")
    @PreAuthorize(OWN)
    public java.util.Map<String, Object> dayTicketing(@RequestBody java.util.Map<String, Object> body) {
        return desk.dayTicketing(body);
    }

    @GetMapping("/day-sheets")
    @PreAuthorize(VIEW)
    public DaySheetView sheet(
            @RequestParam String username,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return desk.sheet(username, date);
    }

    @PostMapping("/day-sheets")
    @PreAuthorize(OWN)
    public DaySheetView sign(@RequestBody SignDaySheetRequest request) {
        return desk.sign(request);
    }
}
