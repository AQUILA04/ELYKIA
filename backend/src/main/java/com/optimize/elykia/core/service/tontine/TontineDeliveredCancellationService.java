package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.sale.CreditArticles;
import com.optimize.elykia.core.entity.sale.CreditTimeline;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.stock.TontineStockMovement;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.enumaration.CreditPurpose;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.enumaration.TontineStockMovementType;
import com.optimize.elykia.core.event.CreditCollectionCancelledEvent;
import com.optimize.elykia.core.event.TontineDeliveryCancelledEvent;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.CreditTimelineRepository;
import com.optimize.elykia.core.repository.DailyOperationLogRepository;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.TontineCollectionRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.repository.TontineStockMovementRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import com.optimize.elykia.core.service.sale.CreditTimelineService;
import com.optimize.elykia.core.service.stock.TontineStockMovementService;
import com.optimize.elykia.core.service.util.ClientAccountService;
import com.optimize.elykia.core.util.TontineDeliveryCommercial;
import com.optimize.elykia.core.util.UserPermissionConstant;
import com.optimize.elykia.core.util.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Annule une remise tontine déjà faite, sans effacer la ligne.
 * <p>
 * La remise crée une vente de type tontine (soldée, encaissée le jour même),
 * sort les unités du stock tontine du commercial, verse le reliquat sur le
 * compte du client, passe le membre à livré et compte la livraison dans le rapport.
 * Cette annulation défait ces effets. Le montant de la commande n'est plus un
 * recouvrement de caisse : on ne le retire du rapport que s'il y figure encore
 * (remises enregistrées avant le correctif). Les cotisations déjà encaissées
 * restent. Le stock magasin et les demandes de sortie ne sont pas réintégrés :
 * les articles reviennent au commercial, qui peut saisir une nouvelle livraison.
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
    private final TontineStockMovementRepository stockMovementRepository;
    private final TontineStockRepository stockRepository;
    private final TontineStockMovementService stockMovementService;
    private final CreditRepository creditRepository;
    private final CreditTimelineRepository creditTimelineRepository;
    private final StockTontineRequestDeliveryLinkRepository deliveryLinkRepository;
    private final AccountService accountService;
    private final ClientAccountService clientAccountService;
    private final ClientService clientService;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;
    private final DailyOperationLogRepository operationLogRepository;

    @Transactional
    public TontineDelivery cancel(Long deliveryId, String reason) {
        String motif = requireReason(reason);
        User user = requireAdministrator();
        // Même ligne que la remise : l'annulation attend qu'une remise en cours soit commitée,
        // puis lit le statut réel. Une remise qui attend ce verrou verra ensuite l'annulation.
        java.util.List<Number> memberIds = deliveryRepository.findMemberIdById(deliveryId);
        if (memberIds == null || memberIds.isEmpty() || memberIds.get(0) == null) {
            throw new ResourceNotFoundException("Livraison non trouvée");
        }
        Long memberId = memberIds.get(0).longValue();
        java.util.List<Number> locked = memberRepository.lockById(memberId);
        if (locked == null || locked.isEmpty()) {
            throw new ResourceNotFoundException("Membre de tontine non trouvé");
        }
        TontineMember lockedMember = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine non trouvé"));
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        delivery.setTontineMember(lockedMember);
        if (delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException("Cette livraison est déjà annulée.");
        }
        TontineMember member = delivery.getTontineMember();
        if (member == null || member.getDeliveryStatus() != TontineMemberDeliveryStatus.DELIVERED) {
            throw new CustomValidationException(
                    "Cette livraison n'a pas encore été remise. Annulez la commande, pas la livraison.");
        }

        List<TontineStockMovement> handoverMovements = stockMovementRepository
                .findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                        delivery.getId(), TontineStockMovementType.TONTINE_DELIVERY);
        List<Credit> sales = resolveSales(delivery, member, handoverMovements);
        if (sales.isEmpty()) {
            throw new CustomValidationException(
                    "La vente créée par cette livraison est introuvable. Annulation interrompue.");
        }
        assertRemainderStillOnAccount(member, delivery);

        for (Credit sale : sales) {
            cancelSale(sale);
        }
        if (handoverMovements.isEmpty()) {
            restoreStockFromSaleLines(sales, delivery);
        } else {
            restoreStockFromMovements(handoverMovements, delivery);
        }
        reverseRemainderDeposit(member, delivery);
        detachCollections(delivery);
        unlinkStockRequests(delivery);
        reopenMember(member);
        markCancelled(delivery, user, motif);
        publishDeliveryCancellation(delivery, member, motif);

        log.info("Livraison tontine {} annulée par {} ({} vente(s)).",
                delivery.getId(), delivery.getCancelledBy(), sales.size());
        return delivery;
    }

    private List<Credit> resolveSales(TontineDelivery delivery, TontineMember member,
                                      List<TontineStockMovement> movements) {
        Set<Long> ids = new LinkedHashSet<>();
        for (TontineStockMovement movement : movements) {
            if (movement.getCreditId() != null) {
                ids.add(movement.getCreditId());
            }
        }
        List<Credit> sales = new ArrayList<>();
        for (Long id : ids) {
            Credit credit = creditRepository.findById(id)
                    .orElseThrow(() -> new CustomValidationException(
                            "La vente liée à cette livraison est introuvable. Annulation interrompue."));
            if (isActiveTontineSale(credit)) {
                sales.add(credit);
            }
        }
        if (!ids.isEmpty() || member.getClient() == null || member.getClient().getId() == null) {
            return sales;
        }
        return uniqueFallbackSale(delivery, member.getClient().getId());
    }

    /**
     * Livraisons anciennes sans mouvement de stock : une seule vente tontine du client,
     * du même montant et du même jour. Plusieurs candidats : on s'arrête.
     */
    private List<Credit> uniqueFallbackSale(TontineDelivery delivery, Long clientId) {
        double expected = amount(delivery.getTotalAmount());
        LocalDate day = handoverDay(delivery);
        List<Credit> matches = new ArrayList<>();
        for (Credit credit : creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(
                clientId, OperationType.TONTINE)) {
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
                matches.add(credit);
            }
        }
        if (matches.size() > 1) {
            throw new CustomValidationException(
                    "Plusieurs ventes tontine correspondent à cette livraison. Annulation interrompue.");
        }
        return matches;
    }

    private static boolean isActiveTontineSale(Credit credit) {
        if (credit == null || credit.getType() != OperationType.TONTINE) {
            return false;
        }
        if (credit.getStatus() == CreditStatus.CANCELLED || State.DELETED.equals(credit.getState())) {
            return false;
        }
        return true;
    }

    private void cancelSale(Credit sale) {
        List<CreditTimeline> timelines = creditTimelineRepository.findByCreditIdAndState(
                sale.getId(), State.ENABLED);
        for (CreditTimeline timeline : timelines) {
            double collected = amount(timeline.getAmount());
            double generated = amount(timeline.getReliquatGeneratedAmount());
            double used = amount(timeline.getReliquatUsedAmount());
            timeline.setState(State.DELETED);
            creditTimelineRepository.save(timeline);
            if (eventPublisher != null && dailyReportStillCounts(timeline)) {
                String ref = (sale.getReference() != null ? sale.getReference() : "N/A")
                        + " | Client : "
                        + (sale.getClient() != null ? sale.getClient().getFullName() : "N/A");
                eventPublisher.publishEvent(new CreditCollectionCancelledEvent(
                        this,
                        collected,
                        timeline.getCollector() != null ? timeline.getCollector() : sale.getCollector(),
                        ref,
                        timeline.getReference(),
                        generated,
                        used,
                        CreditTimelineService.resolveTimelineOperationDate(timeline)));
            }
        }
        sale.setStatus(CreditStatus.CANCELLED);
        sale.setState(State.DELETED);
        creditRepository.save(sale);
        restorePersonalCreditFlag(sale);
    }

    /**
     * La remise marque le client sans crédit en cours. On ne le remet en cours
     * que s'il a vraiment une autre vente personnelle ouverte.
     */
    private void restorePersonalCreditFlag(Credit sale) {
        if (sale.getClientId() == null) {
            return;
        }
        if (creditRepository.hasCreditInProgressForPurpose(sale.getClientId(), CreditPurpose.PERSONAL)) {
            clientService.updateCreditStatus(sale.getClientId(), Boolean.TRUE);
        }
    }

    private void restoreStockFromMovements(List<TontineStockMovement> movements, TontineDelivery delivery) {
        for (TontineStockMovement movement : movements) {
            int quantity = movement.getQuantityMoved() == null ? 0 : movement.getQuantityMoved();
            if (quantity <= 0 || movement.getTontineStockId() == null) {
                continue;
            }
            TontineStock stock = stockRepository.findById(movement.getTontineStockId())
                    .orElseThrow(() -> new CustomValidationException(
                            "Le stock tontine sorti pour cette livraison est introuvable. Annulation interrompue."));
            putBack(stock, quantity, movement.getCreditId(), movement.getCreditReference(), delivery);
        }
    }

    private void restoreStockFromSaleLines(List<Credit> sales, TontineDelivery delivery) {
        int year = handoverDay(delivery).getYear();
        String tontineCommercial = TontineDeliveryCommercial.of(delivery);
        for (Credit sale : sales) {
            if (sale.getArticles() == null) {
                continue;
            }
            for (CreditArticles line : sale.getArticles()) {
                if (line.getArticlesId() == null || line.getQuantity() == null || line.getQuantity() <= 0) {
                    continue;
                }
                TontineStock stock = findStockForSaleLine(line.getArticlesId(), tontineCommercial, sale.getCollector(), year);
                putBack(stock, line.getQuantity(), sale.getId(), sale.getReference(), delivery);
            }
        }
    }

    /**
     * Remises sans mouvement : le stock du commercial tontine d'abord.
     * Une vente ancienne a pu sortir le stock du commercial crédit : on le reprend
     * seulement si la ligne du commercial tontine n'existe pas.
     */
    private TontineStock findStockForSaleLine(Long articleId, String tontineCommercial, String saleCollector, int year) {
        if (StringUtils.hasText(tontineCommercial)) {
            var tontineStock = stockRepository.findByArticleIdAndCommercialAndYear(articleId, tontineCommercial, year);
            if (tontineStock.isPresent()) {
                return tontineStock.get();
            }
        }
        if (StringUtils.hasText(saleCollector)
                && (tontineCommercial == null || !saleCollector.equalsIgnoreCase(tontineCommercial))) {
            var saleStock = stockRepository.findByArticleIdAndCommercialAndYear(articleId, saleCollector, year);
            if (saleStock.isPresent()) {
                return saleStock.get();
            }
        }
        throw new CustomValidationException(
                "Le stock tontine sorti pour cette livraison est introuvable. Annulation interrompue.");
    }

    private void putBack(TontineStock stock, int quantity, Long creditId, String creditReference,
                         TontineDelivery delivery) {
        int before = stock.getAvailableQuantity() == null ? 0 : stock.getAvailableQuantity();
        stock.restoreDeliveredQuantity(quantity);
        TontineStock saved = stockRepository.save(stock);
        stockMovementService.record(
                saved.getId(),
                creditId,
                creditReference,
                null,
                null,
                null,
                delivery.getId(),
                delivery.getReference(),
                saved.getCommercial(),
                saved.getArticleId(),
                saved.getArticleName(),
                TontineStockMovementType.TONTINE_DELIVERY_CANCEL,
                before,
                quantity,
                saved.getAvailableQuantity() == null ? before + quantity : saved.getAvailableQuantity());
    }

    private void assertRemainderStillOnAccount(TontineMember member, TontineDelivery delivery) {
        double remainder = amount(delivery.getRemainingBalance());
        if (remainder <= MONEY_EPSILON) {
            return;
        }
        Account account = accountOf(member);
        if (account == null) {
            throw new CustomValidationException(
                    "Le client n'a pas de compte pour reprendre le reliquat versé à la livraison. Annulation interrompue.");
        }
        double balance = amount(account.getAccountBalance());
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
        Account account = accountOf(member);
        account.setAccountBalance(amount(account.getAccountBalance()) - remainder);
        accountService.update(account);
        // uk1nxg7rnqtgkbc6rissq5wxq6x : un seul mouvement par livraison. Le versement
        // d'origine reste lié. Le retrait est une seconde ligne, sans ce lien, qui cite
        // la livraison dans son libellé. Plusieurs NULL sont admis par l'unicité Postgres.
        clientAccountService.recordUnlinkedMovement(
                member.getClient(), -remainder, remainderReversalLabel(delivery));
    }

    static String remainderReversalLabel(TontineDelivery delivery) {
        String reference = StringUtils.hasText(delivery.getReference())
                ? delivery.getReference().trim()
                : "id " + delivery.getId();
        return "TONTINE_DELIVERY_DEPOSIT_REVERSAL " + reference;
    }

    private void detachCollections(TontineDelivery delivery) {
        if (collectionRepository == null) {
            return;
        }
        Hibernate.initialize(delivery.getItems());
        collectionRepository.detachFromDelivery(delivery.getId());
    }

    /**
     * Retire la commande des demandes liées, sans annuler une demande encore ouverte
     * (reliquat d'une livraison partielle) ni réintégrer le magasin.
     */
    private void unlinkStockRequests(TontineDelivery delivery) {
        if (deliveryLinkRepository == null) {
            return;
        }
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
        if (session != null && session.getStatus() == TontineSessionStatus.ACTIVE) {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        } else {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
        }
        memberRepository.save(member);
        if (member.getClient() != null && member.getClient().getId() != null) {
            clientService.updateTontineStatus(member.getClient().getId(), Boolean.TRUE);
        }
    }

    private void markCancelled(TontineDelivery delivery, User user, String motif) {
        delivery.setOrderStatus(TontineDeliveryOrderStatus.CANCELLED);
        delivery.setCancelledAt(LocalDateTime.now());
        delivery.setCancelledBy(user.getUsername());
        delivery.setCancellationNote(motif);
        deliveryRepository.save(delivery);
    }

    private void publishDeliveryCancellation(TontineDelivery delivery, TontineMember member, String motif) {
        if (eventPublisher == null) {
            return;
        }
        Client client = member.getClient();
        eventPublisher.publishEvent(new TontineDeliveryCancelledEvent(
                this,
                amount(delivery.getTotalAmount()),
                delivery.getCommercialUsername(),
                client != null ? client.getFullName() : null,
                delivery.getReference(),
                motif,
                handoverDay(delivery)));
    }

    private User requireAdministrator() {
        User user = userService.getCurrentUser();
        boolean allowed = hasPermission(user, UserPermissionConstant.CANCEL_TONTINE_DELIVERY)
                || (user != null && (user.is(UserProfilConstant.ADMIN) || user.is(UserProfilConstant.SU)));
        if (!allowed) {
            throw new CustomValidationException("Vous n'avez pas le droit d'annuler cette livraison.");
        }
        return user;
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream().map(UserPermission::getName).anyMatch(permission::equals);
    }

    private static String requireReason(String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Le motif d'annulation est obligatoire.");
        }
        String trimmed = reason.trim();
        if (trimmed.length() > 1000) {
            throw new CustomValidationException("Le motif ne peut pas dépasser 1000 caractères.");
        }
        return trimmed;
    }

    private static Account accountOf(TontineMember member) {
        if (member.getClient() == null) {
            return null;
        }
        return member.getClient().getAccount();
    }

    /**
     * Une remise récente ne crée plus de recouvrement dans le rapport. On ne retire
     * un montant que si le journal le compte encore, et une seule fois.
     */
    private boolean dailyReportStillCounts(CreditTimeline timeline) {
        if (operationLogRepository == null || timeline == null || !StringUtils.hasText(timeline.getReference())) {
            return false;
        }
        String marker = "Rec: " + timeline.getReference().trim();
        long added = operationLogRepository.countEnabledContaining(OperationType.CREDIT_COLLECTION, marker);
        long reversed = operationLogRepository.countEnabledContaining(
                OperationType.CREDIT_COLLECTION_CANCEL, marker);
        return added > reversed;
    }

    private static LocalDate handoverDay(TontineDelivery delivery) {
        if (delivery.getDeliveryDate() != null) {
            return delivery.getDeliveryDate().toLocalDate();
        }
        return LocalDate.now();
    }

    private static double amount(Double value) {
        return value == null ? 0.0 : value;
    }
}
