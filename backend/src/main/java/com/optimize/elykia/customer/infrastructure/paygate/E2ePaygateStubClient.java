package com.optimize.elykia.customer.infrastructure.paygate;

import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stub déterministe PayGate, exclusivement actif sous {@code @Profile("e2e-system")}.
 */
@Component
@Primary
@Profile("e2e-system")
public class E2ePaygateStubClient extends OptimizePaygateClient {

    private static final BigDecimal STUB_FEE_RATE = new BigDecimal("0.02");

    private final Map<String, StubPaymentRecord> payments = new ConcurrentHashMap<>();

    public E2ePaygateStubClient(ElykiaPaygateProperties properties) {
        super(properties);
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public PaygateQuote quote(String network, long amountDue) {
        long fee = BigDecimal.valueOf(amountDue)
                .multiply(STUB_FEE_RATE)
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        return new PaygateQuote(network, STUB_FEE_RATE, amountDue, fee, amountDue + fee);
    }

    @Override
    public PaygatePaymentView initiate(String merchantReference, String network, String phone, long amountDue, String description) {
        PaygateQuote q = quote(network, amountDue);
        String paymentId = "e2e-pg-" + UUID.randomUUID();
        StubPaymentRecord record = new StubPaymentRecord(
                paymentId,
                merchantReference,
                network,
                phone,
                amountDue,
                q.gatewayFee(),
                q.amountCharged(),
                "PENDING",
                null);
        payments.put(paymentId, record);
        return toView(record);
    }

    @Override
    public PaygatePaymentView status(String paymentId) {
        StubPaymentRecord record = payments.get(paymentId);
        return record != null ? toView(record) : null;
    }

    public List<StubPaymentRecord> listPayments() {
        return new ArrayList<>(payments.values());
    }

    public Optional<StubPaymentRecord> updateStatus(String paymentId, String status, String operatorReference) {
        return Optional.ofNullable(payments.computeIfPresent(paymentId, (id, cur) ->
                new StubPaymentRecord(
                        cur.paymentId(),
                        cur.merchantReference(),
                        cur.network(),
                        cur.phone(),
                        cur.amountDue(),
                        cur.gatewayFee(),
                        cur.amountCharged(),
                        status,
                        operatorReference != null ? operatorReference : cur.operatorReference())));
    }

    public void clear() {
        payments.clear();
    }

    private static PaygatePaymentView toView(StubPaymentRecord r) {
        return new PaygatePaymentView(
                r.paymentId(),
                r.merchantReference(),
                r.status(),
                r.network(),
                r.amountDue(),
                STUB_FEE_RATE,
                r.gatewayFee(),
                r.amountCharged(),
                "PROV-" + r.paymentId(),
                r.operatorReference());
    }

    public record StubPaymentRecord(
            String paymentId,
            String merchantReference,
            String network,
            String phone,
            long amountDue,
            long gatewayFee,
            long amountCharged,
            String status,
            String operatorReference) {
    }
}
