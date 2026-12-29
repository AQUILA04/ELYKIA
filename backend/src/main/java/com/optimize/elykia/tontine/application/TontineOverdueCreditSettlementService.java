package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.sale.api.OverdueCreditQueryPort;
import com.optimize.elykia.sale.api.OverdueCreditView;
import com.optimize.elykia.sale.api.RecordRecoveryCommand;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.domain.RecoverySource;
import com.optimize.elykia.tontine.domain.TontineCreditSettlement;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCreditSettlementRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Lot 4 : Imputation prioritaire des crédits échus non soldés sur la cotisation disponible
 * d'un membre tontine au moment de la livraison (session {@code CLOSED}).
 */
@Service
@RequiredArgsConstructor
public class TontineOverdueCreditSettlementService {

    private final OverdueCreditQueryPort overdueCreditQueryPort;
    private final CreditRecoveryUseCase creditRecoveryUseCase;
    private final TontineCreditSettlementRepository settlementRepository;
    private final TontineMemberRepository memberRepository;
    private final Clock clock;

    public record OverdueCreditSettlementPreviewDto(
            Long memberId,
            BigDecimal availableContribution,
            BigDecimal totalOverdueRemaining,
            BigDecimal amountToSettle,
            BigDecimal remainingForDelivery,
            boolean canDeliverGoods,
            List<OverdueCreditView> overdueCredits
    ) {}

    public record SettlementOutcome(
            BigDecimal totalSettled,
            BigDecimal remainingForDelivery,
            boolean fullyConsumedByOverdueCredit
    ) {}

    @Transactional(readOnly = true)
    public OverdueCreditSettlementPreviewDto previewForMember(Long memberId) {
        TontineMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre tontine introuvable : " + memberId));
        assertMemberVisibleInAgency(member);
        BigDecimal available = TontineMoney.of(member.getAvailableContribution());
        Long clientId = member.getClient() != null ? member.getClient().getId() : null;
        List<OverdueCreditView> overdue = clientId != null
                ? overdueCreditQueryPort.findOverdueCreditsForClient(clientId, LocalDate.now(clock))
                : List.of();
        BigDecimal totalOverdue = overdue.stream()
                .map(OverdueCreditView::totalAmountRemaining)
                .reduce(TontineMoney.ZERO, TontineMoney::add);
        BigDecimal toSettle = available.min(totalOverdue);
        BigDecimal remaining = TontineMoney.maxZero(TontineMoney.subtract(available, toSettle));
        return new OverdueCreditSettlementPreviewDto(
                memberId,
                available,
                totalOverdue,
                toSettle,
                remaining,
                TontineMoney.isPositive(remaining),
                overdue
        );
    }

