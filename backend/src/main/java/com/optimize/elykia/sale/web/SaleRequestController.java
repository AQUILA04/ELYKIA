package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.application.SaleRequestService;
import com.optimize.elykia.sale.application.SaleSyncFailureService;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import com.optimize.elykia.sale.domain.SaleSyncDisputeStatus;
import com.optimize.elykia.sale.web.dto.SaleCustomerReturnBody;
import com.optimize.elykia.sale.web.dto.SaleDecisionBody;
import com.optimize.elykia.sale.web.dto.SaleDiscountBody;
import com.optimize.elykia.sale.web.dto.SaleReasonBody;
import com.optimize.elykia.sale.web.dto.SaleRequestView;
import com.optimize.elykia.sale.web.dto.SaleSyncDisputeBody;
import com.optimize.elykia.sale.web.dto.SaleSyncDisputeView;
import com.optimize.elykia.sale.web.dto.SaleSyncFailureView;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.http.HttpStatus;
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

import java.util.List;

@RestController
@RequestMapping("/api/v2/sales")
@CrossOrigin
public class SaleRequestController {

    private static final String READ = "hasAuthority('" + UserPermissionConstant.CONSULT_CREDIT + "')";
    private static final String ASK = "hasAnyAuthority('" + UserPermissionConstant.CONSULT_CREDIT + "','"
            + UserPermissionConstant.CASH_REGISTER_SALE + "','" + UserPermissionConstant.SALE_CANCEL_REQUEST + "')";

    private final SaleRequestService service;
    private final SaleSyncFailureService failures;

    public SaleRequestController(SaleRequestService service, SaleSyncFailureService failures) {
        this.service = service;
        this.failures = failures;
    }

    @GetMapping("/inbox/discount-requests")
    @PreAuthorize(READ)
    public List<SaleRequestView> discounts(@RequestParam(required = false) SaleRequestStatus status) {
        return service.listDiscounts(status);
    }

    @PostMapping("/{id}/discount-requests")
    @PreAuthorize(ASK)
    public ResponseEntity<SaleRequestView> requestDiscount(@PathVariable Long id, @RequestBody SaleDiscountBody body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.requestDiscount(id, body));
    }

    @PostMapping("/{id}/discount-requests/{requestId}/decision")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.SALE_DISCOUNT_APPROVE + "')")
    public SaleRequestView decideDiscount(@PathVariable Long id, @PathVariable Long requestId, @RequestBody SaleDecisionBody body) {
        return service.decideDiscount(id, requestId, body);
    }

    @GetMapping("/inbox/cancel-requests")
    @PreAuthorize(READ)
    public List<SaleRequestView> cancellations(@RequestParam(required = false) SaleRequestStatus status) {
        return service.listCancellations(status);
    }

    @PostMapping("/{id}/cancel-requests")
    @PreAuthorize(ASK)
    public ResponseEntity<SaleRequestView> requestCancellation(@PathVariable Long id, @RequestBody SaleReasonBody body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.requestCancellation(id, body == null ? null : body.reason()));
    }

    @PostMapping("/{id}/cancel-requests/{requestId}/decision")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.SALE_CANCEL_APPROVE + "')")
    public SaleRequestView decideCancellation(@PathVariable Long id, @PathVariable Long requestId, @RequestBody SaleDecisionBody body) {
        return service.decideCancellation(id, requestId, body);
    }

    @GetMapping("/inbox/customer-returns")
    @PreAuthorize(READ)
    public List<SaleRequestView> returns(@RequestParam(required = false) SaleRequestStatus status) {
        return service.listReturns(status);
    }

    @PostMapping("/{id}/customer-returns")
    @PreAuthorize(ASK)
    public ResponseEntity<SaleRequestView> requestReturn(@PathVariable Long id, @RequestBody SaleCustomerReturnBody body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.requestReturn(id, body));
    }

    @PostMapping("/{id}/customer-returns/{requestId}/decision")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.SALE_CANCEL_APPROVE + "')")
    public SaleRequestView decideReturn(@PathVariable Long id, @PathVariable Long requestId, @RequestBody SaleDecisionBody body) {
        return service.decideReturn(id, requestId, body);
    }

    @GetMapping("/sync-failures")
    @PreAuthorize(READ)
    public PageResponse<SaleSyncFailureView> failures(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return failures.list(page, size);
    }

    /** @deprecated Le litige n'est plus une décision. L'historique est {@code /sync-failures}. La table reste jusqu'à la migration de production. */
    @Deprecated(since = "2.25.0", forRemoval = true)
    @GetMapping("/sync-disputes")
    @PreAuthorize(READ)
    public List<SaleSyncDisputeView> disputes(@RequestParam(required = false) SaleSyncDisputeStatus status) {
        return service.listDisputes(status);
    }

    /** @deprecated Aucune personne n'accepte ni ne refuse un échec de synchronisation. */
    @Deprecated(since = "2.25.0", forRemoval = true)
    @PostMapping("/sync-disputes")
    @PreAuthorize(ASK)
    public ResponseEntity<SaleSyncDisputeView> openDispute(@RequestBody SaleSyncDisputeBody body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.openDispute(body));
    }

    /** @deprecated Aucune personne n'accepte ni ne refuse un échec de synchronisation. */
    @Deprecated(since = "2.25.0", forRemoval = true)
    @PostMapping("/sync-disputes/{disputeId}/decision")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.SALE_SYNC_DISPUTE + "')")
    public SaleSyncDisputeView decideDispute(@PathVariable Long disputeId, @RequestBody SaleDecisionBody body) {
        return service.decideDispute(disputeId, body == null ? null : body.decision(), body == null ? null : body.note());
    }
}
