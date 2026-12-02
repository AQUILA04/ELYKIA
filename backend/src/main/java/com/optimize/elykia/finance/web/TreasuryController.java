package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.TreasuryLedgerService;
import com.optimize.elykia.finance.web.dto.CashCountRequest;
import com.optimize.elykia.finance.web.dto.CashCountView;
import com.optimize.elykia.finance.web.dto.OpenBankAccountRequest;
import com.optimize.elykia.finance.web.dto.TreasuryAccountView;
import com.optimize.elykia.finance.web.dto.TreasuryMovementView;
import com.optimize.elykia.finance.web.dto.TreasuryTransferRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v2/finance/treasury")
@CrossOrigin
public class TreasuryController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String MOVE = "hasAuthority('" + UserPermissionConstant.FINANCE_TREASURY_MOVE + "')";
    private static final String COUNT = "hasAuthority('" + UserPermissionConstant.FINANCE_CASH_COUNT + "')";

    private final TreasuryLedgerService treasury;

    public TreasuryController(TreasuryLedgerService treasury) {
        this.treasury = treasury;
    }

    @GetMapping("/accounts")
    @PreAuthorize(VIEW)
    public List<TreasuryAccountView> accounts() {
        return treasury.listAccounts();
    }

    @PostMapping("/accounts")
    @PreAuthorize(MOVE)
    public TreasuryAccountView openBank(@RequestBody OpenBankAccountRequest request) {
        return treasury.openBank(request);
    }

    @GetMapping("/movements")
    @PreAuthorize(VIEW)
    public PageResponse<TreasuryMovementView> movements(Pageable pageable) {
        return treasury.listMovements(pageable);
    }

    @PostMapping(value = "/transfers", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(MOVE)
    public TreasuryMovementView transfer(
            @RequestPart("request") TreasuryTransferRequest request,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return treasury.transfer(request, FinanceDocuments.read(file));
    }

    @GetMapping("/movements/{id}/slip")
    @PreAuthorize(VIEW)
    public ResponseEntity<byte[]> slip(@PathVariable Long id) {
        return FinanceDocuments.inline(treasury.openSlip(id));
    }

    @PostMapping("/counts")
    @PreAuthorize(COUNT)
    public CashCountView count(@RequestBody CashCountRequest request) {
        return treasury.count(request);
    }
}
