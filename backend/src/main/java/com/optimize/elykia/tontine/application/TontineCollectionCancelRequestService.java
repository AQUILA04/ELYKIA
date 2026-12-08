package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.CommercialCashDayPort;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionCancelRequestRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Lot 5 (§5.4 q. 5, K5 & K6) : circuit de demande d'annulation d'une collecte.
 * Le commercial demande (motif obligatoire) ; GES/CR/SEC consultent en lecture seule ;
 * l'administrateur seul approuve ou refuse. L'annulation est permise même après versement
 * (ligne négative au registre Finance -> surplus/avoir commercial), mais refusée si elle
 * laisse une commande validée sans couverture.
 */
@Service
public class TontineCollectionCancelRequestService {

    private final TontineCollectionCancelRequestRepository requestRepository;
    private final TontineCollectionRepository collectionRepository;
    private final TontineDeliveryRepository deliveryRepository;
    private final TontineService tontineService;
    private final UserService userService;
    private CommercialCashDayPort commercialCashDayPort;
    private Clock clock = Clock.systemDefaultZone();

    @Autowired
    public TontineCollectionCancelRequestService(
            TontineCollectionCancelRequestRepository requestRepository,
            TontineCollectionRepository collectionRepository,
            TontineDeliveryRepository deliveryRepository,
            TontineService tontineService,
            UserService userService) {
        this.requestRepository = requestRepository;
        this.collectionRepository = collectionRepository;
        this.deliveryRepository = deliveryRepository;
        this.tontineService = tontineService;
        this.userService = userService;
    }

    @Autowired(required = false)
    public void setCommercialCashDayPort(CommercialCashDayPort commercialCashDayPort) {
        this.commercialCashDayPort = commercialCashDayPort;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public TontineCollectionCancelRequest requestCancellation(
            Long collectionId,
            String reason,
            String attachmentUrl) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour demander l'annulation d'une collecte.");
        }
        TontineCollection collection = collectionRepository.findById(collectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Collecte introuvable."));
        if (State.DELETED.equals(collection.getState())) {
            throw new CustomValidationException("Cette collecte est déjà annulée.");
        }
        if (requestRepository.existsByTontineCollectionIdAndStatus(collection.getId(), TontineRequestStatus.PENDING)) {
            throw new CustomValidationException("Une demande d'annulation est déjà en attente pour cette collecte.");
        }

        TontineMember member = collection.getTontineMember();
        TontineSession session = member != null ? member.getTontineSession() : null;
        Long agencyId = session != null && session.getAgencyId() != null
                ? session.getAgencyId()
                : AgencyContext.getCurrentAgencyId();
        assertAgencyAccess(agencyId);

        User caller = userService.getCurrentUser();
        if (CollectorAudienceSecurity.isPromoterOnly(caller)) {
            if (!StringUtils.hasText(collection.getCommercialUsername())
                    || !collection.getCommercialUsername().trim().equalsIgnoreCase(caller.getUsername())) {
                throw new CustomValidationException("Un commercial ne peut demander l'annulation que de ses propres collectes.");
            }
        }

        // Contrôle K6 dès la demande : une collecte qui découvrirait une commande validée est refusée.
        assertDoesNotUncoverValidatedOrder(member, collection);

        LocalDate cotisationDate = collection.getCotisationDate() != null
                ? collection.getCotisationDate()
                : (collection.getCollectionDate() != null ? collection.getCollectionDate().toLocalDate() : LocalDate.now(clock));
        LocalDate receivedOn = collection.getReceivedOn() != null
                ? collection.getReceivedOn()
                : (collection.getOperationDate() != null ? collection.getOperationDate().toLocalDate() : cotisationDate);

        boolean alreadyDeposited = false;
        String depositReference = null;
        if (commercialCashDayPort != null && StringUtils.hasText(collection.getCommercialUsername())) {
            var dayAmounts = commercialCashDayPort.amounts(collection.getCommercialUsername(), receivedOn);
            if (dayAmounts != null && dayAmounts.deposited() != null && dayAmounts.deposited().signum() > 0) {
                alreadyDeposited = true;
                depositReference = "VERS-" + collection.getCommercialUsername() + "-" + receivedOn;
            }
        }

        TontineCollectionCancelRequest request = new TontineCollectionCancelRequest();
        request.setAgencyId(agencyId);
        request.setTontineCollectionId(collection.getId());
        request.setTontineMemberId(member.getId());
        request.setCommercialUsername(collection.getCommercialUsername());
        request.setAmount(TontineMoney.of(collection.getAmount()));
        request.setCotisationDate(cotisationDate);
        request.setReceivedOn(receivedOn);
        request.setAlreadyDeposited(alreadyDeposited);
        request.setDepositReference(depositReference);
        request.setReason(reason.trim());
        request.setAttachmentUrl(StringUtils.hasText(attachmentUrl) ? attachmentUrl.trim() : null);
        request.setStatus(TontineRequestStatus.PENDING);
        request.setRequestedBy(caller != null && StringUtils.hasText(caller.getUsername()) ? caller.getUsername() : "system");
        request.setRequestedAt(LocalDateTime.now(clock));
        return requestRepository.save(request);
    }

