package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberSettlementRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Lot 4 (§5.5 q. 2, K18) : solde sans livraison ({@code SETTLED_NO_DELIVERY}).
 * GES/ADM décide avec un motif obligatoire : la part société due est retenue (règle V3),
 * le solde net est ajouté au compte client par un mouvement {@link ClientAccountMovement}
 * adossé à une pièce de trésorerie, et la session peut se solder dès que tous les membres
 * sont dans un état terminal.
 */
@Service
public class TontineMemberSettlementService {

    private final TontineMemberRepository memberRepository;
    private final TontineDeliveryRepository deliveryRepository;
    private final TontineMemberSettlementRepository settlementRepository;
    private final AccountService accountService;
    private final ClientAccountService clientAccountService;
    private final ClientService clientService;
    private final UserService userService;
    private final TontineSessionClosureService closureService;
    private Clock clock = Clock.systemDefaultZone();

    @Autowired
    public TontineMemberSettlementService(
            TontineMemberRepository memberRepository,
            TontineDeliveryRepository deliveryRepository,
            TontineMemberSettlementRepository settlementRepository,
            AccountService accountService,
            ClientAccountService clientAccountService,
            ClientService clientService,
            UserService userService,
            TontineSessionClosureService closureService) {
        this.memberRepository = memberRepository;
        this.deliveryRepository = deliveryRepository;
        this.settlementRepository = settlementRepository;
        this.accountService = accountService;
        this.clientAccountService = clientAccountService;
        this.clientService = clientService;
        this.userService = userService;
        this.closureService = closureService;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public TontineMemberSettlement settleWithoutDelivery(Long memberId, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour solder un membre sans livraison.");
        }
        TontineMember member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine introuvable."));

        TontineSession session = member.getTontineSession();
        if (session == null) {
            throw new CustomValidationException("Session associée au membre introuvable.");
        }
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (currentAgency != null && session.getAgencyId() != null && !currentAgency.equals(session.getAgencyId())) {
            throw new CustomValidationException("Ce membre n'appartient pas à votre agence.");
        }
        if (session.getStatus() == TontineSessionStatus.ENDED) {
            throw new CustomValidationException("La session est déjà soldée.");
        }
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED) {
            throw new CustomValidationException("Ce membre a déjà reçu sa livraison.");
        }
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY
                || settlementRepository.existsByTontineMemberId(member.getId())) {
            throw new CustomValidationException("Ce membre est déjà soldé sans livraison.");
        }
        if (deliveryRepository.findByTontineMemberId(member.getId()).isPresent()) {
            throw new CustomValidationException(
                    "Une commande existe déjà pour ce membre : annulez ou livrez la commande avant de solder sans livraison.");
        }

        BigDecimal gross = TontineMoney.of(member.getTotalContribution());
        BigDecimal societyShare = TontineMoney.of(member.getSocietyShare());
        BigDecimal netCredited = TontineMoney.maxZero(TontineMoney.subtract(gross, societyShare));

        String reference = "SOLDE-" + session.getId() + "-" + member.getId();
        String voucherRef = "VT-TONTINE-" + session.getId() + "-" + member.getId();
        User actor = userService.getCurrentUser();
        String actorUsername = actor != null && StringUtils.hasText(actor.getUsername()) ? actor.getUsername() : "system";

        TontineMemberSettlement settlement = new TontineMemberSettlement();
        settlement.setAgencyId(session.getAgencyId());
        settlement.setTontineMemberId(member.getId());
        settlement.setTontineSessionId(session.getId());
        settlement.setClientId(member.getClient().getId());
        settlement.setCommercialUsername(member.getClient().getTontineCollector() != null
                ? member.getClient().getTontineCollector()
                : member.getClient().getCollector());
        settlement.setGrossContribution(gross);
        settlement.setSocietyShareRetained(societyShare);
        settlement.setNetCredited(netCredited);
        settlement.setReason(reason.trim());
        settlement.setReference(reference);
        settlement.setTreasuryVoucherReference(voucherRef);
        settlement.setDecidedBy(actorUsername);
        settlement.setDecidedAt(LocalDateTime.now(clock));
        settlement = settlementRepository.save(settlement);

        if (TontineMoney.isPositive(netCredited)) {
            Account account = member.getClient().getAccount();
            if (account == null) {
                throw new CustomValidationException("Le client n'a pas de compte pour créditer son solde net.");
            }
            BigDecimal updatedBalance = TontineMoney.add(TontineMoney.of(account.getAccountBalance()), netCredited);
            account.setAccountBalance(TontineMoney.toDouble(updatedBalance));
            accountService.update(account);

            ClientAccountMovement movement = clientAccountService.recordMovement(
                    member.getClient(),
                    netCredited,
                    "TONTINE_SETTLEMENT_DEPOSIT",
                    null,
                    reference,
                    voucherRef,
                    settlement.getId());
            settlement.setClientAccountMovementId(movement.getId());
            settlement = settlementRepository.save(settlement);
        }

        member.setDeliveryStatus(TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY);
        memberRepository.save(member);

        if (memberRepository.countOtherOpenMemberships(member.getClient().getId(), member.getId()) == 0) {
            clientService.updateTontineStatus(member.getClient().getId(), Boolean.FALSE);
        }

        closureService.markEndedIfAllTerminal(session.getId());
        return settlement;
    }
}
