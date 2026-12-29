package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.repository.UserAccountRepository;
import com.optimize.elykia.finance.api.CommercialCashLedgerCommand;
import com.optimize.elykia.finance.api.CommercialCashLedgerPort;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.domain.CommercialCashEntry;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CommercialCashLedgerService implements CommercialCashLedgerPort {

    private final CommercialCashEntryRepository entries;
    private final CommercialCashDayRepository days;
    private final FinanceDayService financeDays;
    private final AgencyRepository agencyRepository;
    private final UserAccountRepository userAccounts;

    public CommercialCashLedgerService(
            CommercialCashEntryRepository entries,
            CommercialCashDayRepository days,
            FinanceDayService financeDays,
            AgencyRepository agencyRepository,
            UserAccountRepository userAccounts) {
        this.entries = entries;
        this.days = days;
        this.financeDays = financeDays;
        this.agencyRepository = agencyRepository;
        this.userAccounts = userAccounts;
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
        Long agencyId = command.agencyId() != null ? command.agencyId() : agencyOf(command.commercialUsername());
        if (agencyId == null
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
        LocalDate bookingDate = financeDays.firstOpenDate(agencyId, command.businessDate());
        financeDays.ensureWritable(agencyId, bookingDate);

        CommercialCashEntry entry = new CommercialCashEntry();
        if (!bookingDate.equals(command.businessDate())) {
            entry.setOriginalBusinessDate(command.businessDate());
        }
        entry.setAgencyId(agencyId);
        entry.setCommercialUsername(command.commercialUsername().trim());
        entry.setBusinessDate(bookingDate);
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

    @Override
    @Transactional(readOnly = true)
    public boolean exists(String idempotencyKey) {
        return StringUtils.hasText(idempotencyKey) && entries.existsByIdempotencyKey(idempotencyKey.trim());
    }

    /**
     * Agence d'un encaissement reçu hors requête d'un profil terrain : celle de la dernière journée du commercial,
     * sinon l'agence courante de son compte, sinon l'agence unique de l'installation. Avec plusieurs agences
     * et aucun indice, l'encaissement est refusé plutôt que perdu.
     */
    private Long agencyOf(String commercialUsername) {
        if (!StringUtils.hasText(commercialUsername)) {
            return null;
        }
        Long known = days.findFirstByCommercialUsernameOrderByBusinessDateDesc(commercialUsername.trim())
                .map(CommercialCashDay::getAgencyId)
                .orElse(null);
        if (known != null) {
            return known;
        }
        Long assigned = userAccounts.findByUsername(commercialUsername.trim())
                .map(account -> account.getCurrentAgencyId())
                .orElse(null);
        if (assigned != null) {
            return assigned;
        }
        List<Agency> agencies = agencyRepository.findAll();
        if (agencies.isEmpty()) {
            Agency created = new Agency();
            created.setCode("DEFAULT");
            created.setName("Agence par défaut");
            created.setActive(true);
            return agencyRepository.saveAndFlush(created).getId();
        }
        if (agencies.size() == 1) {
            return agencies.get(0).getId();
        }
        throw new CustomValidationException(
                "Choisissez l'agence avant d'enregistrer cet encaissement : le commercial n'en a pas encore.");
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
        BigDecimal deposited = day.getAmountDeposited() == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY)
                : day.getAmountDeposited();
        CommercialCashDayBalances.apply(day, due, deposited);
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
