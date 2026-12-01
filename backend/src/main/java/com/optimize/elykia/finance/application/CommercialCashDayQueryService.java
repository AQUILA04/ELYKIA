package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.finance.api.CommercialCashDayAmounts;
import com.optimize.elykia.finance.api.CommercialCashDayPort;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.domain.CommercialCashEntry;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.finance.web.dto.CommercialCashDayDetailView;
import com.optimize.elykia.finance.web.dto.CommercialCashDaySummaryView;
import com.optimize.elykia.finance.web.dto.CommercialCashDayView;
import com.optimize.elykia.finance.web.dto.CommercialCashEntryView;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

@Service
public class CommercialCashDayQueryService implements CommercialCashDayPort {

    private static final SortWhitelist SORT = SortWhitelist.of(
            "commercialUsername", "amountDue", "amountDeposited", "gapAmount", "state");
    private static final EnumSet<CommercialCashDayState> UNSETTLED = EnumSet.of(
            CommercialCashDayState.OPEN, CommercialCashDayState.GAP_PENDING);

    private final CommercialCashDayRepository days;
    private final CommercialCashEntryRepository entries;

    public CommercialCashDayQueryService(CommercialCashDayRepository days, CommercialCashEntryRepository entries) {
        this.days = days;
        this.entries = entries;
    }

    @Override
    @Transactional(readOnly = true)
    public long unsettled(Long agencyId, LocalDate businessDate) {
        if (agencyId == null || businessDate == null) {
            return 0;
        }
        return days.countByAgencyIdAndBusinessDateAndStateIn(agencyId, businessDate, UNSETTLED);
    }

    @Override
    @Transactional(readOnly = true)
    public CommercialCashDayAmounts amounts(String commercialUsername, LocalDate businessDate) {
        if (!StringUtils.hasText(commercialUsername) || businessDate == null) {
            return CommercialCashDayAmounts.absent();
        }
        return days.findByCommercialUsernameAndBusinessDate(commercialUsername.trim(), businessDate)
                .map(day -> new CommercialCashDayAmounts(zero(day.getAmountDue()), zero(day.getAmountDeposited()), true))
                .orElseGet(CommercialCashDayAmounts::absent);
    }

    @Transactional(readOnly = true)
    public PageResponse<CommercialCashDayView> list(LocalDate date, String state, Pageable pageable) {
        Long agencyId = requireAgency();
        LocalDate businessDate = date == null ? LocalDate.now() : date;
        Pageable sorted = SORT.apply(pageable);
        Page<CommercialCashDay> page = StringUtils.hasText(state)
                ? days.findByAgencyIdAndBusinessDateAndState(agencyId, businessDate, parseState(state), sorted)
                : days.findByAgencyIdAndBusinessDate(agencyId, businessDate, sorted);
        return PageResponse.of(page.map(this::toView));
    }

    @Transactional(readOnly = true)
    public CommercialCashDaySummaryView summary(LocalDate date) {
        Long agencyId = requireAgency();
        LocalDate businessDate = date == null ? LocalDate.now() : date;
        List<CommercialCashDay> rows = days.findByAgencyIdAndBusinessDate(agencyId, businessDate, Pageable.unpaged()).getContent();
        BigDecimal due = BigDecimal.ZERO;
        BigDecimal deposited = BigDecimal.ZERO;
        long open = 0;
        for (CommercialCashDay row : rows) {
            due = due.add(zero(row.getAmountDue()));
            deposited = deposited.add(zero(row.getAmountDeposited()));
            if (UNSETTLED.contains(row.getState())) {
                open++;
            }
        }
        return new CommercialCashDaySummaryView(due, deposited, due.subtract(deposited), open, rows.size() - open);
    }

    @Transactional(readOnly = true)
    public CommercialCashDayDetailView detail(String username, LocalDate date) {
        Long agencyId = requireAgency();
        if (!StringUtils.hasText(username) || date == null) {
            throw new CustomValidationException("Commercial et date sont obligatoires.");
        }
        CommercialCashDay day = days.findByCommercialUsernameAndBusinessDate(username.trim(), date)
                .filter(row -> agencyId.equals(row.getAgencyId()))
                .orElseThrow(() -> new CustomValidationException("Cette journée n'existe pas."));
        List<CommercialCashEntryView> lines = entries
                .findByCommercialUsernameAndBusinessDateOrderByIdAsc(day.getCommercialUsername(), date)
                .stream()
                .map(this::toEntry)
                .toList();
        return new CommercialCashDayDetailView(toView(day), lines);
    }

    private CommercialCashDayView toView(CommercialCashDay day) {
        return new CommercialCashDayView(
                day.getCommercialUsername(),
                day.getBusinessDate(),
                day.getState() == null ? null : day.getState().name(),
                zero(day.getAmountDue()),
                zero(day.getAmountDeposited()),
                zero(day.getGapAmount()),
                StringUtils.hasText(day.getEndOfDaySignature()));
    }

    private CommercialCashEntryView toEntry(CommercialCashEntry entry) {
        return new CommercialCashEntryView(
                entry.getCategory() == null ? null : entry.getCategory().name(),
                zero(entry.getAmount()),
                entry.getSourceType(),
                entry.getSourceId(),
                entry.getBusinessDate());
    }

    private static CommercialCashDayState parseState(String state) {
        try {
            return CommercialCashDayState.valueOf(state.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new CustomValidationException("État de journée inconnu.");
        }
    }

    private static Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée.");
        }
        return agencyId;
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
