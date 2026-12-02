package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FinanceDepositReceiptService;
import com.optimize.elykia.finance.application.FinanceDepositService;
import com.optimize.elykia.finance.web.dto.CancelDepositRequest;
import com.optimize.elykia.finance.web.dto.DepositPreviewView;
import com.optimize.elykia.finance.web.dto.DepositVerificationView;
import com.optimize.elykia.finance.web.dto.FinanceDepositDetailView;
import com.optimize.elykia.finance.web.dto.FinanceDepositView;
import com.optimize.elykia.finance.web.dto.OpenCommercialView;
import com.optimize.elykia.finance.web.dto.ReceiveDepositRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.data.domain.Pageable;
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
@RequestMapping("/api/v2/finance/deposits")
@CrossOrigin
public class FinanceDepositController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String RECEIVE = "hasAuthority('" + UserPermissionConstant.FINANCE_DEPOSIT_RECEIVE + "')";
    private static final String CANCEL = "hasAnyAuthority('"
            + UserPermissionConstant.FINANCE_DEPOSIT_CANCEL + "','"
            + UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_EXTENDED + "','"
            + UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_UNLIMITED + "')";

    private final FinanceDepositService deposits;
    private final FinanceDepositReceiptService receipts;

    public FinanceDepositController(FinanceDepositService deposits, FinanceDepositReceiptService receipts) {
        this.deposits = deposits;
        this.receipts = receipts;
    }

    @GetMapping("/open-commercials")
    @PreAuthorize(RECEIVE)
    public List<OpenCommercialView> openCommercials() {
        return deposits.openCommercials();
    }

    @PostMapping("/preview")
    @PreAuthorize(RECEIVE)
    public DepositPreviewView preview(@RequestBody ReceiveDepositRequest request) {
        return deposits.preview(request);
    }

    @PostMapping
    @PreAuthorize(RECEIVE)
    public FinanceDepositDetailView receive(@RequestBody ReceiveDepositRequest request) {
        return deposits.receive(request);
    }

    @GetMapping
    @PreAuthorize(VIEW)
    public PageResponse<FinanceDepositView> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Pageable pageable) {
        return deposits.list(date, pageable);
    }

    @GetMapping("/verify")
    @PreAuthorize(VIEW)
    public DepositVerificationView verify(@RequestParam String code) {
        return deposits.verify(code);
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEW)
    public FinanceDepositDetailView detail(@PathVariable Long id) {
        return deposits.detail(id);
    }

    @GetMapping(value = "/{id}/receipt.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize(VIEW)
    public ResponseEntity<byte[]> receipt(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"recu-versement.pdf\"")
                .body(receipts.pdf(id));
    }

    @PostMapping("/{id}/cancellations")
    @PreAuthorize(CANCEL)
    public FinanceDepositDetailView cancel(@PathVariable Long id, @RequestBody CancelDepositRequest request) {
        return deposits.cancel(id, request);
    }
}
