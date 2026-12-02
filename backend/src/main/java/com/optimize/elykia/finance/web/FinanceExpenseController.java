package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FinanceExpenseService;
import com.optimize.elykia.finance.web.dto.ExpenseTypeSettingsRequest;
import com.optimize.elykia.finance.web.dto.ExpenseTypeView;
import com.optimize.elykia.finance.web.dto.PaidExpenseView;
import com.optimize.elykia.finance.web.dto.PayExpenseRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/finance")
@CrossOrigin
public class FinanceExpenseController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String PAY = "hasAuthority('" + UserPermissionConstant.FINANCE_EXPENSE_PAY + "')";
    private static final String SETTINGS = "hasAuthority('" + UserPermissionConstant.FINANCE_SETTINGS + "')";

    private final FinanceExpenseService expenses;

    public FinanceExpenseController(FinanceExpenseService expenses) {
        this.expenses = expenses;
    }

    @GetMapping("/expense-types")
    @PreAuthorize(VIEW)
    public List<ExpenseTypeView> types() {
        return expenses.types();
    }

    @PutMapping("/expense-types/{id}")
    @PreAuthorize(SETTINGS)
    public ExpenseTypeView updateType(@PathVariable Long id, @RequestBody ExpenseTypeSettingsRequest request) {
        return expenses.updateType(id, request);
    }

    @GetMapping("/expenses")
    @PreAuthorize(VIEW)
    public PageResponse<PaidExpenseView> list(Pageable pageable) {
        return expenses.list(pageable);
    }

    @PostMapping(value = "/expenses", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(PAY)
    public PaidExpenseView pay(
            @RequestPart("request") PayExpenseRequest request,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return expenses.pay(request, FinanceDocuments.read(file));
    }

    @GetMapping("/expenses/{id}/receipt")
    @PreAuthorize(VIEW)
    public ResponseEntity<byte[]> receipt(@PathVariable Long id) {
        return FinanceDocuments.inline(expenses.openReceipt(id));
    }

    @PostMapping("/expenses/{id}/cancellations")
    @PreAuthorize(PAY)
    public PaidExpenseView cancel(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return expenses.cancel(id, body == null ? null : body.get("reason"));
    }
}
