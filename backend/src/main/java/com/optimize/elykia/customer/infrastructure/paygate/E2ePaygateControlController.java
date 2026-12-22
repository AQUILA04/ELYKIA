package com.optimize.elykia.customer.infrastructure.paygate;

import com.optimize.elykia.customer.application.CustomerAutomaticPaymentService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

@RestController
@Profile("e2e-system")
@RequestMapping("/api/e2e-control/paygate")
public class E2ePaygateControlController {

    private final E2ePaygateStubClient stubClient;
    private final CustomerAutomaticPaymentService automaticPaymentService;

    public E2ePaygateControlController(
            E2ePaygateStubClient stubClient,
            CustomerAutomaticPaymentService automaticPaymentService) {
        this.stubClient = stubClient;
        this.automaticPaymentService = automaticPaymentService;
    }

    @GetMapping("/payments")
    public List<E2ePaygateStubClient.StubPaymentRecord> listPayments() {
        return stubClient.listPayments();
    }

    @PostMapping("/payments/{paymentId}/status")
    public ResponseEntity<E2ePaygateStubClient.StubPaymentRecord> simulateStatus(
            @PathVariable String paymentId,
            @RequestBody SimulateStatusRequest request) {
        String status = request != null && request.status() != null ? request.status().trim().toUpperCase() : "SUCCESS";
        String operatorRef = request != null && request.operatorReference() != null
                ? request.operatorReference()
                : "E2E-OP-" + paymentId;
        Optional<E2ePaygateStubClient.StubPaymentRecord> updated =
                stubClient.updateStatus(paymentId, status, operatorRef);
        if (updated.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        E2ePaygateStubClient.StubPaymentRecord record = updated.get();
        boolean triggerCallback = request == null || request.triggerCallback() == null || request.triggerCallback();
        if (triggerCallback) {
            automaticPaymentService.applyCallback(
                    record.merchantReference(),
                    record.paymentId(),
                    record.status(),
                    record.operatorReference());
        }
        return ResponseEntity.ok(record);
    }

    @PostMapping("/clear")
    public ResponseEntity<Void> clear() {
        stubClient.clear();
        return ResponseEntity.noContent().build();
    }

    public record SimulateStatusRequest(String status, String operatorReference, Boolean triggerCallback) {
    }
}
