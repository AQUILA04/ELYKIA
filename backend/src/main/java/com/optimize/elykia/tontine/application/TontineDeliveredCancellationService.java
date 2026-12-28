package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.finance.infrastructure.persistence.DailyOperationLogRepository;
import com.optimize.elykia.commercialstock.api.CommercialStockMovementType;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditPurpose;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.event.CreditCollectionCancelledEvent;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditTimelineRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleSearchQueryRepository;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.domain.ClientAccountMovement;
import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryCommercial;
import com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.ClientAccountMovementRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Annule une remise tontine déjà faite, sans effacer la ligne.
 * Le stock revient au commercial via le stock continu. Le reliquat est repris s'il est encore sur le compte.
 * La remise tontine n'alimente plus le rapport de caisse : un recouvrement n'est retiré que s'il y figure encore.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TontineDeliveredCancellationService {

    private static final double MONEY_EPSILON = 0.5;

    private final TontineDeliveryRepository deliveryRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineSessionRepository sessionRepository;
    private final TontineCollectionRepository collectionRepository;
    private final StockTontineRequestDeliveryLinkRepository deliveryLinkRepository;
    private final ClientAccountMovementRepository movementRepository;
    private final ClientAccountService clientAccountService;
    private final CreditRepository creditRepository;
    private final CreditTimelineRepository creditTimelineRepository;
    private final SaleSearchQueryRepository saleSearchQueryRepository;
    private final ClientService clientService;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final DailyOperationLogRepository operationLogRepository;

    private CommercialStockFacade commercialStockFacade;
    private TontineOverdueCreditSettlementService overdueCreditSettlementService;

    @Autowired(required = false)
    public void setCommercialStockFacade(CommercialStockFacade commercialStockFacade) {
        this.commercialStockFacade = commercialStockFacade;
    }

    @Autowired(required = false)
    public void setOverdueCreditSettlementService(TontineOverdueCreditSettlementService overdueCreditSettlementService) {
        this.overdueCreditSettlementService = overdueCreditSettlementService;
    }

    @Transactional
    public TontineDelivery cancel(Long deliveryId, String reason) {
        String motif = requireReason(reason);
        User user = requireAdministrator();
        List<Long> memberIds = deliveryRepository.findMemberIdById(deliveryId);
        if (memberIds == null || memberIds.isEmpty() || memberIds.get(0) == null) {
            throw new ResourceNotFoundException("Livraison non trouvée");
        }
        Long memberId = memberIds.get(0);
        TontineMember lockedMember = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine non trouvé"));
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        delivery.setTontineMember(lockedMember);
        if (delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException("Cette livraison est déjà annulée.");
        }
        if (lockedMember.getDeliveryStatus() != TontineMemberDeliveryStatus.DELIVERED) {
            throw new CustomValidationException(
                    "Cette livraison n'a pas encore été remise. Annulez la commande, pas la livraison.");
        }

        List<Credit> sales = resolveSales(delivery, lockedMember);
        if (sales.isEmpty()) {
            throw new CustomValidationException(
                    "La vente créée par cette livraison est introuvable. Annulation interrompue.");
        }
        assertRemainderStillOnAccount(lockedMember, delivery);

        if (overdueCreditSettlementService != null) {
            overdueCreditSettlementService.reverseSettlementsForDelivery(delivery.getId(), user.getUsername());
        }
        for (Credit sale : sales) {
            cancelSale(sale);
            restoreStock(sale, delivery);
        }
        reverseRemainderDeposit(lockedMember, delivery);
        Hibernate.initialize(delivery.getItems());
        collectionRepository.detachFromDelivery(delivery.getId());
        unlinkStockRequests(delivery);
        reopenMember(lockedMember);
        delivery.setOrderStatus(TontineDeliveryOrderStatus.CANCELLED);
        delivery.setCancelledAt(LocalDateTime.now(clock));
        delivery.setCancelledBy(user.getUsername());
        delivery.setCancellationNote(motif);
        deliveryRepository.save(delivery);
        memberRepository.save(lockedMember);
        log.info("Livraison tontine {} annulée par {} ({} vente(s)).",
                delivery.getId(), delivery.getCancelledBy(), sales.size());
        return delivery;
    }

    private List<Credit> resolveSales(TontineDelivery delivery, TontineMember member) {
        Set<Long> ids = new LinkedHashSet<>();
        List<Credit> sales = new ArrayList<>();
        if (member.getClient() == null || member.getClient().getId() == null) {
            return sales;
        }
        double expected = amount(delivery.getTotalAmount());
        LocalDate day = handoverDay(delivery);
        for (Credit credit : saleSearchQueryRepository.findByClient_IdAndTypeOrderByBeginDateDesc(
                member.getClient().getId(), OperationType.TONTINE)) {
            if (!isActiveTontineSale(credit)) {
                continue;
            }
            if (Math.abs(amount(credit.getTotalAmount()) - expected) > MONEY_EPSILON) {
                continue;
            }
            LocalDate saleDay = credit.getBeginDate() != null
                    ? credit.getBeginDate()
                    : (credit.getCreatedDate() != null ? credit.getCreatedDate().toLocalDate() : null);
            if (saleDay != null && saleDay.equals(day)) {
                ids.add(credit.getId());
                sales.add(credit);
            }
        }
        if (sales.size() > 1) {
            throw new CustomValidationException(
                    "Plusieurs ventes tontine correspondent à cette livraison. Annulation interrompue.");
        }
        return sales;
    }

    private static boolean isActiveTontineSale(Credit credit) {
        if (credit == null || credit.getType() != OperationType.TONTINE) {
            return false;
        }
        return credit.getStatus() != CreditStatus.CANCELLED && !State.DELETED.equals(credit.getState());
    }

    private void cancelSale(Credit sale) {
        List<CreditTimeline> timelines = creditTimelineRepository.findByCreditIdAndState(sale.getId(), State.ENABLED);
        for (CreditTimeline timeline : timelines) {
            timeline.setState(State.DELETED);
            creditTimelineRepository.save(timeline);
            // La remise tontine n'alimente plus le rapport. On ne retire que si une remise ancienne y figure encore.
            if (eventPublisher != null && dailyReportStillCounts(timeline)) {
                String ref = (sale.getReference() != null ? sale.getReference() : "N/A")
                        + " | Client : "
                        + (sale.getClient() != null ? sale.getClient().getFullName() : "N/A");
                eventPublisher.publishEvent(new CreditCollectionCancelledEvent(
                        this,
                        timeline.getAmount(),
                        timeline.getCommercialUsername() != null ? timeline.getCommercialUsername() : sale.getCommercialUsername(),
                        ref,
                        timeline.getReference(),
                        timeline.getReliquatGeneratedAmount(),
                        timeline.getReliquatUsedAmount(),
                        timeline.getAccountingDate()));
            }
        }
        sale.setStatus(CreditStatus.CANCELLED);
        sale.setState(State.DELETED);
        creditRepository.save(sale);
        if (sale.getClientId() != null
                && creditRepository.hasCreditInProgressForPurpose(sale.getClientId(), CreditPurpose.PERSONAL)) {
            clientService.updateCreditStatus(sale.getClientId(), Boolean.TRUE);
        }
    }

    private void restoreStock(Credit sale, TontineDelivery delivery) {
        if (commercialStockFacade == null || sale.getArticles() == null) {
            throw new CustomValidationException(
                    "Le stock commercial continu est indisponible : annulation interrompue.");
        }
        String commercial = TontineDeliveryCommercial.of(delivery);
        if (!StringUtils.hasText(commercial)) {
            commercial = sale.getCommercialUsername();
        }
        LocalDate day = handoverDay(delivery);
        String actor = delivery.getCancelledBy() != null ? delivery.getCancelledBy() : commercial;
        for (CreditArticles line : sale.getArticles()) {
            if (line.getArticlesId() == null || line.getQuantity() == null || line.getQuantity() <= 0) {
                continue;
            }
            int restored = commercialStockFacade.restoreByReference(
                    commercial,
                    line.getArticlesId(),
                    StockActivityType.TONTINE,
                    CommercialStockReferenceType.CREDIT,
                    sale.getId(),
                    CommercialStockMovementType.SALE_CANCELLATION,
                    line.getQuantity(),
                    day,
                    actor);
            if (restored < line.getQuantity()) {
                throw new CustomValidationException(
                        "Le stock tontine sorti pour cette livraison n'a pas pu être entièrement restitué.");
            }
        }
    }

    private void assertRemainderStillOnAccount(TontineMember member, TontineDelivery delivery) {
        double remainder = amount(delivery.getRemainingBalance());
        if (remainder <= MONEY_EPSILON) {
            return;
        }
        Account account = member.getClient() != null ? member.getClient().getAccount() : null;
        if (account == null) {
            throw new CustomValidationException(
                    "Le client n'a pas de compte pour reprendre le reliquat versé à la livraison. Annulation interrompue.");
        }
        double balance = account.getAccountBalance();
        if (balance + MONEY_EPSILON < remainder) {
            throw new CustomValidationException(String.format(
                    "Le reliquat versé sur le compte du client (%.0f FCFA) n'y est plus en entier (solde %.0f FCFA). "
                            + "Annulation interrompue pour ne pas rendre le compte négatif.",
                    remainder, balance));
        }
    }

    private void reverseRemainderDeposit(TontineMember member, TontineDelivery delivery) {
        double remainder = amount(delivery.getRemainingBalance());
        if (remainder <= MONEY_EPSILON) {
            return;
        }
        ClientAccountMovement original = movementRepository.findByTontineDelivery_Id(delivery.getId()).orElse(null);
        if (original == null) {
            return;
        }
        String reference = StringUtils.hasText(delivery.getReference())
                ? delivery.getReference().trim()
                : "id " + delivery.getId();
        clientAccountService.withdrawUnlinked(
                member.getClient(),
                TontineMoney.of(remainder),
                "TONTINE_DELIVERY_DEPOSIT_REVERSAL " + reference,
                "REL-DEL-REV-" + delivery.getId());
    }

    private void unlinkStockRequests(TontineDelivery delivery) {
        for (StockTontineRequestDeliveryLink link : deliveryLinkRepository.findByDeliveryId(delivery.getId())) {
            link.setState(State.DELETED);
            deliveryLinkRepository.save(link);
        }
    }

    private void reopenMember(TontineMember member) {
        TontineSession session = member.getTontineSession();
        if (session != null && session.getStatus() == TontineSessionStatus.ENDED) {
            session.setStatus(TontineSessionStatus.CLOSED);
            sessionRepository.save(session);
        }
        member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
    }

    private User requireAdministrator() {
        User user = userService.getCurrentUser();
        boolean allowed = hasPermission(user, UserPermissionConstant.CANCEL_TONTINE_DELIVERY)
                || hasPermission(user, UserPermissionConstant.ADMIN);
        if (!allowed) {
            throw new CustomValidationException("Seul un administrateur peut annuler une livraison déjà remise.");
        }
        return user;
    }

    private static String requireReason(String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Le motif d'annulation est obligatoire.");
        }
        return reason.trim();
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream().map(UserPermission::getName).anyMatch(permission::equals);
    }

    private static double amount(BigDecimal value) {
        return value == null ? 0.0 : value.doubleValue();
    }

    private static double amount(Double value) {
        return value == null ? 0.0 : value;
    }

    private LocalDate handoverDay(TontineDelivery delivery) {
        if (delivery.getDeliveryDate() != null) {
            return delivery.getDeliveryDate().toLocalDate();
        }
        return LocalDate.now(clock);
    }

    private boolean dailyReportStillCounts(com.optimize.elykia.sale.domain.CreditTimeline timeline) {
        if (operationLogRepository == null || timeline == null || !StringUtils.hasText(timeline.getReference())) {
            return false;
        }
        String marker = "Rec: " + timeline.getReference().trim();
        long added = operationLogRepository.countEnabledContaining(OperationType.CREDIT_COLLECTION, marker);
        long reversed = operationLogRepository.countEnabledContaining(OperationType.CREDIT_COLLECTION_CANCEL, marker);
        return added > reversed;
    }
}
