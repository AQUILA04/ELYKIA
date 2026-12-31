package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryCommercial;
import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberPack;
import com.optimize.elykia.tontine.domain.TontineMemberPackChoice;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackItem;
import com.optimize.elykia.tontine.domain.TontineProjectedBalanceCalculator;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.event.TontineCollectionClosedEvent;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Commandes de pack créées à la clôture de la collecte (V2-K4, CH-13 A) : une seule commande ouverte par membre,
 * avec les lignes de tous ses packs au prix du pack. Rejouer la clôture ne crée rien de plus.
 */
@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class TontinePackOrderGenerationService {

    private final TontineMemberRepository memberRepository;
    private final TontineMemberPackRepository memberPackRepository;
    private final TontinePackRepository packRepository;
    private final TontineDeliveryRepository deliveryRepository;
    private final ArticlesRepository articlesRepository;
    private final TontineDeliveryReferenceService referenceService;
    private final TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private final TontineSettings settings;
    private final Clock clock;

    private TontinePackChoiceService choiceService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setChoiceService(TontinePackChoiceService choiceService) {
        this.choiceService = choiceService;
    }

    @EventListener
    public void onCollectionClosed(TontineCollectionClosedEvent event) {
        Pageable pageable = PageRequest.of(0, 100);
        Page<TontineMember> page;
        int created = 0;
        do {
            page = memberRepository.findByTontineSessionIdAndState(event.sessionId(), State.ENABLED, pageable);
            for (TontineMember member : page.getContent()) {
                if (generateFor(member)) {
                    created++;
                }
            }
            pageable = page.nextPageable();
        } while (page.hasNext());
        log.info("Session {} : {} commande(s) de pack créée(s) à la clôture.", event.sessionId(), created);
    }

    /** RG-45 : membre pris en charge après la clôture. Sans effet tant que la collecte est ouverte. */
    public boolean generateForLateMember(Long memberId) {
        return memberRepository.findById(memberId)
                .filter(member -> member.getTontineSession().getStatus() == TontineSessionStatus.CLOSED)
                .map(this::generateFor)
                .orElse(false);
    }

    boolean generateFor(TontineMember member) {
        if (member.awaitsTakeCharge()
                || (member.getDeliveryStatus() != null && member.getDeliveryStatus().isTerminal())
                || deliveryRepository.findByTontineMemberId(member.getId()).isPresent()) {
            return false;
        }
        List<TontineMemberPack> links =
                memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(member.getId());
        List<Long> packIds = links.stream().map(TontineMemberPack::getPackId).toList();
        if (packIds.isEmpty() && member.getTontinePackId() != null) {
            packIds = List.of(member.getTontinePackId());
        }
        if (packIds.isEmpty()) {
            return false;
        }
        String commercial = TontineDeliveryCommercial.of(member.getClient());
        if (commercial == null || commercial.isBlank()) {
            log.warn("Membre {} sans commercial : commande de pack non créée.", member.getId());
            return false;
        }

        Map<Long, TontineMemberPackChoice> choices = choiceService == null ? Map.of()
                : choiceService.choicesByItem(links.stream().map(TontineMemberPack::getId).toList());
        LocalDateTime now = LocalDateTime.now(clock);
        TontineDelivery delivery = new TontineDelivery();
        delivery.setTontineMember(member);
        BigDecimal total = TontineMoney.ZERO;
        BigDecimal retail = TontineMoney.ZERO;
        BigDecimal discount = TontineMoney.ZERO;
        for (Long packId : packIds) {
            TontinePack pack = packRepository.findById(packId).orElse(null);
            if (pack == null) {
                log.warn("Membre {} : pack {} introuvable, commande non créée.", member.getId(), packId);
                return false;
            }
            retail = TontineMoney.add(retail, pack.getRetailValue());
            discount = TontineMoney.add(discount, pack.getDiscountAmount());
            for (TontinePackItem packItem : pack.getItems()) {
                TontineMemberPackChoice choice = choices.get(packItem.getId());
                if (choice == null && packItem.isCustomizable()) {
                    log.warn("Membre {} : aucun choix enregistré pour le poste {}, article par défaut retenu.",
                            member.getId(), packItem.getId());
                }
                TontineDeliveryItem item = toItem(packItem, choice);
                if (item == null) {
                    log.warn("Membre {} : article {} introuvable, commande non créée.", member.getId(),
                            choice != null ? choice.getChosenArticleId() : packItem.getArticleId());
                    return false;
                }
                total = TontineMoney.add(total, item.getTotalPrice());
                delivery.addItem(item);
            }
        }
        if (delivery.getItems().isEmpty()) {
            return false;
        }

        BigDecimal available = TontineMoney.of(member.getAvailableContribution());
        delivery.setDeliveryDate(now);
        delivery.setRequestDate(now);
        delivery.setTotalAmount(total);
        delivery.setAvailableAtOrder(available);
        delivery.setRemainingBalance(TontineMoney.maxZero(TontineMoney.subtract(available, total)));
        delivery.setProjectedBalance(TontineMoney.of(projectedBalanceCalculator.projectExact(member)));
        delivery.setTontinePackId(packIds.getFirst());
        delivery.setPackRetailValue(retail);
        delivery.setPackDiscountAmount(discount);
        delivery.setCommercialUsername(commercial);
        delivery.setOrderStatus(TontineDeliveryOrderStatus.OPEN);
        delivery.setReference(referenceService.resolveReference(null, now));
        delivery.setAuthenticityCode(referenceService.resolveAuthenticityCode(null));
        member.setDeliveryStatus(settings.isOrderAutoValidation()
                ? TontineMemberDeliveryStatus.VALIDATED
                : TontineMemberDeliveryStatus.ORDER_AWAITING);
        memberRepository.save(member);
        deliveryRepository.save(delivery);
        return true;
    }

    /** Ligne au montant réparti du pack : le total de la commande est le prix des packs. */
    private TontineDeliveryItem toItem(TontinePackItem packItem, TontineMemberPackChoice choice) {
        Long articleId = choice != null ? choice.getChosenArticleId() : packItem.getArticleId();
        Articles article = articlesRepository.findById(articleId).orElse(null);
        if (article == null) {
            return null;
        }
        int units = packItem.getQuantity() * Math.max(1, packItem.getUnitsPerPack());
        BigDecimal amount = TontineMoney.of(packItem.getAllocatedLineAmount());
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(article);
        item.setArticleId(article.getId());
        item.setArticleName(article.getCommercialName());
        item.setArticleCode(article.getType() + "-" + article.getMarque());
        item.setQuantity(units);
        item.setUnitPrice(amount.divide(BigDecimal.valueOf(units), 2, RoundingMode.HALF_UP));
        item.setTotalPrice(amount);
        item.setTontinePackItemId(packItem.getId());
        item.setChosenFromDefault(choice == null || !choice.isCustomized()
                && articleId.equals(packItem.getArticleId()));
        item.setAllocatedLineAmount(amount);
        return item;
    }
}
