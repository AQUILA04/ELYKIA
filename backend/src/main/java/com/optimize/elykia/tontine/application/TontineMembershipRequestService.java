package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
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
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
    private final TontinePackRepository packRepository;
    private final TontineMembershipFeeService membershipFeeService;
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
            UserService userService,
            TontinePackRepository packRepository,
            TontineMembershipFeeService membershipFeeService) {
        this.requestRepository = requestRepository;
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.collectionRepository = collectionRepository;
        this.deliveryRepository = deliveryRepository;
        this.projectedBalanceCalculator = projectedBalanceCalculator;
        this.clientService = clientService;
        this.tontineService = tontineService;
        this.userService = userService;
        this.packRepository = packRepository;
        this.membershipFeeService = membershipFeeService;
    }

    private TontinePackChoiceService choiceService;
    private TontineMembershipRequestChoiceRepository requestChoiceRepository;

    @Autowired
    public void setChoiceSupport(TontinePackChoiceService choiceService,
                                 TontineMembershipRequestChoiceRepository requestChoiceRepository) {
        this.choiceService = choiceService;
        this.requestChoiceRepository = requestChoiceRepository;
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
        return submit(clientId, sessionId, frequency, proposedAmount, notes, tontinePackId, null);
    }

    @Transactional
    public TontineMembershipRequest submit(
            Long clientId,
            Long sessionId,
            TontineMemberFrequency frequency,
            BigDecimal proposedAmount,
            String notes,
            Long tontinePackId,
            BigDecimal membershipFeeAmount) {
        return submit(clientId, sessionId, frequency, proposedAmount, notes, tontinePackId,
                membershipFeeAmount, null);
    }

    @Transactional
    public TontineMembershipRequest submit(
            Long clientId,
            Long sessionId,
            TontineMemberFrequency frequency,
            BigDecimal proposedAmount,
            String notes,
            Long tontinePackId,
            BigDecimal membershipFeeAmount,
            List<TontinePackDtos.PackChoiceRequest> packChoices) {
        if (clientId == null) {
            throw new CustomValidationException("Client obligatoire.");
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
        membershipFeeService.assertNoUnsettledPayment(client.getId(), session.getId());

        BigDecimal stake = resolveRequestedStake(session, client, tontinePackId, proposedAmount);
        Map<Long, Long> chosen = validateRequestChoices(tontinePackId, packChoices);

        TontineMembershipRequest request = new TontineMembershipRequest();
        Long agencyId = session.getAgencyId() != null ? session.getAgencyId()
                : AgencyContext.getCurrentAgencyId() != null ? AgencyContext.getCurrentAgencyId() : client.getAgencyId();
        request.setAgencyId(com.optimize.common.securities.security.agency.AgencyWriteAccess.requireAgency(agencyId));
        request.setClientId(client.getId());
        request.setTontineSessionId(session.getId());
        request.setFrequency(frequency != null ? frequency : TontineMemberFrequency.DAILY);
        request.setProposedAmount(stake);
        request.setNotes(StringUtils.hasText(notes) ? notes.trim() : null);
        request.setStatus(TontineRequestStatus.PENDING);
        request.setRequestedAt(LocalDateTime.now(clock));
        request.setTontinePackId(tontinePackId);
        membershipFeeService.attachCustomerFeeOnSubmit(request, session, membershipFeeAmount);
        try {
            TontineMembershipRequest saved = requestRepository.save(request);
            saveRequestChoices(saved.getId(), chosen);
            if (notifier != null && tontinePackId != null) {
                notifier.adhesionRequestWithPack(saved.getId(), client.getFullName());
            }
            return saved;
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            String detail = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage();
            if (detail != null && detail.contains("uk_tontine_membership_req_pending")) {
                throw new CustomValidationException("Une demande d'adhésion est déjà en cours pour cette session.");
            }
            throw ex;
        }
    }

    public boolean hasPendingRequest(Long clientId, Long sessionId) {
        return clientId != null && sessionId != null
                && requestRepository.existsByClientIdAndTontineSessionIdAndStatus(
                        clientId, sessionId, TontineRequestStatus.PENDING);
    }

    public java.util.Optional<TontineMembershipRequest> findPendingRequest(Long clientId, Long sessionId) {
        if (clientId == null || sessionId == null) {
            return java.util.Optional.empty();
        }
        return requestRepository.findFirstByClientIdAndTontineSessionIdAndStatusOrderByRequestedAtDesc(
                clientId, sessionId, TontineRequestStatus.PENDING);
    }

        static final String VALIDATE_PERMISSION = "ROLE_TONTINE_MEMBERSHIP_VALIDATE";

    private TontineNotifier notifier;

    @org.springframework.beans.factory.annotation.Autowired
    public void setNotifier(TontineNotifier notifier) {
        this.notifier = notifier;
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
        assertMayDecide(decider, request);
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

            BigDecimal stake = request.getProposedAmount();
            if (request.getTontinePackId() != null) {
                stake = requirePackStake(request.getTontineSessionId(), client, request.getTontinePackId(), stake);
            }

            TontineMemberDto memberDto = new TontineMemberDto();
            memberDto.setClientId(request.getClientId());
            memberDto.setSessionId(request.getTontineSessionId());
            memberDto.setFrequency(request.getFrequency());
            memberDto.setAmount(TontineMoney.toDouble(stake));
            memberDto.setNotes(request.getNotes());
            memberDto.setTontinePackId(request.getTontinePackId());
            memberDto.setPackChoices(requestedChoices(request));

            membershipFeeService.assertCustomerFeeReadyForApproval(request);

            TontineMemberRespDto created = tontineService.registerMember(
                    memberDto, TontineMemberRegistrationSource.CUSTOMER_SPACE);
            membershipFeeService.collectDeclaredFeeOnApproval(
                    request,
                    tontineService.getById(created.id()),
                    assignedCommercialUsername.trim());

            request.setStatus(TontineRequestStatus.APPROVED);
            request.setAssignedCommercialUsername(assignedCommercialUsername.trim());
            request.setCreatedMemberId(created.id());
        } else {
            if (!StringUtils.hasText(decisionNote)) {
                throw new CustomValidationException("Indiquez le motif du refus.");
            }
            request.setStatus(TontineRequestStatus.REJECTED);
            membershipFeeService.onRequestClosedWithoutMember(
                    request, "Demande refusée après paiement du droit d'entrée.");
        }

        request.setDecidedBy(deciderUsername);
        request.setDecidedAt(LocalDateTime.now(clock));
        request.setDecisionNote(StringUtils.hasText(decisionNote) ? decisionNote.trim() : null);
        if (notifier != null) {
            notifier.adhesionRequestDecided(requestId);
        }
        return requestRepository.save(request);
    }

    /**
     * Droits v3.0 : jamais le chef de recouvrement ; un commercial seulement s'il est habilité, et pour ses clients.
     */
    private void assertMayDecide(User decider, TontineMembershipRequest request) {
        if (TontineEnrolmentActors.isRecoveryManagerOnly(decider)) {
            throw new CustomValidationException("Le chef de recouvrement ne valide pas les demandes d'adhésion.");
        }
        if (!CollectorAudienceSecurity.isPromoterOnly(decider)) {
            return;
        }
        boolean authorised = org.springframework.security.core.context.SecurityContextHolder.getContext()
                .getAuthentication().getAuthorities().stream()
                .anyMatch(a -> VALIDATE_PERMISSION.equals(a.getAuthority()));
        Client client = clientService.getById(request.getClientId());
        if (!authorised || !CollectorAudienceSecurity.matchesTontineCollector(decider, client.getTontineCollector())) {
            throw new CustomValidationException("Vous n'êtes pas habilité à traiter cette demande d'adhésion.");
        }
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
    public Page<MembershipRequestView> searchViews(
            Long agencyId,
            TontineRequestStatus status,
            Long sessionId,
            Pageable pageable) {
        return search(agencyId, status, sessionId, pageable).map(this::toView);
    }

    public MembershipRequestView toView(TontineMembershipRequest request) {
        Client client = clientService.getById(request.getClientId());
        String clientName = client != null ? client.getFullName() : null;
        String packName = null;
        if (request.getTontinePackId() != null) {
            packName = packRepository.findById(request.getTontinePackId())
                    .map(TontinePack::getName)
                    .orElse(null);
        }
        TontineMembershipFeePayment feePayment =
                membershipFeeService.findOpenPayment(request.getId()).orElse(null);
        return new MembershipRequestView(
                request.getId(),
                request.getAgencyId(),
                request.getClientId(),
                clientName,
                request.getTontineSessionId(),
                request.getFrequency() != null ? request.getFrequency().name() : null,
                request.getProposedAmount(),
                request.getNotes(),
                request.getStatus() != null ? request.getStatus().name() : null,
                request.getAssignedCommercialUsername(),
                request.getCreatedMemberId(),
                request.getRequestedAt(),
                request.getDecidedBy(),
                request.getDecidedAt(),
                request.getDecisionNote(),
                request.getTontinePackId(),
                packName,
                "CUSTOMER_SPACE",
                TontineMoney.of(request.getMembershipFeeAmount()),
                request.getMembershipFeeStatus() != null ? request.getMembershipFeeStatus().name() : null,
                feePayment != null ? feePayment.getId() : null,
                feePayment != null ? feePayment.getMobileMoneyPhone() : null,
                feePayment != null ? feePayment.getMobileMoneyReference() : null,
                requestSlots(request));
    }

    private Map<Long, Long> validateRequestChoices(Long packId, List<TontinePackDtos.PackChoiceRequest> requested) {
        if (requested == null || requested.isEmpty()) {
            return Map.of();
        }
        if (packId == null) {
            throw new CustomValidationException("Des choix d'articles sont envoyés sans pack.");
        }
        choiceService.assertChoicesTargetPacks(List.of(packId), requested);
        TontinePack pack = packRepository.findById(packId)
                .orElseThrow(() -> new ResourceNotFoundException("Pack tontine introuvable."));
        return choiceService.validate(pack, requested);
    }

    private void saveRequestChoices(Long requestId, Map<Long, Long> chosen) {
        chosen.forEach((itemId, articleId) -> {
            TontineMembershipRequestChoice choice = new TontineMembershipRequestChoice();
            choice.setRequestId(requestId);
            choice.setTontinePackItemId(itemId);
            choice.setChosenArticleId(articleId);
            requestChoiceRepository.save(choice);
        });
    }

    private List<TontinePackDtos.PackChoiceRequest> requestedChoices(TontineMembershipRequest request) {
        if (requestChoiceRepository == null || request.getTontinePackId() == null) {
            return List.of();
        }
        return requestChoiceRepository.findByRequestId(request.getId()).stream()
                .map(c -> new TontinePackDtos.PackChoiceRequest(
                        request.getTontinePackId(), c.getTontinePackItemId(), c.getChosenArticleId()))
                .toList();
    }

    /** Composition demandée, défauts compris : ce que le décideur voit et que le membre recevra. */
    public List<TontinePackDtos.PackSlotView> requestSlots(TontineMembershipRequest request) {
        if (choiceService == null || request.getTontinePackId() == null) {
            return List.of();
        }
        return packRepository.findById(request.getTontinePackId())
                .map(pack -> choiceService.previewSlots(pack, requestedChoices(request).stream()
                        .collect(Collectors.toMap(TontinePackDtos.PackChoiceRequest::packItemId,
                                TontinePackDtos.PackChoiceRequest::articleId, (a, b) -> b))))
                .orElse(List.of());
    }

    private BigDecimal resolveRequestedStake(
            TontineSession session, Client client, Long tontinePackId, BigDecimal proposedAmount) {
        if (tontinePackId == null) {
            BigDecimal stake = TontineMoney.of(proposedAmount);
            TontineStakeRules.requireMinimumDailyStake(stake);
            return stake;
        }
        return requirePackStake(session.getId(), client, tontinePackId, proposedAmount);
    }

    private BigDecimal requirePackStake(Long sessionId, Client client, Long packId, BigDecimal declaredStake) {
        TontinePack pack = packRepository.findById(packId)
                .orElseThrow(() -> new ResourceNotFoundException("Pack tontine introuvable."));
        if (pack.getStatus() != TontinePackStatus.PUBLISHED) {
            throw new CustomValidationException("Le pack « " + pack.getName() + " » n'est pas ouvert aux adhésions.");
        }
        if (!pack.getTontineSessionId().equals(sessionId)) {
            throw new CustomValidationException("Ce pack appartient à une autre édition de tontine.");
        }
        Long agencyId = client.getAgencyId();
        if (!pack.isAvailableForAgency(agencyId)) {
            throw new CustomValidationException("Ce pack n'est pas disponible dans l'agence du client.");
        }
        BigDecimal packStake = TontineMoney.of(pack.getAssociatedDailyStake());
        if (!TontineMoney.isPositive(packStake)) {
            throw new CustomValidationException("La mise du pack « " + pack.getName() + " » n'est pas configurée.");
        }
        if (declaredStake != null && TontineMoney.of(declaredStake).compareTo(packStake) != 0) {
            throw new CustomValidationException(
                    "La mise du pack « " + pack.getName() + " » est de "
                            + packStake.stripTrailingZeros().toPlainString() + " FCFA.");
        }
        return packStake;
    }

    public record MembershipRequestView(
            Long id,
            Long agencyId,
            Long clientId,
            String clientName,
            Long tontineSessionId,
            String frequency,
            BigDecimal proposedAmount,
            String notes,
            String status,
            String assignedCommercialUsername,
            Long createdMemberId,
            LocalDateTime requestedAt,
            String decidedBy,
            LocalDateTime decidedAt,
            String decisionNote,
            Long tontinePackId,
            String packName,
            String source,
            BigDecimal membershipFeeAmount,
            String membershipFeeStatus,
            Long membershipFeePaymentId,
            String membershipFeePhone,
            String membershipFeeReference,
            List<TontinePackDtos.PackSlotView> packSlots) {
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
