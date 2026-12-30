package com.optimize.elykia.customer.application;

import com.optimize.elykia.customer.web.dto.CustomerTontineContributionDetailDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineContributionSummaryDto;
import com.optimize.elykia.customer.web.dto.CustomerTontinePackProgressDto;
import com.optimize.elykia.tontine.application.TontineSessionCalendar;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackProgressStatus;
import com.optimize.elykia.tontine.domain.TontineProjectedBalanceCalculator;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;

/**
 * Progression tontine destinée à l'espace client.
 * Pack : net disponible / prix du pack. Formule libre : mois validés / durée réelle de session.
 * Aucun coût, aucune marge, aucune part société.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerTontineProgressService {

    public static final String KIND_PACK = "PACK";
    public static final String KIND_SESSION = "SESSION";

    private final TontinePackRepository packRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private final Clock clock;

    public CustomerTontinePackProgressDto progressFor(TontineMember member) {
        TontineMember loaded = reload(member);
        TontineSession session = loaded.getTontineSession();
        LocalDate start = session != null ? session.getStartDate() : null;
        LocalDate end = session != null ? session.getEndDate() : null;
        LocalDate today = LocalDate.now(clock);
        int sessionMonths = TontineSessionCalendar.inclusiveMonthCount(start, end);
        int remaining = TontineSessionCalendar.remainingMonths(today, start, end);
        int validated = loaded.getValidatedMonths() != null ? loaded.getValidatedMonths() : 0;
        BigDecimal available = loaded.getAvailableContribution() != null
                ? loaded.getAvailableContribution()
                : TontineMoney.ZERO;

        TontinePack pack = resolvePack(loaded);
        if (pack != null) {
            BigDecimal packPrice = pack.getPackPrice() != null ? pack.getPackPrice() : TontineMoney.ZERO;
            TontinePackProgressStatus status = evaluatePackStatus(loaded, available, packPrice);
            int packPct = clientProgressPercent(loaded.getTotalContribution(), packPrice,
                    status == TontinePackProgressStatus.PACK_REACHED);
            return CustomerTontinePackProgressDto.builder()
                    .memberId(loaded.getId() != null ? String.valueOf(loaded.getId()) : null)
                    .packId(pack.getId())
                    .packName(pack.getName())
                    .packPrice(TontineMoney.toDouble(packPrice))
                    .packProgressPercent(packPct)
                    .packProgressStatus(status.name())
                    .packProgressStatusLabel(CustomerTontineLabels.packProgress(status))
                    .sessionMonthCount(sessionMonths)
                    .remainingSessionMonths(remaining)
                    .validatedMonths(validated)
                    .progressPercent(packPct)
                    .progressKind(KIND_PACK)
                    .deliveryStatus(loaded.getDeliveryStatus() != null ? loaded.getDeliveryStatus().name() : null)
                    .deliveryStatusLabel(CustomerTontineLabels.deliveryStatus(loaded.getDeliveryStatus()))
                    .build();
        }

        int sessionPct = sessionMonthProgressPercent(validated, sessionMonths);
        return CustomerTontinePackProgressDto.builder()
                .memberId(loaded.getId() != null ? String.valueOf(loaded.getId()) : null)
                .sessionMonthCount(sessionMonths)
                .remainingSessionMonths(remaining)
                .validatedMonths(validated)
                .progressPercent(sessionPct)
                .progressKind(KIND_SESSION)
                .deliveryStatus(loaded.getDeliveryStatus() != null ? loaded.getDeliveryStatus().name() : null)
                .deliveryStatusLabel(CustomerTontineLabels.deliveryStatus(loaded.getDeliveryStatus()))
                .build();
    }

    private TontineMember reload(TontineMember member) {
        if (member == null || member.getId() == null) {
            return member;
        }
        return memberRepository.findById(member.getId()).orElse(member);
    }

    public void enrich(CustomerTontineContributionSummaryDto dto, TontineMember member) {
        if (dto == null || member == null) {
            return;
        }
        dto.applyProgress(progressFor(member));
    }

    public void enrich(CustomerTontineContributionDetailDto dto, TontineMember member) {
        if (dto == null || member == null) {
            return;
        }
        dto.applyProgress(progressFor(member));
    }

    public int remainingSessionMonths(TontineSession session) {
        if (session == null) {
            return 0;
        }
        return TontineSessionCalendar.remainingMonths(
                LocalDate.now(clock), session.getStartDate(), session.getEndDate());
    }

    public int sessionMonthCount(TontineSession session) {
        if (session == null) {
            return 0;
        }
        return TontineSessionCalendar.inclusiveMonthCount(session.getStartDate(), session.getEndDate());
    }

    static int packProgressPercent(BigDecimal available, BigDecimal packPrice) {
        if (!TontineMoney.isPositive(packPrice)) {
            return 0;
        }
        BigDecimal net = available != null ? available : TontineMoney.ZERO;
        return Math.min(100, net.multiply(BigDecimal.valueOf(100))
                .divide(packPrice, 0, RoundingMode.HALF_UP)
                .intValue());
    }

    /**
     * Pourcentage montré au client : sur le total cotisé. Calculé sur le net, il donnerait la part société
     * par différence. Tant que le pack n'est pas couvert, il reste sous 100.
     */
    static int clientProgressPercent(BigDecimal totalCotise, BigDecimal packPrice, boolean covered) {
        if (covered) {
            return 100;
        }
        return Math.min(99, packProgressPercent(totalCotise, packPrice));
    }

    static int sessionMonthProgressPercent(int validatedMonths, int sessionMonthCount) {
        if (sessionMonthCount <= 0) {
            return 0;
        }
        return Math.min(100, Math.round((validatedMonths * 100f) / sessionMonthCount));
    }

    private TontinePack resolvePack(TontineMember member) {
        if (member.getTontinePackId() == null) {
            return null;
        }
        return packRepository.findById(member.getTontinePackId()).orElse(null);
    }

    private TontinePackProgressStatus evaluatePackStatus(
            TontineMember member, BigDecimal available, BigDecimal packPrice) {
        if (available.compareTo(packPrice) >= 0 && TontineMoney.isPositive(packPrice)) {
            return TontinePackProgressStatus.PACK_REACHED;
        }
        BigDecimal projected = projectedBalanceCalculator.projectExact(member).max(TontineMoney.ZERO);
        if (projected.compareTo(packPrice) >= 0) {
            return TontinePackProgressStatus.ON_TRACK;
        }
        return TontinePackProgressStatus.BEHIND;
    }
}
