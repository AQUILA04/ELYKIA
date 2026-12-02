package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FinanceRemittanceService;
import com.optimize.elykia.finance.web.dto.DeclareRemittanceRequest;
import com.optimize.elykia.finance.web.dto.ManagerRemittanceView;
import com.optimize.elykia.finance.web.dto.ReceiveRemittanceRequest;
import com.optimize.elykia.finance.web.dto.ReceiveSessionRemittanceRequest;
import com.optimize.elykia.finance.web.dto.RemittancePreviewView;
import com.optimize.elykia.finance.web.dto.SessionRemittanceView;
import com.optimize.elykia.finance.web.dto.SubmitRemittanceRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/v2/finance")
@CrossOrigin
public class FinanceRemittanceController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String SESSION = "hasAuthority('" + UserPermissionConstant.FINANCE_SESSION_REMITTANCE_RECEIVE + "')";
    private static final String SUBMIT = "hasAuthority('" + UserPermissionConstant.FINANCE_REMITTANCE_SUBMIT + "')";
    private static final String RECEIVE = "hasAuthority('" + UserPermissionConstant.FINANCE_REMITTANCE_RECEIVE + "')";

    private final FinanceRemittanceService remittances;

    public FinanceRemittanceController(FinanceRemittanceService remittances) {
        this.remittances = remittances;
    }

    @GetMapping("/session-remittances/pending")
    @PreAuthorize(VIEW)
    public List<SessionRemittanceView> pendingSessions() {
        return remittances.pendingSessions();
    }

    @PostMapping("/session-remittances/{id}/receive")
    @PreAuthorize(SESSION)
    public SessionRemittanceView receiveSession(
            @PathVariable Long id, @RequestBody ReceiveSessionRemittanceRequest request) {
        return remittances.receiveSession(id, request);
    }

    @GetMapping("/remittances/preview")
    @PreAuthorize(VIEW)
    public RemittancePreviewView preview(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return remittances.preview(start, end);
    }

    @GetMapping("/remittances")
    @PreAuthorize(VIEW)
    public PageResponse<ManagerRemittanceView> list(Pageable pageable) {
        return remittances.list(pageable);
    }

    @PostMapping("/remittances")
    @PreAuthorize(SUBMIT)
    public ManagerRemittanceView submit(@RequestBody SubmitRemittanceRequest request) {
        return remittances.submit(request);
    }

    @PostMapping("/remittances/{id}/receive")
    @PreAuthorize(RECEIVE)
    public ManagerRemittanceView receive(@PathVariable Long id, @RequestBody ReceiveRemittanceRequest request) {
        return remittances.receive(id, request);
    }

    @PostMapping("/remittances/declared")
    @PreAuthorize(RECEIVE)
    public ManagerRemittanceView declareReceived(@RequestBody DeclareRemittanceRequest request) {
        return remittances.declareReceived(request);
    }
}
