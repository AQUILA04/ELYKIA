package com.optimize.elykia.customer.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.customer.infrastructure.paygate.OptimizePaygateClient;
import com.optimize.elykia.customer.infrastructure.paygate.OptimizePaygateClient.PaygatePaymentView;
import com.optimize.elykia.customer.web.dto.CustomerAutomaticPaymentDto;
import com.optimize.elykia.tontine.application.TontineMembershipFeeService;
import com.optimize.elykia.tontine.domain.TontineMembershipFeePayment;
import com.optimize.elykia.tontine.domain.TontineMembershipFeeStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class CustomerMembershipFeePaymentService {

    public static final String PURPOSE = "TONTINE_MEMBERSHIP_FEE";

    private final CustomerAutomaticPaymentService automaticPaymentService;
    private final CustomerContextService contextService;
    private final CustomerOnboardingService customerOnboardingService;
    private final OptimizePaygateClient paygateClient;
    private final TontineMembershipFeeService feeService;
    private final WithdrawalFeeBracketService withdrawalFeeBracketService;

    public CustomerMembershipFeePaymentService(
            CustomerAutomaticPaymentService automaticPaymentService,
            CustomerContextService contextService,
            CustomerOnboardingService customerOnboardingService,
            OptimizePaygateClient paygateClient,
            TontineMembershipFeeService feeService,
            WithdrawalFeeBracketService withdrawalFeeBracketService) {
        this.automaticPaymentService = automaticPaymentService;
        this.contextService = contextService;
        this.customerOnboardingService = customerOnboardingService;
        this.paygateClient = paygateClient;
        this.feeService = feeService;
        this.withdrawalFeeBracketService = withdrawalFeeBracketService;
    }

    @Transactional
    public TontineMembershipFeePayment declare(Long requestId, String phone, String reference) {
        automaticPaymentService.assertManualAllowed();
        Client client = activeClient();
        return feeService.declareManual(requestId, client.getId(), phone, reference);
    }

    @Transactional
    public CustomerAutomaticPaymentDto start(Long requestId, String network, String phone) {
        Client client = activeClient();
        TontineMembershipFeePayment payment = feeService.startAutomatic(requestId, client.getId(), network, phone);
        if (payment.getStatus() == TontineMembershipFeeStatus.COLLECTED) {
            return toDto(payment);
        }
        if (payment.getStatus() == TontineMembershipFeeStatus.IN_PROGRESS
                && StringUtils.hasText(payment.getPaygatePaymentId())) {
            return refresh(payment.getId());
        }
        long installment = payment.getAmount().longValue();
        String normalized = WithdrawalFeeBracketService.normalizeNetwork(network);
        withdrawalFeeBracketService.feeFor(normalized, installment)
                .orElseThrow(() -> new CustomValidationException(
                        "Aucun frais de retrait n'est configuré pour ce montant sur le réseau choisi."));
        if (!paygateClient.isEnabled()) {
            throw new CustomValidationException("Le paiement automatique n'est pas disponible.");
        }
        String normalizedPhone = CustomerAutomaticPaymentService.normalizePhone(phone);
        try {
            PaygatePaymentView view = paygateClient.initiate(
                    payment.getMerchantReference(),
                    normalized,
                    normalizedPhone,
                    installment,
                    "Droit d'entrée tontine");
            feeService.attachPaygate(payment.getId(), view.paymentId());
            applyStatus(payment.getId(), view.status(), view.operatorReference());
            return toDto(feeService.requirePayment(payment.getId()));
        } catch (RuntimeException ex) {
            feeService.applyGatewayFailure(payment.getId());
            throw ex;
        }
    }

    @Transactional
    public CustomerAutomaticPaymentDto refresh(Long paymentId) {
        Client client = activeClient();
        TontineMembershipFeePayment payment = feeService.requirePayment(paymentId);
        if (!client.getId().equals(payment.getClientId())) {
            throw new CustomValidationException("Accès non autorisé à ce paiement.");
        }
        if (payment.getStatus() == TontineMembershipFeeStatus.IN_PROGRESS
                && StringUtils.hasText(payment.getPaygatePaymentId())) {
            PaygatePaymentView view = paygateClient.status(payment.getPaygatePaymentId());
            if (view != null) {
                applyStatus(payment.getId(), view.status(), view.operatorReference());
            }
        }
        return toDto(feeService.requirePayment(paymentId));
    }

    @Transactional
    public void applyCallback(String merchantReference, String paymentId, String status, String operatorReference) {
        if (!StringUtils.hasText(merchantReference) || !merchantReference.startsWith("TONTINE-FEE-")) {
            return;
        }
        Long id = Long.parseLong(merchantReference.substring("TONTINE-FEE-".length()));
        TontineMembershipFeePayment payment = feeService.requirePayment(id);
        if (!paymentIdEquals(payment, paymentId)) {
            return;
        }
        applyStatus(id, status, operatorReference);
    }

    @Transactional
    public void reconcile(TontineMembershipFeePayment payment) {
        if (payment == null || payment.getStatus() != TontineMembershipFeeStatus.IN_PROGRESS
                || !StringUtils.hasText(payment.getPaygatePaymentId())) {
            return;
        }
        PaygatePaymentView view = paygateClient.status(payment.getPaygatePaymentId());
        if (view != null) {
            applyStatus(payment.getId(), view.status(), view.operatorReference());
        }
    }

    private void applyStatus(Long paymentId, String status, String operatorReference) {
        if ("SUCCESS".equalsIgnoreCase(status)) {
            feeService.applyGatewaySuccess(paymentId, operatorReference);
            return;
        }
        if ("FAILED".equalsIgnoreCase(status)) {
            feeService.applyGatewayFailure(paymentId);
        }
    }

    private static boolean paymentIdEquals(TontineMembershipFeePayment payment, String paymentId) {
        return StringUtils.hasText(paymentId) && paymentId.equals(payment.getPaygatePaymentId());
    }

    private Client activeClient() {
        Client client = contextService.requireClient(contextService.currentUsername());
        customerOnboardingService.assertPortalFeatureAllowed(client);
        return client;
    }

    private static CustomerAutomaticPaymentDto toDto(TontineMembershipFeePayment payment) {
        String status = switch (payment.getStatus()) {
            case COLLECTED, REFUND_DUE, REFUNDED, MANUAL_SETTLED -> "VALIDE";
            case FAILED -> "ECHEC";
            default -> "EN_COURS";
        };
        return CustomerAutomaticPaymentDto.builder()
                .submissionId(payment.getId())
                .purpose(PURPOSE)
                .status(status)
                .network(payment.getNetwork())
                .installmentAmount(payment.getAmount() == null ? null : payment.getAmount().longValue())
                .message(payment.getStatus() == TontineMembershipFeeStatus.COLLECTED
                        ? "Le droit d'entrée est encaissé."
                        : payment.getStatus() == TontineMembershipFeeStatus.REFUND_DUE
                        ? "Le droit d'entrée a été reçu. L'agence doit le régulariser."
                        : "Confirmez le paiement sur votre téléphone.")
                .build();
    }
}
