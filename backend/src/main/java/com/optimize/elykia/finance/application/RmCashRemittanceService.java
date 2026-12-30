package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.api.RmCashRemittanceCommand;
import com.optimize.elykia.finance.api.RmCashRemittancePort;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.FinanceAuthenticityCodes;
import com.optimize.elykia.finance.domain.FinanceDeposit;
import com.optimize.elykia.finance.domain.FinanceDepositAllocation;
import com.optimize.elykia.finance.domain.FinanceDepositPayment;
import com.optimize.elykia.finance.domain.FinanceDepositStatus;
import com.optimize.elykia.finance.domain.FinancePaymentMode;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositAllocationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * La validation caisse d'une remise RM entre au guichet une seule fois, puis solde
 * le « à verser » de chaque commercial concerné par un versement reçu.
 */
@Service
public class RmCashRemittanceService implements RmCashRemittancePort {

    private final TreasuryLedgerService treasury;
    private final FinanceDepositRepository deposits;
    private final FinanceDepositAllocationRepository allocations;
    private final CommercialCashDayRepository days;
    private final CommercialCashEntryRepository entries;
    private final FiscalDocumentNumbers documentNumbers;
    private final FinanceDayService financeDays;
    private final Clock clock;

    public RmCashRemittanceService(
            TreasuryLedgerService treasury,
            FinanceDepositRepository deposits,
            FinanceDepositAllocationRepository allocations,
            CommercialCashDayRepository days,
            CommercialCashEntryRepository entries,
            FiscalDocumentNumbers documentNumbers,
            FinanceDayService financeDays,
            Clock clock) {
        this.treasury = treasury;
        this.deposits = deposits;
        this.allocations = allocations;
        this.days = days;
        this.entries = entries;
        this.documentNumbers = documentNumbers;
        this.financeDays = financeDays;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void receive(RmCashRemittanceCommand command) {
        if (command == null || command.remittanceId() == null || command.agencyId() == null) {
            throw new CustomValidationException("La remise RM est incomplète pour la caisse.");
        }
        BigDecimal received = scale(command.receivedAmount());
        if (received.signum() <= 0) {
            throw new CustomValidationException("Le montant reçu en caisse doit être strictement positif.");
        }
        LocalDate bookingDate = financeDays.firstOpenDate(
                command.agencyId(),
                command.businessDate() != null ? command.businessDate() : LocalDate.now(clock));
        treasury.ensureDefaults(command.agencyId());
        Long guichet = treasury.accountId(command.agencyId(), TreasuryAccountKind.GUICHET);
        TreasuryMovement movement = treasury.post(
                command.agencyId(),
                null,
                guichet,
                received,
                TreasuryMovementNature.RM_CASH_REMITTANCE,
                "RM_REMITTANCE",
                String.valueOf(command.remittanceId()),
                bookingDate,
                command.remittanceReference(),
                "Remise Chef de recouvrement",
                command.receivedBy());

        Map<String, FinanceDeposit> byCommercial = new LinkedHashMap<>();
        if (command.commercialShares() != null) {
            for (RmCashRemittanceCommand.CommercialShare share : command.commercialShares()) {
                if (share == null || !StringUtils.hasText(share.commercialUsername()) || share.amount() == null) {
                    continue;
                }
                BigDecimal amount = scale(share.amount());
                if (amount.signum() <= 0) {
                    continue;
                }
                String commercial = share.commercialUsername().trim();
                String existingKey = "rm-remittance:" + command.remittanceId() + ":" + commercial;
                if (deposits.findByIdempotencyKey(existingKey).isPresent() && !byCommercial.containsKey(commercial)) {
                    continue;
                }
                LocalDate operationDate = share.operationDate() != null ? share.operationDate() : bookingDate;
                FinanceDeposit deposit = byCommercial.computeIfAbsent(commercial, key ->
                        openDeposit(command, key, bookingDate, movement));
                FinanceDepositAllocation allocation = new FinanceDepositAllocation();
                allocation.setDeposit(deposit);
                allocation.setCommercialUsername(commercial);
                allocation.setBusinessDate(operationDate);
                allocation.setCategory(CommercialCashCategory.CREDIT);
                allocation.setAmount(amount);
                deposit.getAllocations().add(allocation);
                deposit.setAmount(scale(deposit.getAmount()).add(amount));
            }
        }
        for (FinanceDeposit deposit : byCommercial.values()) {
            if (deposit.getPayments().isEmpty()) {
                FinanceDepositPayment payment = new FinanceDepositPayment();
                payment.setDeposit(deposit);
                payment.setMode(FinancePaymentMode.CASH);
                payment.setAmount(deposit.getAmount());
                deposit.getPayments().add(payment);
            } else {
                deposit.getPayments().get(0).setAmount(deposit.getAmount());
            }
            deposits.saveAndFlush(deposit);
            deposit.getAllocations().stream()
                    .map(FinanceDepositAllocation::getBusinessDate)
                    .distinct()
                    .forEach(date -> refreshDay(deposit.getCommercialUsername(), date));
        }
    }

    private FinanceDeposit openDeposit(
            RmCashRemittanceCommand command,
            String commercial,
            LocalDate bookingDate,
            TreasuryMovement movement) {
        String key = "rm-remittance:" + command.remittanceId() + ":" + commercial;
        return deposits.findByIdempotencyKey(key).orElseGet(() -> {
            FinanceDeposit deposit = new FinanceDeposit();
            deposit.setAgencyId(command.agencyId());
            deposit.setCommercialUsername(commercial);
            deposit.setAmount(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));
            deposit.setSurplusAmount(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));
            deposit.setStatus(FinanceDepositStatus.RECEIVED);
            deposit.setReceivedBy(command.receivedBy());
            deposit.setBusinessDate(bookingDate);
            deposit.setReceivedAt(LocalDateTime.now(clock));
            deposit.setIdempotencyKey(key);
            deposit.setAuthenticityCode(newAuthenticityCode());
            if (movement != null) {
                deposit.setTreasuryMovementId(movement.getId());
            }
            deposits.saveAndFlush(deposit);
            deposit.setReceiptNumber(documentNumbers.next("VER", command.agencyId(), bookingDate, 6)
                    .orElseGet(() -> String.format("VRS-%08d", deposit.getId())));
            return deposit;
        });
    }

    private void refreshDay(String commercial, LocalDate date) {
        CommercialCashDay day = days.findByCommercialUsernameAndBusinessDate(commercial, date).orElse(null);
        if (day == null) {
            return;
        }
        BigDecimal due = entries.sumAmount(commercial, date);
        BigDecimal deposited = allocations.sumAmount(commercial, date, FinanceDepositStatus.RECEIVED);
        CommercialCashDayBalances.apply(day, due, deposited);
        days.save(day);
    }

    private String newAuthenticityCode() {
        for (int attempt = 0; attempt < 5; attempt++) {
            String code = FinanceAuthenticityCodes.generate();
            if (!deposits.existsByAuthenticityCode(code)) {
                return code;
            }
        }
        throw new CustomValidationException("Le reçu n'a pas pu recevoir son code. Recommencez.");
    }

    private static BigDecimal scale(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
