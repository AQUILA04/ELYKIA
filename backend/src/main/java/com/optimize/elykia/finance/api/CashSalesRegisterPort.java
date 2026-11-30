package com.optimize.elykia.finance.api;

import java.time.LocalDate;
import java.util.List;

/** Port d'enregistrement des ventes au comptant et de leurs annulations dans la caisse dédiée. */
public interface CashSalesRegisterPort {

    void recordCashSaleReceipt(Long saleId, String saleReference, double amount, Long clientId, String clientName,
                               String collector, String performedBy, LocalDate accountingDate, Long agencyId);

    void recordCashSaleReversal(Long saleId, String saleReference, double amount, Long clientId, String clientName,
                                String collector, String performedBy, LocalDate accountingDate, Long agencyId);

    /**
     * Enregistre les paiements d'une vente au comptoir. Seules les espèces alimentent le tiroir.
     * Renvoie l'identifiant de la session utilisée.
     */
    Long recordPosPayments(Long saleId, String saleReference, Long clientId, String clientName, String collector,
                           LocalDate accountingDate, Long agencyId, List<CashRegisterPaymentLine> payments,
                           double discountAmount);

    /** Retire du tiroir la part espèces déjà encaissée pour cette vente. */
    void reversePosPayments(Long saleId, String saleReference, Long clientId, String clientName, String collector,
                            LocalDate accountingDate, Long agencyId, double discountAmount);

    boolean hasPosPayments(Long saleId);

    record CashRegisterPaymentLine(String mode, double amount, String externalReference) {
    }
}
