package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.api.CommercialCashLedgerCommand;
import com.optimize.elykia.finance.api.CommercialCashLedgerPort;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.domain.CommercialCashEntry;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
public class CommercialCashLedgerService implements CommercialCashLedgerPort {

    private final CommercialCashEntryRepository entries;
    private final CommercialCashDayRepository days;
    private final FinanceDayService financeDays;

    public CommercialCashLedgerService(
            CommercialCashEntryRepository entries,
            CommercialCashDayRepository days,
            FinanceDayService financeDays) {
        this.entries = entries;
        this.days = days;
        this.financeDays = financeDays;
    }

    @Override
    @Transactional
    public void record(CommercialCashLedgerCommand command) {
        if (command == null || command.signedAmount() == null) {
            return;
        }
        BigDecimal amount = command.signedAmount().setScale(2, RoundingMode.HALF_UP);
        if (amount.signum() == 0) {
            return;
        }
        if (command.agencyId() == null
                || !StringUtils.hasText(command.commercialUsername())
                || command.businessDate() == null
                || command.category() == null
                || !StringUtils.hasText(command.sourceType())
                || !StringUtils.hasText(command.sourceId())
                || !StringUtils.hasText(command.idempotencyKey())) {
            throw new CustomValidationException("L'encaissement terrain est incomplet.");
        }
        if (entries.existsByIdempotencyKey(command.idempotencyKey())) {
            return;
        }
        financeDays.ensureWritable(command.agencyId(), command.businessDate());

        CommercialCashEntry entry = new CommercialCashEntry();
        entry.setAgencyId(command.agencyId());
        entry.setCommercialUsername(command.commercialUsername().trim());
        entry.setBusinessDate(command.businessDate());
        entry.setCategory(command.category());
        entry.setAmount(amount);
        entry.setSourceType(command.sourceType());
        entry.setSourceId(truncate(command.sourceId(), 120));
        entry.setIdempotencyKey(truncate(command.idempotencyKey(), 160));
        entry.setRecordedBy(truncate(command.recordedBy(), 120));
        entry.setCreatedAt(LocalDateTime.now());
        entries.saveAndFlush(entry);
        refreshDay(entry);
    }

    private void refreshDay(CommercialCashEntry entry) {
        BigDecimal due = entries.sumAmount(entry.getCommercialUsername(), entry.getBusinessDate());
        if (due == null) {
            due = BigDecimal.ZERO;
        }
        due = due.setScale(2, RoundingMode.HALF_UP);
        CommercialCashDay day = days.findByCommercialUsernameAndBusinessDate(
                entry.getCommercialUsername(), entry.getBusinessDate()).orElseGet(CommercialCashDay::new);
        if (day.getId() == null) {
            day.setAgencyId(entry.getAgencyId());
            day.setCommercialUsername(entry.getCommercialUsername());
            day.setBusinessDate(entry.getBusinessDate());
            day.setState(CommercialCashDayState.OPEN);
            day.setAmountDeposited(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));
        }
        day.setAmountDue(due);
        BigDecimal deposited = day.getAmountDeposited() == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY)
                : day.getAmountDeposited();
        day.setGapAmount(due.subtract(deposited).setScale(2, RoundingMode.HALF_UP));
        if (day.getState() == null) {
            day.setState(CommercialCashDayState.OPEN);
        }
        days.save(day);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