    /**
     * Impute la cotisation disponible du membre sur ses crédits échus (du plus ancien au plus récent)
     * via {@link CreditRecoveryUseCase} avec origine {@link RecoverySource#TONTINE_CONTRIBUTION}.
     */
    @Transactional
    public SettlementOutcome settleOverdueCreditsAtDelivery(
            TontineMember member,
            TontineDelivery delivery,
            String performedBy) {
        BigDecimal available = TontineMoney.of(member.getAvailableContribution());
        if (!TontineMoney.isPositive(available) || member.getClient() == null || member.getClient().getId() == null) {
            return new SettlementOutcome(TontineMoney.ZERO, available, false);
        }

        LocalDate today = LocalDate.now(clock);
        List<OverdueCreditView> overdueCredits = overdueCreditQueryPort.findOverdueCreditsForClient(
                member.getClient().getId(), today);
        if (overdueCredits.isEmpty()) {
            return new SettlementOutcome(TontineMoney.ZERO, available, false);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal remaining = available;
        BigDecimal totalSettled = TontineMoney.ZERO;
        Long deliveryId = delivery != null ? delivery.getId() : null;
        String collector = member.getClient().getTontineCollector() != null
                ? member.getClient().getTontineCollector()
                : member.getClient().getCollector();

        for (OverdueCreditView credit : overdueCredits) {
            if (!TontineMoney.isPositive(remaining)) {
                break;
            }
            BigDecimal creditRemaining = TontineMoney.of(credit.totalAmountRemaining());
            if (!TontineMoney.isPositive(creditRemaining)) {
                continue;
            }
            BigDecimal toApply = remaining.min(creditRemaining);
            String idempotencyKey = "TONTINE-CREDIT-SETTLE:" + member.getId()
                    + ":" + (deliveryId != null ? deliveryId : "DIRECT")
                    + ":" + credit.creditId();
            var existing = settlementRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent() && !existing.get().isReversed()) {
                BigDecimal already = TontineMoney.of(existing.get().getAmount());
                totalSettled = TontineMoney.add(totalSettled, already);
                remaining = TontineMoney.maxZero(TontineMoney.subtract(remaining, already));
                continue;
            }

            RecordRecoveryCommand cmd = new RecordRecoveryCommand(
                    credit.creditId(),
                    TontineMoney.toDouble(toApply),
                    idempotencyKey,
                    collector,
                    null,
                    null,
                    null,
                    null,
                    null,
                    RecoverySource.TONTINE_CONTRIBUTION,
                    now
            );
            CreditTimeline timeline = creditRecoveryUseCase.recordRecoveryInCurrentTransaction(cmd);

            TontineCreditSettlement entry = new TontineCreditSettlement();
            entry.setTontineMember(member);
            entry.setCreditId(credit.creditId());
            entry.setTontineDeliveryId(deliveryId);
            entry.setAmount(toApply);
            entry.setRecoveryTimelineId(timeline != null ? timeline.getId() : null);
            entry.setSettledAt(now);
            entry.setSettledBy(performedBy);
            entry.setReversed(false);
            entry.setIdempotencyKey(idempotencyKey);
            settlementRepository.save(entry);

            totalSettled = TontineMoney.add(totalSettled, toApply);
            remaining = TontineMoney.maxZero(TontineMoney.subtract(remaining, toApply));
        }

        if (TontineMoney.isPositive(totalSettled)) {
            member.setAvailableContribution(remaining);
            memberRepository.save(member);
        }

        boolean fullyConsumed = TontineMoney.isPositive(totalSettled) && !TontineMoney.isPositive(remaining);
        return new SettlementOutcome(totalSettled, remaining, fullyConsumed);
    }

    /**
     * Annulation d'une livraison tontine : extourne les recouvrements encore actifs et restitue
     * la cotisation imputée au membre.
     */
    @Transactional
    public BigDecimal reverseSettlementsForDelivery(Long deliveryId, String performedBy) {
        if (deliveryId == null) {
            return TontineMoney.ZERO;
        }
        List<TontineCreditSettlement> active = settlementRepository
                .findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(deliveryId);
        if (active.isEmpty()) {
            return TontineMoney.ZERO;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal totalRestored = TontineMoney.ZERO;
        TontineMember member = null;

        for (TontineCreditSettlement entry : active) {
            if (entry.getRecoveryTimelineId() == null) {
                throw new com.optimize.common.entities.exception.CustomValidationException(
                        "L'imputation du crédit échu n'a pas de recouvrement à extourner. Annulation interrompue.");
            }
            creditRecoveryUseCase.cancelRecovery(entry.getRecoveryTimelineId());
            creditRecoveryUseCase.releaseCancelledRecoveryReference(entry.getRecoveryTimelineId());
            entry.setReversed(true);
            entry.setReversedAt(now);
            entry.setReversedBy(performedBy);
            if (entry.getIdempotencyKey() != null && !entry.getIdempotencyKey().contains(":REV:")) {
                entry.setIdempotencyKey(entry.getIdempotencyKey() + ":REV:" + entry.getId());
            }
            settlementRepository.save(entry);
            totalRestored = TontineMoney.add(totalRestored, TontineMoney.of(entry.getAmount()));
            if (member == null) {
                member = entry.getTontineMember();
            }
        }

        if (member != null && TontineMoney.isPositive(totalRestored)) {
            member.setAvailableContribution(
                    TontineMoney.add(TontineMoney.of(member.getAvailableContribution()), totalRestored));
            memberRepository.save(member);
        }
        return totalRestored;
    }

    public boolean hasActiveSettlementsForDelivery(Long deliveryId) {
        if (deliveryId == null) {
            return false;
        }
        return !settlementRepository.findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(deliveryId).isEmpty();
    }

    public void assertMemberVisibleInAgency(TontineMember member) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null || member.getClient() == null) {
            return;
        }
        if (member.getClient().getAgencyId() != null && !agencyId.equals(member.getClient().getAgencyId())) {
            throw new ResourceNotFoundException("Membre tontine introuvable : " + member.getId());
        }
    }
}
