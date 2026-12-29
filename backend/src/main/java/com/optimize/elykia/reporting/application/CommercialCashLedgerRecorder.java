package com.optimize.elykia.reporting.application;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.client.event.AccountCreatedEvent;
import com.optimize.elykia.customer.api.AdhesionCashEvent;
import com.optimize.elykia.finance.api.CommercialCashLedgerCommand;
import com.optimize.elykia.finance.api.CommercialCashLedgerPort;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import com.optimize.elykia.sale.event.CreditCollectionCancelledEvent;
import com.optimize.elykia.sale.event.CreditCollectionEvent;
import com.optimize.elykia.sale.event.CreditStartedEvent;
import com.optimize.elykia.tontine.event.TontineCollectionCancelledEvent;
import com.optimize.elykia.tontine.event.TontineCollectionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Écrit le registre « à verser » dans la transaction qui publie l'événement
 * (écoute synchrone, sans transaction séparée ni après commit).
 * Le recouvrement d'un chef de recouvrement passe déjà par {@link CreditCollectionEvent} :
 * il n'est pas enregistré une seconde fois.
 * Une vente de caisse ne publie pas ces événements et n'entre pas dans le registre.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CommercialCashLedgerRecorder {

    private final CommercialCashLedgerPort ledger;

    @EventListener
    @Transactional
    public void onCreditAdvance(CreditStartedEvent event) {
        double advance = event.getAdvance() == null ? 0.0 : event.getAdvance();
        if (advance == 0.0) {
            return;
        }
        record(event.getCollector(), LocalDate.now(), CommercialCashCategory.CREDIT, advance,
                "CREDIT_ADVANCE", event.getReference(), "credit-advance:" + event.getReference());
    }

    @EventListener
    @Transactional
    public void onAccountCreated(AccountCreatedEvent event) {
        double balance = event.getInitialBalance() == null ? 0.0 : event.getInitialBalance();
        record(event.getCollector(), LocalDate.now(), CommercialCashCategory.ADHESION, balance,
                "NEW_ACCOUNT", event.getAccountNumber(), "new-account:" + event.getAccountNumber());
    }

    @EventListener
    @Transactional
    public void onCreditCollection(CreditCollectionEvent event) {
        double generated = event.getReliquatGeneratedAmount() == null ? 0.0 : event.getReliquatGeneratedAmount();
        double used = event.getReliquatUsedAmount() == null ? 0.0 : event.getReliquatUsedAmount();
        double cash = (event.getAmount() == null ? 0.0 : event.getAmount()) + generated - used;
        String sourceId = firstText(event.getRecoveryReference(), event.getCreditReference());
        record(event.getCollector(), LocalDate.now(), CommercialCashCategory.CREDIT, cash,
                "CREDIT_COLLECTION", sourceId, "credit-collection:" + sourceId);
    }

    @EventListener
    @Transactional
    public void onCreditCollectionCancelled(CreditCollectionCancelledEvent event) {
        double generated = event.getReliquatGeneratedAmount() == null ? 0.0 : event.getReliquatGeneratedAmount();
        double used = event.getReliquatUsedAmount() == null ? 0.0 : event.getReliquatUsedAmount();
        double cash = (event.getAmount() == null ? 0.0 : event.getAmount()) + generated - used;
        String sourceId = firstText(event.getRecoveryReference(), event.getCreditReference());
        if (!ledger.exists("credit-collection:" + sourceId)) {
            return;
        }
        record(event.getCollector(), event.getOperationDate(), CommercialCashCategory.CREDIT, -cash,
                "CREDIT_COLLECTION_CANCEL", sourceId, "credit-collection-cancel:" + sourceId);
    }

    @EventListener
    @Transactional
    public void onTontineCollection(TontineCollectionEvent event) {
        double amount = event.getAmount() == null ? 0.0 : event.getAmount();
        String sourceId = event.getCollectionId() != null
                ? String.valueOf(event.getCollectionId())
                : firstText(event.getCollectionReference(), UUID.randomUUID().toString());
        LocalDate ledgerDate = event.getReceivedOn() != null ? event.getReceivedOn() : event.getOperationDate();
        record(event.getCollector(), ledgerDate, CommercialCashCategory.TONTINE, amount,
                "TONTINE_COLLECTION", sourceId, "tontine-collection:" + sourceId);
    }

    @EventListener
    @Transactional
    public void onTontineCollectionCancelled(TontineCollectionCancelledEvent event) {
        double amount = event.getAmount() == null ? 0.0 : event.getAmount();
        String sourceId = event.getCollectionId() != null
                ? String.valueOf(event.getCollectionId())
                : firstText(event.getReference(), UUID.randomUUID().toString());
        LocalDate ledgerDate = event.getReceivedOn() != null ? event.getReceivedOn() : event.getOperationDate();
        record(event.getCollector(), ledgerDate, CommercialCashCategory.TONTINE, -amount,
                "TONTINE_COLLECTION_CANCEL", sourceId, "tontine-collection-cancel:" + sourceId);
    }

    @EventListener
    @Transactional
    public void onTontineMembershipFee(com.optimize.elykia.tontine.event.TontineMembershipFeeCashEvent event) {
        double amount = event.getAmount() == null ? 0.0 : event.getAmount().doubleValue();
        if (event.isReversal()) {
            amount = -amount;
        }
        String sourceId = event.getPaymentId() != null ? String.valueOf(event.getPaymentId()) : "missing";
        String key = event.isReversal()
                ? "tontine-membership-fee-refund:" + sourceId
                : "tontine-membership-fee:" + sourceId;
        record(event.getCollector(), event.getBusinessDate(), CommercialCashCategory.TONTINE_MEMBERSHIP_FEE, amount,
                event.isReversal() ? "TONTINE_MEMBERSHIP_FEE_REFUND" : "TONTINE_MEMBERSHIP_FEE",
                sourceId, key);
    }

    @EventListener
    @Transactional
    public void onAdhesion(AdhesionCashEvent event) {
        if (event.getOperationType() == null) {
            return;
        }
        String sourceId = StringUtils.hasText(event.getReference())
                ? event.getReference().trim()
                : UUID.randomUUID().toString();
        record(event.getCollector(), LocalDate.now(), CommercialCashCategory.ADHESION, event.getAmount(),
                event.getOperationType().name(), sourceId, "adhesion:" + sourceId);
    }

    private void record(String commercial, LocalDate date, CommercialCashCategory category, double amount,
            String sourceType, String sourceId, String idempotencyKey) {
        if (!StringUtils.hasText(commercial) || amount == 0.0) {
            return;
        }
        // L'agence peut manquer (appel hors requête) : le registre la retrouve par le commercial, sinon il refuse.
        Long agencyId = AgencyContext.getCurrentAgencyId();
        LocalDate businessDate = date == null ? LocalDate.now() : date;
        ledger.record(new CommercialCashLedgerCommand(
                agencyId,
                commercial.trim(),
                businessDate,
                category,
                BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP),
                sourceType,
                sourceId == null ? idempotencyKey : sourceId,
                idempotencyKey,
                commercial.trim()));
    }

    private static String firstText(String preferred, String fallback) {
        if (StringUtils.hasText(preferred)) {
            return preferred.trim();
        }
        if (StringUtils.hasText(fallback)) {
            return fallback.trim();
        }
        return digest("missing");
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(String.valueOf(value).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 32);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