    @Transactional
    public TontineCollectionCancelRequest decide(Long requestId, boolean approve, String decisionNote) {
        TontineCollectionCancelRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'annulation introuvable."));
        assertAgencyAccess(request.getAgencyId());
        if (request.getStatus() != TontineRequestStatus.PENDING) {
            throw new CustomValidationException("Cette demande d'annulation a déjà été décidée.");
        }

        User decider = userService.getCurrentUser();
        String deciderUsername = decider != null && StringUtils.hasText(decider.getUsername())
                ? decider.getUsername()
                : "system";

        if (approve) {
            TontineCollection collection = collectionRepository.findById(request.getTontineCollectionId())
                    .orElseThrow(() -> new ResourceNotFoundException("Collecte introuvable."));
            assertDoesNotUncoverValidatedOrder(collection.getTontineMember(), collection);
            // Exécute la contre-passation réelle : rejoue le membre, vérifie K6, publie TontineCollectionCancelledEvent.
            tontineService.cancelCollection(request.getTontineCollectionId());
            request.setStatus(TontineRequestStatus.APPROVED);
        } else {
            if (!StringUtils.hasText(decisionNote)) {
                throw new CustomValidationException("Indiquez un motif pour refuser la demande d'annulation.");
            }
            request.setStatus(TontineRequestStatus.REJECTED);
        }
        request.setDecidedBy(deciderUsername);
        request.setDecidedAt(LocalDateTime.now(clock));
        request.setDecisionNote(StringUtils.hasText(decisionNote) ? decisionNote.trim() : null);
        return requestRepository.save(request);
    }

    @Transactional(readOnly = true)
    public Page<TontineCollectionCancelRequest> search(
            Long agencyId,
            TontineRequestStatus status,
            String commercial,
            Pageable pageable) {
        Long effectiveAgency = agencyId != null ? agencyId : AgencyContext.getCurrentAgencyId();
        String commercialFilter = StringUtils.hasText(commercial) ? commercial.trim() : null;
        return requestRepository.search(effectiveAgency, status, commercialFilter, pageable);
    }

    void assertDoesNotUncoverValidatedOrder(TontineMember member, TontineCollection collection) {
        if (member == null) {
            return;
        }
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED
                || member.getDeliveryStatus() == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
            throw new CustomValidationException(
                    "Impossible d'annuler une collecte d'un membre déjà livré ou soldé.");
        }
        if (!member.getDeliveryStatus().isReadyOrValidated()) {
            return;
        }
        TontineDelivery delivery = deliveryRepository.findByTontineMemberId(member.getId()).orElse(null);
        if (delivery == null) {
            return;
        }
        BigDecimal orderTotal = TontineMoney.of(delivery.getTotalAmount());
        BigDecimal currentAvailable = TontineMoney.of(member.getAvailableContribution());
        BigDecimal collectionNet = TontineMoney.maxZero(TontineMoney.subtract(
                TontineMoney.of(collection.getAmount()), TontineMoney.of(collection.getSocietyShareAmount())));
        BigDecimal balanceAfter = TontineMoney.maxZero(TontineMoney.subtract(currentAvailable, collectionNet));
        if (TontineMoney.exceeds(orderTotal, balanceAfter)) {
            BigDecimal gap = TontineMoney.subtract(orderTotal, balanceAfter);
            throw new CustomValidationException(String.format(
                    "Annulation impossible : commande validée de %s F, solde après annulation %s F (écart %s F). Ramenez d'abord la commande au solde.",
                    TontineMoney.formatFcfa(orderTotal),
                    TontineMoney.formatFcfa(balanceAfter),
                    TontineMoney.formatFcfa(gap)));
        }
    }

    private void assertAgencyAccess(Long entityAgencyId) {
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (currentAgency != null && entityAgencyId != null && !currentAgency.equals(entityAgencyId)) {
            throw new CustomValidationException("Cette demande d'annulation n'appartient pas à votre agence.");
        }
    }
}
