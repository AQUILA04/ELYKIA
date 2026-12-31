package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.application.TreasuryLedgerService;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberPack;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackItem;
import com.optimize.elykia.tontine.domain.TontinePackSurplusRule;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionPackAllocationRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Surplus d'une remise pack (V2-K5) : sortie de caisse tracée à partir d'une mise de 200 (CH-06), et lignes
 * limitées aux articles du pack (CH-16 B), sauf pour absorber un écart sous 200.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class TontinePackSurplusService {

    static final String SOURCE_TYPE = "TONTINE_DELIVERY_SURPLUS";

    private final TontineMemberPackRepository memberPackRepository;
    private final TontinePackRepository packRepository;
    private final TontineCollectionPackAllocationRepository allocationRepository;
    private final TreasuryLedgerService treasury;
    private final UserService userService;
    private final Clock clock;

    /** Espèces à rendre pour cette remise ; zéro en formule libre ou sous une mise de 200. */
    @Transactional(readOnly = true)
    public BigDecimal cashAmount(TontineMember member, TontineDelivery delivery, BigDecimal available) {
        List<Followed> followed = followedPacks(member);
        if (followed.isEmpty()) {
            return TontineMoney.ZERO;
        }
        List<TontinePackSurplusRule.Share> shares = followed.stream().map(Followed::share).toList();
        BigDecimal total = TontineMoney.of(delivery.getTotalAmount());
        requirePackArticles(delivery, followed, available, shares);
        return TontineMoney.of(TontinePackSurplusRule.cashAmount(available, total, shares));
    }

    /** Équilibrage proposé pack par pack ; vide en formule libre. */
    @Transactional(readOnly = true)
    public List<TontinePackDtos.PackBalanceLine> balance(TontineMember member, BigDecimal available) {
        List<Followed> followed = followedPacks(member);
        List<TontinePackSurplusRule.Balance> balances = TontinePackSurplusRule.balance(
                available, followed.stream().map(Followed::share).toList());
        return java.util.stream.IntStream.range(0, followed.size()).mapToObj(i -> {
            TontinePack pack = followed.get(i).pack();
            TontinePackSurplusRule.Balance line = balances.get(i);
            return new TontinePackDtos.PackBalanceLine(pack.getId(), pack.getName(), line.price(),
                    line.ownBalance(), line.receivedFromOthers(), line.missing());
        }).toList();
    }

    /** Sortie de caisse du coffre de l'agence, unique par remise. Un échec annule toute la remise. */
    public Long payOut(TontineMember member, TontineDelivery delivery, BigDecimal amount) {
        Long agencyId = member.getTontineSession() != null ? member.getTontineSession().getAgencyId() : null;
        if (agencyId == null) {
            throw new CustomValidationException(
                    "La session n'est rattachée à aucune agence : le surplus ne peut pas sortir de la caisse.");
        }
        User user = userService.getCurrentUser();
        Long accountId = treasury.accountId(agencyId, TreasuryAccountKind.COFFRE);
        TreasuryMovement movement = treasury.post(
                agencyId, accountId, null, amount, TreasuryMovementNature.TONTINE_SURPLUS_REFUND,
                SOURCE_TYPE, String.valueOf(delivery.getId()), LocalDate.now(clock), delivery.getReference(),
                "Surplus de pack remis en espèces", user != null ? user.getUsername() : "system");
        if (movement == null) {
            throw new CustomValidationException("Le surplus de cette remise a déjà été sorti de la caisse.");
        }
        return movement.getId();
    }

    private void requirePackArticles(TontineDelivery delivery, List<Followed> followed, BigDecimal available,
                                     List<TontinePackSurplusRule.Share> shares) {
        Set<Long> allowed = new HashSet<>();
        BigDecimal prices = TontineMoney.ZERO;
        for (Followed one : followed) {
            for (TontinePackItem packItem : one.pack().getItems()) {
                allowed.add(packItem.getArticleId());
                // Un article au choix du poste fait partie du pack.
                packItem.getVariants().forEach(variant -> allowed.add(variant.getArticleId()));
            }
            prices = TontineMoney.add(prices, one.pack().getPackPrice());
        }
        if (!TontinePackSurplusRule.anyCashEligible(shares) && available.compareTo(prices) > 0) {
            return;
        }
        for (TontineDeliveryItem item : delivery.getItems()) {
            Long articleId = item.getArticles() != null ? item.getArticles().getId() : item.getArticleId();
            if (item.getSubstitutedFromArticleId() == null && !allowed.contains(articleId)) {
                throw new CustomValidationException("L'article « " + item.getArticleName()
                        + " » ne fait pas partie du pack : retirez-le avant la remise.");
            }
        }
    }

    private List<Followed> followedPacks(TontineMember member) {
        List<TontineMemberPack> links =
                memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(member.getId());
        if (links.isEmpty()) {
            if (member.getTontinePackId() == null) {
                return List.of();
            }
            TontinePack pack = requirePack(member.getTontinePackId());
            return List.of(new Followed(pack, new TontinePackSurplusRule.Share(
                    pack.getAssociatedDailyStake(), LocalDate.EPOCH, pack.getPackPrice(), TontineMoney.ZERO)));
        }
        Map<Long, BigDecimal> collected = new HashMap<>();
        if (links.size() > 1) {
            for (Object[] row : allocationRepository.sumByMemberPack(
                    links.stream().map(TontineMemberPack::getId).toList())) {
                collected.put((Long) row[0], (BigDecimal) row[1]);
            }
        }
        return links.stream().map(link -> {
            TontinePack pack = requirePack(link.getPackId());
            return new Followed(pack, new TontinePackSurplusRule.Share(link.getDailyStake(), link.getStartDate(),
                    pack.getPackPrice(), collected.getOrDefault(link.getId(), TontineMoney.ZERO)));
        }).toList();
    }

    private TontinePack requirePack(Long packId) {
        return packRepository.findById(packId)
                .orElseThrow(() -> new CustomValidationException("Pack du membre introuvable : " + packId));
    }

    private record Followed(TontinePack pack, TontinePackSurplusRule.Share share) {
    }
}
