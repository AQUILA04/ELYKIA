package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.*;
import com.optimize.elykia.tontine.web.dto.TontineMemberDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberRespDto;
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
import java.util.List;

/**
 * Lot 10 (§5.11 q. 15) : libre-service espace client (relevé membre et demande d'adhésion)
 * et validation back-office par SEC / CR / GES avec attribution du commercial initiateur.
 */
@Service
public class TontineMembershipRequestService {

    private final TontineMembershipRequestRepository requestRepository;
    private final TontineSessionRepository sessionRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineCollectionRepository collectionRepository;
    private final TontineDeliveryRepository deliveryRepository;
    private final TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private final ClientService clientService;
    private final TontineService tontineService;
    private final UserService userService;
    private Clock clock = Clock.systemDefaultZone();

    @Autowired
    public TontineMembershipRequestService(
            TontineMembershipRequestRepository requestRepository,
            TontineSessionRepository sessionRepository,
            TontineMemberRepository memberRepository,
            TontineCollectionRepository collectionRepository,
            TontineDeliveryRepository deliveryRepository,
            TontineProjectedBalanceCalculator projectedBalanceCalculator,
            ClientService clientService,
            TontineService tontineService,
            UserService userService) {
        this.requestRepository = requestRepository;
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.collectionRepository = collectionRepository;
        this.deliveryRepository = deliveryRepository;
        this.projectedBalanceCalculator = projectedBalanceCalculator;
        this.clientService = clientService;
        this.tontineService = tontineService;
        this.userService = userService;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public TontineMembershipRequest submit(
            Long clientId,
            Long sessionId,
            TontineMemberFrequency frequency,
            BigDecimal proposedAmount,
            String notes) {
        return submit(clientId, sessionId, frequency, proposedAmount, notes, null);
    }

    @Transactional
    public TontineMembershipRequest submit(
            Long clientId,
            Long sessionId,
            TontineMemberFrequency frequency,
            BigDecimal proposedAmount,
            String notes,
            Long tontinePackId) {
        if (clientId == null) {
            throw new CustomValidationException("Client obligatoire.");
        }
        if (!TontineMoney.isPositive(proposedAmount)) {
            throw new CustomValidationException("La mise proposée doit être strictement positive.");
        }
        Client client = clientService.getById(clientId);
        client.requireActiveForNewOperation();
        TontineSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session de tontine introuvable."));

        if (session.getStatus() != TontineSessionStatus.ACTIVE) {
            throw new CustomValidationException("La session « " + session.getName() + " » n'accepte plus de nouvelles adhésions.");
        }
        LocalDate end = session.effectiveEndDate();
        if (end != null && LocalDate.now(clock).isAfter(end)) {
            throw new CustomValidationException("La session « " + session.getName() + " » est arrivée à échéance.");
        }
        if (memberRepository.findByTontineSession_IdAndClient_IdAndState(session.getId(), client.getId(), State.ENABLED).isPresent()) {
            throw new CustomValidationException("Vous êtes déjà membre de la session « " + session.getName() + " ».");
        }
        if (requestRepository.existsByClientIdAndTontineSessionIdAndStatus(
                client.getId(), session.getId(), TontineRequestStatus.PENDING)) {
            throw new CustomValidationException("Une demande d'adhésion est déjà en cours pour cette session.");
        }

        TontineMembershipRequest request = new TontineMembershipRequest();
        Long agencyId = session.getAgencyId() != null ? session.getAgencyId() : client.getAgencyId();
        request.setAgencyId(com.optimize.common.securities.security.agency.AgencyWriteAccess.requireAgency(agencyId));
        request.setClientId(client.getId());
        request.setTontineSessionId(session.getId());
        request.setFrequency(frequency != null ? frequency : TontineMemberFrequency.DAILY);
        request.setProposedAmount(TontineMoney.of(proposedAmount));
        request.setNotes(StringUtils.hasText(notes) ? notes.trim() : null);
        request.setStatus(TontineRequestStatus.PENDING);
        request.setRequestedAt(LocalDateTime.now(clock));
        request.setTontinePackId(tontinePackId);
        return requestRepository.save(request);
    }

    @Transactional
    public TontineMembershipRequest decide(
            Long requestId,
            boolean approve,
            String assignedCommercialUsername,
            String decisionNote) {
        TontineMembershipRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'adhésion introuvable."));
        assertAgencyAccess(request.getAgencyId());
        if (request.getStatus() != TontineRequestStatus.PENDING) {
            throw new CustomValidationException("Cette demande d'adhésion a déjà été traitée.");
        }

        User decider = userService.getCurrentUser();
        String deciderUsername = decider != null && StringUtils.hasText(decider.getUsername())
                ? decider.getUsername() : "system";

        if (approve) {
            if (!StringUtils.hasText(assignedCommercialUsername)) {
                throw new CustomValidationException("Sélectionnez le commercial initiateur à attribuer au membre.");
            }
            Client client = clientService.getById(request.getClientId());
            if (!StringUtils.hasText(client.getTontineCollector())) {
                client.setTontineCollector(assignedCommercialUsername.trim());
                clientService.update(client);
            }

            TontineMemberDto memberDto = new TontineMemberDto();
            memberDto.setClientId(request.getClientId());
            memberDto.setSessionId(request.getTontineSessionId());
            memberDto.setFrequency(request.getFrequency());
            memberDto.setAmount(TontineMoney.toDouble(request.getProposedAmount()));
            memberDto.setNotes(request.getNotes());
            memberDto.setTontinePackId(request.getTontinePackId());

            TontineMemberRespDto created = tontineService.registerMember(
                    memberDto, TontineMemberRegistrationSource.CUSTOMER_SPACE);

            request.setStatus(TontineRequestStatus.APPROVED);
            request.setAssignedCommercialUsername(assignedCommercialUsername.trim());
            request.setCreatedMemberId(created.id());
        } else {
            if (!StringUtils.hasText(decisionNote)) {
                throw new CustomValidationException("Indiquez le motif du refus.");
            }
            request.setStatus(TontineRequestStatus.REJECTED);
        }

        request.setDecidedBy(deciderUsername);
        request.setDecidedAt(LocalDateTime.now(clock));
        request.setDecisionNote(StringUtils.hasText(decisionNote) ? decisionNote.trim() : null);
        return requestRepository.save(request);
    }

    @Transactional(readOnly = true)
    public Page<TontineMembershipRequest> search(
            Long agencyId,
            TontineRequestStatus status,
            Long sessionId,
            Pageable pageable) {
        Long effectiveAgency = agencyId != null ? agencyId : AgencyContext.getCurrentAgencyId();
        return requestRepository.search(effectiveAgency, status, sessionId, pageable);
    }

    @Transactional(readOnly = true)
    public ClientTontineStatement getClientStatement(Long clientId, Long sessionId) {
        Client client = clientService.getById(clientId);
        List<TontineMember> memberships = memberRepository.findByClient_IdAndStateOrderByRegistrationDateDesc(
                client.getId(), State.ENABLED);
        if (sessionId != null) {
            memberships = memberships.stream()
                    .filter(m -> m.getTontineSession() != null && sessionId.equals(m.getTontineSession().getId()))
                    .toList();
        }
        List<MemberStatementItem> items = memberships.stream().map(member -> {
            List<CollectionStatementLine> lines = collectionRepository
                    .findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(member.getId(), State.ENABLED)
                    .stream()
                    .map(c -> new CollectionStatementLine(
                            c.getId(),
                            c.getReference(),
                            c.getAuthenticityCode(),
                            c.getCotisationDate() != null ? c.getCotisationDate() : c.getCollectionDate().toLocalDate(),
                            c.getReceivedOn() != null ? c.getReceivedOn() : c.getCollectionDate().toLocalDate(),
                            TontineMoney.of(c.getAmount()),
                            TontineMoney.of(c.getSocietyShareAmount()),
                            c.getCommercialUsername(),
                            Boolean.TRUE.equals(c.getBalanceTopUp())))
                    .toList();
            TontineDelivery delivery = deliveryRepository.findByTontineMemberId(member.getId()).orElse(null);
            BigDecimal ceiling = projectedBalanceCalculator.projectExact(member, LocalDate.now(clock));
            OrderStatementSummary orderSummary = delivery == null ? null : new OrderStatementSummary(
                    delivery.getId(),
                    delivery.getReference(),
                    delivery.getAuthenticityCode(),
                    member.getDeliveryStatus().name(),
                    TontineMoney.of(delivery.getTotalAmount()),
                    TontineMoney.of(delivery.getRemainingBalance()),
                    delivery.getPlannedDeliveryDate(),
                    delivery.getDeliveryDate());
            return new MemberStatementItem(
                    member.getId(),
                    member.getTontineSession().getId(),
                    member.getTontineSession().getName(),
                    member.getTontineSession().getStatus().name(),
                    member.getDeliveryStatus().name(),
                    TontineMoney.of(member.getAmount()),
                    TontineMoney.of(member.getTotalContribution()),
                    TontineMoney.of(member.getSocietyShare()),
                    TontineMoney.of(member.getAvailableContribution()),
                    ceiling,
                    lines,
                    orderSummary);
        }).toList();

        List<TontineMembershipRequest> pendingRequests = requestRepository.findByClientIdOrderByRequestedAtDesc(client.getId());
        return new ClientTontineStatement(client.getId(), client.getFullName(), items, pendingRequests);
    }

    private void assertAgencyAccess(Long entityAgencyId) {
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (currentAgency != null && entityAgencyId != null && !currentAgency.equals(entityAgencyId)) {
            throw new CustomValidationException("Cette demande d'adhésion n'appartient pas à votre agence.");
        }
    }

    public record CollectionStatementLine(
            Long id,
            String reference,
            String authenticityCode,
            LocalDate cotisationDate,
            LocalDate receivedOn,
            BigDecimal amount,
            BigDecimal societyShareAmount,
            String commercialUsername,
            boolean balanceTopUp) {
    }

    public record OrderStatementSummary(
            Long deliveryId,
            String reference,
            String authenticityCode,
            String status,
            BigDecimal totalAmount,
            BigDecimal remainingBalance,
            LocalDate plannedDeliveryDate,
            LocalDateTime deliveryDate) {
    }

    public record MemberStatementItem(
            Long memberId,
            Long sessionId,
            String sessionName,
            String sessionStatus,
            String deliveryStatus,
            BigDecimal dailyStake,
            BigDecimal totalContribution,
            BigDecimal societyShare,
            BigDecimal availableContribution,
            BigDecimal orderCeiling,
            List<CollectionStatementLine> collections,
            OrderStatementSummary order) {
    }

    public record ClientTontineStatement(
            Long clientId,
            String clientName,
            List<MemberStatementItem> memberships,
            List<TontineMembershipRequest> membershipRequests) {
    }
}
