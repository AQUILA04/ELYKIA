package com.optimize.elykia.customer.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.sale.web.dto.OrderDto;
import com.optimize.elykia.sale.web.dto.OrderItemDto;
import com.optimize.elykia.customer.web.dto.CustomerActivityDto;
import com.optimize.elykia.customer.web.dto.CustomerAdhesionDeclarationRequest;
import com.optimize.elykia.customer.web.dto.CustomerArticleDto;
import com.optimize.elykia.customer.web.dto.CustomerArticleTypeDto;
import com.optimize.elykia.customer.web.dto.CustomerAutomaticPaymentDto;
import com.optimize.elykia.customer.web.dto.CustomerDashboardDto;
import com.optimize.elykia.customer.web.dto.CustomerMobileMoneyRecipientDto;
import com.optimize.elykia.customer.web.dto.CustomerMobileMoneyRequest;
import com.optimize.elykia.customer.web.dto.CustomerOnboardingStatusDto;
import com.optimize.elykia.customer.web.dto.CustomerOrderRequest;
import com.optimize.elykia.customer.web.dto.CustomerOrderResponse;
import com.optimize.elykia.customer.web.dto.CustomerPurchaseDto;
import com.optimize.elykia.customer.web.dto.CustomerPurchaseItemDto;
import com.optimize.elykia.customer.web.dto.CustomerRecoveryDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineContributionDetailDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineContributionSummaryDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineInitialPaymentRequest;
import com.optimize.elykia.customer.web.dto.CustomerTontineJoinRequest;
import com.optimize.elykia.customer.web.dto.CustomerTontineJoinResponse;
import com.optimize.elykia.customer.web.dto.CustomerTontineMobileMoneyRequest;
import com.optimize.elykia.customer.web.dto.CustomerTontineMonthlySummaryDto;
import com.optimize.elykia.customer.web.dto.CustomerTontinePaymentDto;
import com.optimize.elykia.customer.web.dto.CustomerTontinePaymentPageDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineSessionDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.customer.domain.CustomerMobileMoneySubmission;
import com.optimize.elykia.customer.domain.CustomerPaymentProof;
import com.optimize.elykia.customer.domain.CustomerTontineMmSubmission;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.sale.domain.CreditPurpose;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.customer.domain.CustomerSubmissionStatus;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.domain.OrderSource;
import com.optimize.elykia.customer.domain.PaymentProofLinkedType;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource;
import com.optimize.elykia.tontine.domain.TontineSessionKind;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditTimelineRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleSearchQueryRepository;
import com.optimize.elykia.customer.infrastructure.persistence.CustomerMobileMoneySubmissionRepository;
import com.optimize.elykia.customer.infrastructure.persistence.CustomerTontineMmSubmissionRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditArticlesRepository;
import com.optimize.elykia.sale.application.OrderService;
import com.optimize.elykia.inventory.application.ArticlePhotoService;
import com.optimize.elykia.inventory.domain.ArticlePhotoView;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.tontine.domain.TontineAmountHistoryHelper;
import com.optimize.elykia.tontine.web.dto.TontineMemberDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerPortalService {

    private final CustomerContextService contextService;
    private final CreditRepository creditRepository;
    private final SaleSearchQueryRepository saleSearchQueryRepository;
    private final CreditTimelineRepository creditTimelineRepository;
    private final CustomerMobileMoneySubmissionRepository submissionRepository;
    private final ArticlesService articlesService;
    private final OrderService orderService;
    private final CreditArticlesRepository creditArticlesRepository;
    private final TontineMemberRepository tontineMemberRepository;
    private final TontineCollectionRepository tontineCollectionRepository;
    private final com.optimize.elykia.customer.infrastructure.persistence.CustomerTontineQueryRepository customerTontineQueryRepository;
    private final TontineSessionRepository tontineSessionRepository;
    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    private com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard;
    private com.optimize.elykia.inventory.application.ArticleSubstituteService articleSubstituteService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setArticleSubstituteService(
            com.optimize.elykia.inventory.application.ArticleSubstituteService articleSubstituteService) {
        this.articleSubstituteService = articleSubstituteService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSecretaryVerificationGuard(
            com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard) {
        this.secretaryVerificationGuard = secretaryVerificationGuard;
    }
    private final TontineService tontineService;
    private final com.optimize.elykia.tontine.application.TontineMembershipRequestService membershipRequestService;
    private final CommercialMobileMoneyConfigService commercialMobileMoneyConfigService;
    private final AppNotificationFacade appNotificationService;
    private final CustomerTontineMmSubmissionRepository tontineMmSubmissionRepository;
    private final CustomerOnboardingService customerOnboardingService;
    private final TontineAmountHistoryHelper tontineAmountHistoryHelper;
    private final PaymentProofService paymentProofService;
    private final ArticlePhotoService articlePhotoService;
    private final CustomerAutomaticPaymentService customerAutomaticPaymentService;
    private final AdhesionService adhesionService;
    private final CustomerAdhesionRequestService customerAdhesionRequestService;
    private final CustomerTontineProgressService customerTontineProgressService;
    private final java.time.Clock clock;

    private com.optimize.elykia.tontine.application.TontinePackCatalogService packCatalogService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setPackCatalogService(
            com.optimize.elykia.tontine.application.TontinePackCatalogService packCatalogService) {
        this.packCatalogService = packCatalogService;
    }

    /** Packs publiés pour l'agence du client connecté (jamais coût ni marge — RG-48). */
    public List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackView> listPublishedTontinePacks(Long sessionId) {
        Client client = requireConsultableClient();
        if (packCatalogService == null) {
            return List.of();
        }
        return packCatalogService.listPublishedForAgency(sessionId, client.getAgencyId());
    }

    /** Vitrine publique avant connexion : nom, description, visuel. Aucun prix ni coût. */
    public List<com.optimize.elykia.customer.web.dto.CustomerShowcasePackDto> listPublicShowcasePacks() {
        if (packCatalogService == null) {
            return List.of();
        }
        return packCatalogService.listPublishedShowcase().stream()
                .map(p -> new com.optimize.elykia.customer.web.dto.CustomerShowcasePackDto(
                        p.id(),
                        p.name(),
                        p.description(),
                        null))
                .toList();
    }

    public static final double TONTINE_MIN_DAILY_STAKE = 100.0;

    public CustomerDashboardDto getDashboard() {
        Client client = contextService.requireClient(contextService.currentUsername());
        CustomerOnboardingStatusDto onboarding = customerOnboardingService.getStatus();

        if (client.isActivationPending() || client.isActivationRejected()) {
            return CustomerDashboardDto.builder()
                    .clientId(String.valueOf(client.getId()))
                    .fullName(client.getFullName())
                    .activeCreditCount(0)
                    .totalCreditAmount(0)
                    .totalPaidAmount(0)
                    .totalRemainingAmount(0)
                    .nextPaymentAmount(0)
                    .nextPaymentDate(null)
                    .nextPaymentCreditId(null)
                    .nextInstallmentNumber(0)
                    .progressPercent(0)
                    .recentActivities(List.of())
                    .activationStatus(onboarding.getActivationStatus())
                    .idDocumentUploaded(onboarding.isIdDocumentUploaded())
                    .initialDepositStatus(onboarding.getInitialDepositStatus())
                    .build();
        }

        List<Credit> credits = saleSearchQueryRepository.findByClient_IdAndTypeOrderByBeginDateDesc(client.getId(), OperationType.CREDIT);
        List<Credit> active = credits.stream()
                .filter(c -> CreditStatus.INPROGRESS.equals(c.getStatus()))
                .toList();

        double totalCredit = active.stream().mapToDouble(Credit::getTotalAmount).sum();
        double totalPaid = active.stream().mapToDouble(c -> c.getTotalAmountPaid() != null ? c.getTotalAmountPaid() : 0).sum();
        double totalRemaining = active.stream().mapToDouble(c -> c.getTotalAmountRemaining() != null ? c.getTotalAmountRemaining() : 0).sum();
        double progress = totalCredit > 0 ? (totalPaid / totalCredit) * 100 : 0;

        NextPaymentInfo nextPayment = resolveNextPayment(active);

        List<CustomerActivityDto> activities = buildRecentActivities(client.getId(), credits);

        return CustomerDashboardDto.builder()
                .clientId(String.valueOf(client.getId()))
                .fullName(client.getFullName())
                .activeCreditCount(active.size())
                .totalCreditAmount(totalCredit)
                .totalPaidAmount(totalPaid)
                .totalRemainingAmount(totalRemaining)
                .nextPaymentAmount(nextPayment != null ? nextPayment.amount() : 0)
                .nextPaymentDate(nextPayment != null ? nextPayment.date() : null)
                .nextPaymentCreditId(nextPayment != null ? nextPayment.creditId() : null)
                .nextInstallmentNumber(nextPayment != null ? nextPayment.installmentNumber() : 0)
                .progressPercent(Math.min(100, progress))
                .recentActivities(activities)
                .activationStatus(onboarding.getActivationStatus())
                .idDocumentUploaded(onboarding.isIdDocumentUploaded())
                .initialDepositStatus(onboarding.getInitialDepositStatus())
                .build();
    }

    public List<CustomerPurchaseDto> getPurchases() {
        Client client = requireConsultableClient();
        return saleSearchQueryRepository.findByClient_IdAndTypeOrderByBeginDateDesc(client.getId(), OperationType.CREDIT)
                .stream()
                .map(this::toPurchaseSummary)
                .toList();
    }

    public CustomerPurchaseDto getPurchase(Long creditId) {
        Credit credit = requireOwnedCredit(creditId);
        return toPurchaseDetail(credit);
    }

    public CustomerMobileMoneyRecipientDto getMobileMoneyRecipients(Long creditId) {
        Credit credit = requireOwnedCredit(creditId);
        String collector = credit.getCollector();
        if (!StringUtils.hasText(collector) && credit.getClient() != null) {
            collector = credit.getClient().getCollector();
        }
        return commercialMobileMoneyConfigService.resolveForCollector(collector);
    }

    public List<CustomerTontineContributionSummaryDto> getTontineContributions() {
        Client client = requireConsultableClient();
        List<CustomerTontineContributionSummaryDto> summaries =
                customerTontineQueryRepository.findCustomerContributionSummariesByClientId(
                        client.getId(),
                        com.optimize.common.entities.enums.State.ENABLED);
        Map<Long, TontineMember> membersById = tontineMemberRepository
                .findByClient_IdAndStateOrderByRegistrationDateDesc(
                        client.getId(), com.optimize.common.entities.enums.State.ENABLED)
                .stream()
                .collect(Collectors.toMap(TontineMember::getId, member -> member, (left, right) -> left));
        for (CustomerTontineContributionSummaryDto summary : summaries) {
            if (summary.getMemberId() == null) {
                continue;
            }
            TontineMember member = membersById.get(Long.valueOf(summary.getMemberId()));
            customerTontineProgressService.enrich(summary, member);
        }
        return summaries;
    }

    public com.optimize.elykia.customer.web.dto.CustomerTontinePackProgressDto getTontinePackProgress(Long memberId) {
        TontineMember member = requireOwnedTontineMember(memberId);
        return customerTontineProgressService.progressFor(member);
    }

    private com.optimize.elykia.tontine.application.TontinePackEnrollmentService packEnrollmentService;
    private com.optimize.elykia.tontine.application.TontinePackChoiceService packChoiceService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setPackChoiceSupport(
            com.optimize.elykia.tontine.application.TontinePackEnrollmentService packEnrollmentService,
            com.optimize.elykia.tontine.application.TontinePackChoiceService packChoiceService) {
        this.packEnrollmentService = packEnrollmentService;
        this.packChoiceService = packChoiceService;
    }

    /** Packs suivis par le client, avec l'article retenu sur chaque poste. */
    public List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.MemberPackView> getTontineMemberPacks(
            Long memberId) {
        TontineMember member = requireOwnedTontineMember(memberId);
        return packEnrollmentService.listMemberPacks(member.getId(), null);
    }

    @Transactional
    public List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackSlotView> updateTontinePackChoices(
            Long memberId, Long packId,
            List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackChoiceRequest> choices) {
        requireActiveClient();
        return packChoiceService.updateChoices(requireOwnedTontineMember(memberId), packId, choices);
    }

    /**
     * Session tontine de l'année en cours (lecture seule — ne crée jamais de session).
     */
    public CustomerTontineSessionDto getCurrentTontineSession() {
        Client client = requireConsultableClient();
        return toCustomerSessionView(findAnnualSessionReadOnly(client).orElse(null), client);
    }

    public List<CustomerTontineSessionDto> listJoinableTontineSessions() {
        Client client = requireActiveClient();
        LocalDate today = LocalDate.now(clock);
        return tontineSessionRepository.findByStatus(TontineSessionStatus.ACTIVE).stream()
                .filter(session -> session.getEndDate() == null || !today.isAfter(session.getEndDate()))
                .sorted(java.util.Comparator
                        .comparing(TontineSession::getYear, java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))
                        .thenComparing(session -> session.getKind() == TontineSessionKind.ANNUAL ? 0 : 1)
                        .thenComparing(TontineSession::getStartDate, java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())))
                .map(session -> toCustomerSessionView(session, client))
                .toList();
    }

    /** Session annuelle de l'agence du client (une session annuelle par agence depuis V104). */
    private Optional<TontineSession> findAnnualSessionReadOnly(Client client) {
        int year = LocalDate.now(clock).getYear();
        Long agencyId = client != null ? client.getAgencyId() : null;
        if (agencyId != null) {
            Optional<TontineSession> own = tontineSessionRepository.findByAgencyIdAndYearAndKind(agencyId, year, TontineSessionKind.ANNUAL);
            if (own.isPresent()) {
                return own;
            }
            return tontineSessionRepository.findAllByYearAndKind(year, TontineSessionKind.ANNUAL).stream()
                    .filter(session -> session.getAgencyId() == null)
                    .findFirst();
        }
        return tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL);
    }

    private TontineSession resolveJoinSession(Long sessionId, Client client) {
        if (sessionId == null) {
            return findAnnualSessionReadOnly(client).orElse(null);
        }
        return tontineSessionRepository.findById(sessionId).orElse(null);
    }

    private CustomerTontineSessionDto toCustomerSessionView(TontineSession session, Client client) {
        if (session == null) {
            return CustomerTontineSessionDto.builder()
                    .available(false)
                    .joinable(false)
                    .alreadyMember(false)
                    .minDailyStake(TONTINE_MIN_DAILY_STAKE)
                    .build();
        }
        Optional<TontineMember> memberOpt = tontineMemberRepository
                .findByTontineSession_IdAndClient_IdAndState(
                        session.getId(), client.getId(), com.optimize.common.entities.enums.State.ENABLED);
        boolean alreadyMember = memberOpt.isPresent();
        var pending = membershipRequestService.findPendingRequest(client.getId(), session.getId());
        boolean pendingRequest = pending.isPresent();
        LocalDate today = LocalDate.now(clock);
        boolean joinable = session.getStatus() == TontineSessionStatus.ACTIVE
                && session.getEndDate() != null
                && !today.isAfter(session.getEndDate())
                && !alreadyMember
                && !pendingRequest;

        return CustomerTontineSessionDto.builder()
                .available(true)
                .id(session.getId() != null ? String.valueOf(session.getId()) : null)
                .name(session.getName())
                .kind(session.getKind() != null ? session.getKind().name() : null)
                .year(session.getYear())
                .startDate(session.getStartDate() != null ? session.getStartDate().toString() : null)
                .endDate(session.getEndDate() != null ? session.getEndDate().toString() : null)
                .status(session.getStatus() != null ? session.getStatus().name() : null)
                .joinable(joinable)
                .alreadyMember(alreadyMember)
                .memberId(alreadyMember ? String.valueOf(memberOpt.get().getId()) : null)
                .pendingMembershipRequest(pendingRequest)
                .pendingRequestId(pending.map(r -> String.valueOf(r.getId())).orElse(null))
                .pendingPackSlots(pending.map(membershipRequestService::requestSlots).orElse(null))
                .membershipFeeAmount(pending.map(r -> r.getMembershipFeeAmount())
                        .or(() -> java.util.Optional.ofNullable(session.getMembershipFeeCustomerSpace()))
                        .map(java.math.BigDecimal::doubleValue)
                        .orElse(0d))
                .membershipFeeStatus(pending.map(r -> r.getMembershipFeeStatus() != null
                        ? r.getMembershipFeeStatus().name() : null).orElse(null))
                .minDailyStake(TONTINE_MIN_DAILY_STAKE)
                .sessionMonthCount(customerTontineProgressService.sessionMonthCount(session))
                .remainingSessionMonths(customerTontineProgressService.remainingSessionMonths(session))
                .build();
    }

    /**
     * Destinataires Mobile Money tontine sans être déjà membre (résolution tontineCollector → collector).
     */
    public CustomerMobileMoneyRecipientDto getTontineJoinRecipients() {
        Client client = requireActiveClient();
        String collector = client.getTontineCollector();
        if (!StringUtils.hasText(collector)) {
            collector = client.getCollector();
        }
        return commercialMobileMoneyConfigService.resolveForCollector(collector);
    }

    @Transactional
    public CustomerTontineJoinResponse joinTontineSession(CustomerTontineJoinRequest request) {
        Client client = requireActiveClient();
        TontineSession session = resolveJoinSession(request.getSessionId(), client);
        CustomerTontineSessionDto sessionView = toCustomerSessionView(session, client);
        if (sessionView.isAlreadyMember()) {
            throw new CustomValidationException(
                    "Vous êtes déjà inscrit à la session de tontine « " + session.getName() + " ».");
        }
        if (!sessionView.isAvailable() || !sessionView.isJoinable()) {
            throw new CustomValidationException("Aucune session de tontine ouverte.");
        }

        if (request.getInitialPayment() != null || request.getAutomaticInitialPayment() != null) {
            throw new CustomValidationException(
                    "Le premier versement se fait après acceptation de la demande d'adhésion.");
        }

        var membershipRequest = membershipRequestService.submit(
                client.getId(),
                session.getId(),
                TontineMemberFrequency.DAILY,
                java.math.BigDecimal.valueOf(request.getDailyStake()),
                null,
                request.getTontinePackId(),
                request.getMembershipFeeAmount() == null
                        ? null
                        : java.math.BigDecimal.valueOf(request.getMembershipFeeAmount()),
                request.getPackChoices());

        return CustomerTontineJoinResponse.builder()
                .requestId(String.valueOf(membershipRequest.getId()))
                .requestStatus(membershipRequest.getStatus().name())
                .sessionYear(sessionView.getYear())
                .dailyStake(membershipRequest.getProposedAmount() != null
                        ? membershipRequest.getProposedAmount().doubleValue()
                        : request.getDailyStake())
                .membershipFeeAmount(membershipRequest.getMembershipFeeAmount() != null
                        ? membershipRequest.getMembershipFeeAmount().doubleValue() : 0d)
                .membershipFeeStatus(membershipRequest.getMembershipFeeStatus() != null
                        ? membershipRequest.getMembershipFeeStatus().name() : null)
                .build();
    }

    public CustomerTontineContributionDetailDto getTontineContribution(Long memberId) {
        TontineMember member = requireOwnedTontineMember(memberId);
        List<CustomerTontineMonthlySummaryDto> monthlySummaries = buildMonthlySummaries(member);
        CustomerTontineContributionDetailDto detail = CustomerTontineContributionDetailDto.builder()
                .memberId(String.valueOf(member.getId()))
                .sessionYear(member.getTontineSession() != null ? member.getTontineSession().getYear() : null)
                .sessionName(member.getTontineSession() != null ? member.getTontineSession().getName() : null)
                .deliveryStatus(member.getDeliveryStatus() != null ? member.getDeliveryStatus().name() : null)
                .sessionStatus(member.getTontineSession() != null && member.getTontineSession().getStatus() != null
                        ? member.getTontineSession().getStatus().name()
                        : null)
                .dailyStake(nullSafe(TontineMoney.toDouble(member.getAmount())))
                .availableContribution(nullSafe(TontineMoney.toDouble(member.getAvailableContribution())))
                .validatedMonths(member.getValidatedMonths() != null ? member.getValidatedMonths() : 0)
                .currentMonthDays(member.getCurrentMonthDays() != null ? member.getCurrentMonthDays() : 0)
                .registrationDate(member.getRegistrationDate() != null ? member.getRegistrationDate().toString() : null)
                .sessionStartDate(member.getTontineSession() != null && member.getTontineSession().getStartDate() != null
                        ? member.getTontineSession().getStartDate().toString()
                        : null)
                .sessionEndDate(member.getTontineSession() != null && member.getTontineSession().getEndDate() != null
                        ? member.getTontineSession().getEndDate().toString()
                        : null)
                .monthlySummaries(monthlySummaries)
                .build();
        customerTontineProgressService.enrich(detail, member);
        return detail;
    }

    public CustomerTontinePaymentPageDto getTontinePayments(Long memberId, int page, int size) {
        Client client = contextService.requireClient(contextService.currentUsername());
        requireOwnedTontineMember(memberId);
        int sanitizedPage = Math.max(page, 0);
        int sanitizedSize = Math.min(Math.max(size, 1), 50);
        Page<CustomerTontinePaymentDto> result = customerTontineQueryRepository.findCustomerPaymentsByMember(
                memberId,
                client.getId(),
                com.optimize.common.entities.enums.State.ENABLED,
                PageRequest.of(
                        sanitizedPage,
                        sanitizedSize,
                        Sort.by(Sort.Direction.DESC, "collectionDate", "id")));

        List<CustomerTontinePaymentDto> items = new ArrayList<>(result.getContent());
        long pendingCount = 0;
        if (sanitizedPage == 0) {
            List<CustomerTontineMmSubmission> pending = tontineMmSubmissionRepository
                    .findByTontineMemberIdAndStatusOrderByCreatedDateDesc(
                            memberId, CustomerSubmissionStatus.INITIE);
            pendingCount = pending.size();
            List<CustomerTontinePaymentDto> pendingDtos = pending.stream()
                    .map(sub -> new CustomerTontinePaymentDto(
                            sub.getId(),
                            sub.getMobileMoneyReference(),
                            sub.getMobileMoneyAmount(),
                            sub.getCreatedDate(),
                            Boolean.FALSE,
                            "INITIE"))
                    .toList();
            items = new ArrayList<>(pendingDtos);
            items.addAll(result.getContent());
        }

        return CustomerTontinePaymentPageDto.builder()
                .items(items)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements() + pendingCount)
                .totalPages(result.getTotalPages())
                .build();
    }

    public CustomerMobileMoneyRecipientDto getTontineMobileMoneyRecipients(Long memberId) {
        TontineMember member = requireOwnedTontineMember(memberId);
        Client client = member.getClient();
        String collector = client != null ? client.getTontineCollector() : null;
        if (!StringUtils.hasText(collector) && client != null) {
            collector = client.getCollector();
        }
        return commercialMobileMoneyConfigService.resolveForCollector(collector);
    }

    @Transactional
    public CustomerTontinePaymentDto submitTontineMobileMoney(
            Long memberId, CustomerTontineMobileMoneyRequest request) {
        customerAutomaticPaymentService.assertManualAllowed();
        TontineMember member = requireOwnedTontineMember(memberId);
        Client client = contextService.requireClient(contextService.currentUsername());

        CustomerTontineMmSubmission submission = createTontineMmSubmission(
                client,
                member.getId(),
                request.getExpectedAmount(),
                request.getMobileMoneyPhone(),
                request.getMobileMoneyAmount(),
                request.getMobileMoneyReference(),
                request.getNotes(),
                request.getPaymentProofId());

        return new CustomerTontinePaymentDto(
                submission.getId(),
                submission.getMobileMoneyReference(),
                submission.getMobileMoneyAmount(),
                submission.getCreatedDate() != null ? submission.getCreatedDate() : LocalDateTime.now(clock),
                Boolean.FALSE,
                "INITIE");
    }

    private CustomerTontineMmSubmission createTontineMmSubmission(
            Client client,
            Long memberId,
            Double expectedAmount,
            String mobileMoneyPhone,
            Double mobileMoneyAmount,
            String mobileMoneyReference,
            String notes,
            Long paymentProofId) {
        CustomerPaymentProof proof = paymentProofService.requireUnlinkedOwned(client.getId(), paymentProofId);
        CustomerTontineMmSubmission submission = new CustomerTontineMmSubmission();
        submission.setClientId(client.getId());
        submission.setTontineMemberId(memberId);
        submission.setExpectedAmount(expectedAmount);
        submission.setMobileMoneyPhone(mobileMoneyPhone);
        submission.setMobileMoneyAmount(mobileMoneyAmount);
        submission.setMobileMoneyReference(mobileMoneyReference);
        submission.setNotes(notes);
        submission.setOperationDate(LocalDate.now(clock));
        submission.setStatus(CustomerSubmissionStatus.INITIE);
        submission.setCreatedBy(client.getFullName());
        if (proof != null) {
            submission.setPaymentProofId(proof.getId());
        }
        submission = tontineMmSubmissionRepository.save(submission);
        paymentProofService.link(proof, PaymentProofLinkedType.TONTINE, submission.getId());
        appNotificationService.createTontinePaymentDeclaration(
                new com.optimize.elykia.notification.api.TontinePaymentDeclarationNotificationCommand(
                        submission.getId(),
                        submission.getMobileMoneyReference(),
                        submission.getMobileMoneyAmount(),
                        submission.getOperationDate(),
                        client.getId(),
                        client.getFullName(),
                        client.getTontineCollector()));
        return submission;
    }

    public List<CustomerRecoveryDto> getRecoveries(Long creditId) {
        requireOwnedCredit(creditId);
        List<CustomerRecoveryDto> result = new ArrayList<>();
        List<CreditTimeline> timelines = creditTimelineRepository.findByCredit_id(creditId);
        int index = 1;
        for (CreditTimeline tl : timelines) {
            result.add(CustomerRecoveryDto.builder()
                    .id(String.valueOf(tl.getId()))
                    .installmentNumber(index++)
                    .amount(tl.getAmount())
                    .paymentDate(tl.getCreatedDate() != null ? tl.getCreatedDate().toLocalDate().toString() : null)
                    .status("VALIDE")
                    .build());
        }
        submissionRepository.findByCreditIdAndStatus(creditId, CustomerSubmissionStatus.INITIE).forEach(sub ->
                result.add(CustomerRecoveryDto.builder()
                        .id(String.valueOf(sub.getId()))
                        .installmentNumber(sub.getInstallmentNumber())
                        .amount(sub.getMobileMoneyAmount())
                        .paymentDate(sub.getCreatedDate() != null ? sub.getCreatedDate().toLocalDate().toString() : null)
                        .status("INITIE")
                        .mobileMoneyPhone(sub.getMobileMoneyPhone())
                        .mobileMoneyAmount(sub.getMobileMoneyAmount())
                        .mobileMoneyReference(sub.getMobileMoneyReference())
                        .build()));
        result.sort(Comparator.comparingInt(CustomerRecoveryDto::getInstallmentNumber));
        return result;
    }

    @Transactional
    public CustomerRecoveryDto submitMobileMoney(CustomerMobileMoneyRequest request) {
        customerAutomaticPaymentService.assertManualAllowed();
        Long creditId = Long.parseLong(request.getDistributionId());
        Credit credit = requireOwnedCredit(creditId);
        Client client = contextService.requireClient(contextService.currentUsername());
        CustomerPaymentProof proof = paymentProofService.requireUnlinkedOwned(
                client.getId(), request.getPaymentProofId());

        CustomerMobileMoneySubmission submission = new CustomerMobileMoneySubmission();
        submission.setClientId(client.getId());
        submission.setCreditId(credit.getId());
        submission.setInstallmentNumber(request.getInstallmentNumber());
        submission.setExpectedAmount(request.getExpectedAmount());
        submission.setMobileMoneyPhone(request.getMobileMoneyPhone());
        submission.setMobileMoneyAmount(request.getMobileMoneyAmount());
        submission.setMobileMoneyReference(request.getMobileMoneyReference());
        submission.setNotes(request.getNotes());
        submission.setStatus(CustomerSubmissionStatus.INITIE);
        submission.setCreatedBy(client.getFullName());
        if (proof != null) {
            submission.setPaymentProofId(proof.getId());
        }
        submission = submissionRepository.save(submission);
        paymentProofService.link(proof, PaymentProofLinkedType.CREDIT, submission.getId());

        String targetCollector = org.springframework.util.StringUtils.hasText(credit.getCollector())
                ? credit.getCollector()
                : client.getCollector();
        appNotificationService.createPaymentDeclaration(
                new com.optimize.elykia.notification.api.PaymentDeclarationNotificationCommand(
                        submission.getId(),
                        submission.getMobileMoneyReference(),
                        submission.getInstallmentNumber(),
                        submission.getMobileMoneyAmount(),
                        client.getId(),
                        client.getFullName(),
                        targetCollector,
                        client.getTontineCollector()));

        return CustomerRecoveryDto.builder()
                .id(String.valueOf(submission.getId()))
                .installmentNumber(submission.getInstallmentNumber())
                .amount(submission.getMobileMoneyAmount())
                .paymentDate(LocalDate.now(clock).toString())
                .status("INITIE")
                .mobileMoneyPhone(submission.getMobileMoneyPhone())
                .mobileMoneyAmount(submission.getMobileMoneyAmount())
                .mobileMoneyReference(submission.getMobileMoneyReference())
                .build();
    }

    public List<CustomerArticleDto> getArticles(String search, String category) {
        requireConsultableClient();
        var page = StringUtils.hasText(search)
                ? articlesService.elasticSearchEnabled(search, PageRequest.of(0, 200))
                : articlesService.getAllEnabled(PageRequest.of(0, 200));
        List<Articles> content = page.getContent();
        Map<Long, ArticlePhotoView> photos = articlePhotoService.viewForArticles(content);
        if (photos == null) {
            photos = Map.of();
        }
        Map<Long, ArticlePhotoView> resolved = photos;
        return content.stream()
                .filter(a -> !StringUtils.hasText(category) || category.equalsIgnoreCase(a.getType()))
                .map(article -> toArticleDto(article, resolved.get(article.getId())))
                .toList();
    }

    public java.util.List<com.optimize.elykia.inventory.web.dto.ArticleSubstituteDto> getAvailableSubstitutes(
            Long articleId, Integer quantity) {
        Client client = requireConsultableClient();
        if (articleSubstituteService == null) {
            return java.util.List.of();
        }
        return articleSubstituteService.findAvailableSubstitutes(
                articleId, "WAREHOUSE", null, quantity, client.getAgencyId()).stream()
                .map(com.optimize.elykia.inventory.web.dto.ArticleSubstituteDto::withoutPurchasePrice)
                .toList();
    }

    public List<CustomerArticleTypeDto> getTopArticleTypes(int limit) {
        requireConsultableClient();
        int size = Math.min(Math.max(limit, 1), 20);
        return creditArticlesRepository.findTopArticleTypesBySoldQuantity(PageRequest.of(0, size))
                .stream()
                .map(row -> CustomerArticleTypeDto.builder()
                        .type((String) row[0])
                        .label((String) row[0])
                        .totalQuantitySold(row[1] != null ? ((Number) row[1]).longValue() : 0L)
                        .build())
                .toList();
    }

    @Transactional
    public CustomerOrderResponse submitOrder(CustomerOrderRequest request) {
        Client client = resolveClientForOrderSubmission();
        OrderDto dto = new OrderDto();
        dto.setClientId(client.getId());
        Set<OrderItemDto> items = request.getItems().stream().map(item -> {
            OrderItemDto oi = new OrderItemDto();
            oi.setArticleId(Long.parseLong(item.getArticleId()));
            oi.setQuantity(item.getQuantity());
            oi.setSubstitutedFromArticleId(item.getSubstitutedFromArticleId());
            return oi;
        }).collect(Collectors.toSet());
        dto.setItems(items);
        dto.setCreditPurpose(parseCreditPurpose(request.getCreditPurpose()));
        Order order = orderService.createOrder(dto, OrderSource.CUSTOMER_SPACE);
        adhesionService.assertCreditAllowed(client, order.getCreditPurpose(), order.getTotalAmount());
        return CustomerOrderResponse.builder()
                .orderId(String.valueOf(order.getId()))
                .reference("CMD-" + order.getId())
                .status(mapOrderStatus(order.getStatus()))
                .totalAmount(order.getTotalAmount())
                .createdAt(order.getOrderDate().toString())
                .build();
    }

    public com.optimize.elykia.customer.web.dto.CustomerAdhesionOverviewDto adhesionOverview() {
        Client client = requireConsultableClient();
        return customerAdhesionRequestService.overview(client.getId());
    }

    public com.optimize.elykia.customer.web.dto.CustomerAdhesionSubmissionDto declareAdhesion(
            com.optimize.elykia.customer.web.dto.CustomerAdhesionDeclarationRequest request) {
        Client client = requireActiveClient();
        return customerAdhesionRequestService.declare(client, request);
    }

    private CreditPurpose parseCreditPurpose(String raw) {
        if (!StringUtils.hasText(raw)) {
            return CreditPurpose.PERSONAL;
        }
        try {
            return CreditPurpose.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("La finalité du crédit est invalide.");
        }
    }

    /** Lecture / encaissement d'une opération existante : autorisé pour un client dormant ou archivé. */
    private Client requireConsultableClient() {
        Client client = contextService.requireClient(contextService.currentUsername());
        customerOnboardingService.assertPortalFeatureAllowed(client);
        return client;
    }

    /** Nouvelle opération (commande, adhésion, déclaration) : client actif uniquement. */
    private Client requireActiveClient() {
        Client client = contextService.requireClient(contextService.currentUsername());
        customerOnboardingService.assertPortalNewOperationAllowed(client);
        return client;
    }

    private Client resolveClientForOrderSubmission() {
        Client client = contextService.requireClient(contextService.currentUsername());
        boolean allowPending = client.isActivationPending()
                && secretaryVerificationGuard != null
                && secretaryVerificationGuard.isVerificationRequired()
                && secretaryVerificationGuard.isOrderAllowedBeforeVerification()
                && !client.isSecretaryVerificationRejected();
        if (!allowPending) {
            customerOnboardingService.assertPortalNewOperationAllowed(client);
        }
        return client;
    }

    private Credit requireOwnedCredit(Long creditId) {
        Client client = requireConsultableClient();
        Credit credit = creditRepository.findById(creditId)
                .orElseThrow(() -> new ResourceNotFoundException("credit.not.found"));
        if (credit.getClient() == null || !client.getId().equals(credit.getClient().getId())) {
            throw new CustomValidationException("Accès non autorisé à cet achat.");
        }
        return credit;
    }

    private TontineMember requireOwnedTontineMember(Long memberId) {
        Client client = requireConsultableClient();
        TontineMember member = tontineMemberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("tontine.member.not.found"));
        if (member.getState() != com.optimize.common.entities.enums.State.ENABLED) {
            throw new ResourceNotFoundException("tontine.member.not.found");
        }
        if (member.getClient() == null || !client.getId().equals(member.getClient().getId())) {
            throw new CustomValidationException("Accès non autorisé à cette tontine.");
        }
        return member;
    }

    private List<CustomerTontineMonthlySummaryDto> buildMonthlySummaries(TontineMember member) {
        if (member.getTontineSession() == null || member.getTontineSession().getStartDate() == null || member.getTontineSession().getEndDate() == null) {
            return List.of();
        }
        List<TontineCollection> collections = tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(
                member.getId(),
                com.optimize.common.entities.enums.State.ENABLED);
        Map<YearMonth, List<TontineCollection>> grouped = collections.stream()
                .collect(Collectors.groupingBy(c -> YearMonth.from(c.getCollectionDate()), LinkedHashMap::new, Collectors.toList()));

        List<CustomerTontineMonthlySummaryDto> summaries = new ArrayList<>();
        // Respecte USE_MEMBER_REGISTRATION_DATE_FOR_SHARE : début = inscription si plus tardive.
        LocalDate effectiveStart = tontineAmountHistoryHelper.getEffectiveMemberStartDate(member);
        YearMonth start = YearMonth.from(effectiveStart);
        YearMonth end = YearMonth.from(member.getTontineSession().getEndDate());
        YearMonth current = YearMonth.now();
        YearMonth cursor = start;
        while (!cursor.isAfter(end)) {
            List<TontineCollection> monthCollections = grouped.getOrDefault(cursor, List.of());
            int count = monthCollections.size();
            java.math.BigDecimal amountExact = monthCollections.stream()
                    .map(c -> TontineMoney.of(c.getAmount()))
                    .reduce(TontineMoney.ZERO, TontineMoney::add);
            double amount = amountExact.doubleValue();
            int equivalentDays = 0;
            if (TontineMoney.isPositive(member.getAmount())) {
                equivalentDays = amountExact.divide(member.getAmount(), 0, java.math.RoundingMode.FLOOR).intValue();
            }
            String monthLabel = cursor.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, Locale.FRENCH);
            monthLabel = monthLabel.substring(0, 1).toUpperCase(Locale.FRENCH) + monthLabel.substring(1);
            summaries.add(CustomerTontineMonthlySummaryDto.builder()
                    .month(monthLabel)
                    .year(cursor.getYear())
                    .count(count)
                    .totalAmount(amount)
                    .equivalentDays(Math.max(equivalentDays, 0))
                    .isFuture(cursor.isAfter(current))
                    .isCurrent(cursor.equals(current))
                    .build());
            cursor = cursor.plusMonths(1);
        }
        return summaries;
    }

    private CustomerPurchaseDto toPurchaseSummary(Credit credit) {
        int installmentCount = estimateInstallments(credit);
        List<CreditTimeline> timelines = creditTimelineRepository.findByCredit_id(credit.getId());
        return CustomerPurchaseDto.builder()
                .id(String.valueOf(credit.getId()))
                .reference(credit.getReference())
                .totalAmount(nullSafe(credit.getTotalAmount()))
                .paidAmount(nullSafe(credit.getTotalAmountPaid()))
                .remainingAmount(nullSafe(credit.getTotalAmountRemaining()))
                .dailyPayment(nullSafe(credit.getDailyStake()))
                .startDate(credit.getBeginDate() != null ? credit.getBeginDate().toString() : null)
                .endDate(credit.getExpectedEndDate() != null ? credit.getExpectedEndDate().toString() : null)
                .status(mapCreditStatus(credit.getStatus()))
                .articleCount(credit.getArticles() != null ? credit.getArticles().size() : 0)
                .installmentCount(installmentCount)
                .paidInstallmentCount(timelines.size())
                .lateInstallmentCount(0)
                .initiatedInstallmentCount(submissionRepository.findByCreditIdAndStatus(credit.getId(), CustomerSubmissionStatus.INITIE).size())
                .build();
    }

    private CustomerPurchaseDto toPurchaseDetail(Credit credit) {
        CustomerPurchaseDto summary = toPurchaseSummary(credit);
        List<CustomerPurchaseItemDto> items = new ArrayList<>();
        if (credit.getArticles() != null) {
            for (CreditArticles ca : credit.getArticles()) {
                if (ca.getArticles() != null) {
                    items.add(CustomerPurchaseItemDto.builder()
                            .articleId(String.valueOf(ca.getArticles().getId()))
                            .articleName(ca.getArticles().getName())
                            .quantity(ca.getQuantity())
                            .unitPrice(ca.getArticles().getCreditSalePrice())
                            .totalPrice(ca.getArticles().getCreditSalePrice() * ca.getQuantity())
                            .build());
                }
            }
        }
        return CustomerPurchaseDto.builder()
                .id(summary.getId())
                .reference(summary.getReference())
                .totalAmount(summary.getTotalAmount())
                .paidAmount(summary.getPaidAmount())
                .remainingAmount(summary.getRemainingAmount())
                .dailyPayment(summary.getDailyPayment())
                .startDate(summary.getStartDate())
                .endDate(summary.getEndDate())
                .status(summary.getStatus())
                .articleCount(summary.getArticleCount())
                .items(items)
                .recoveries(getRecoveries(credit.getId()))
                .installmentCount(summary.getInstallmentCount())
                .paidInstallmentCount(summary.getPaidInstallmentCount())
                .lateInstallmentCount(summary.getLateInstallmentCount())
                .initiatedInstallmentCount(summary.getInitiatedInstallmentCount())
                .build();
    }

    /**
     * Détermine la prochaine mise payable pour le premier crédit actif ayant un solde restant.
     * Priorité : soumission Mobile Money déjà initiée, sinon prochaine échéance non payée.
     */
    private NextPaymentInfo resolveNextPayment(List<Credit> activeCredits) {
        for (Credit credit : activeCredits) {
            double remaining = nullSafe(credit.getTotalAmountRemaining());
            if (remaining <= 0) {
                continue;
            }
            List<CustomerMobileMoneySubmission> initiated = submissionRepository
                    .findByCreditIdAndStatus(credit.getId(), CustomerSubmissionStatus.INITIE);
            if (!initiated.isEmpty()) {
                CustomerMobileMoneySubmission sub = initiated.stream()
                        .min(Comparator.comparingInt(CustomerMobileMoneySubmission::getInstallmentNumber))
                        .orElse(initiated.get(0));
                return new NextPaymentInfo(
                        String.valueOf(credit.getId()),
                        sub.getInstallmentNumber(),
                        sub.getExpectedAmount() != null ? sub.getExpectedAmount() : sub.getMobileMoneyAmount(),
                        sub.getCreatedDate() != null
                                ? sub.getCreatedDate().toLocalDate().toString()
                                : LocalDate.now(clock).toString());
            }
            int paidCount = creditTimelineRepository.findByCredit_id(credit.getId()).size();
            int nextInstallment = paidCount + 1;
            double amount = nullSafe(credit.getDailyStake());
            if (amount <= 0) {
                continue;
            }
            return new NextPaymentInfo(
                    String.valueOf(credit.getId()),
                    nextInstallment,
                    amount,
                    LocalDate.now(clock).plusDays(1).toString());
        }
        return null;
    }

    private record NextPaymentInfo(String creditId, int installmentNumber, double amount, String date) {}

    private List<CustomerActivityDto> buildRecentActivities(Long clientId, List<Credit> credits) {
        List<CustomerActivityDto> activities = new ArrayList<>();
        creditTimelineRepository.findByCredit_Client_Id(clientId, PageRequest.of(0, 5))
                .forEach(tl -> activities.add(CustomerActivityDto.builder()
                        .id(String.valueOf(tl.getId()))
                        .type("RECOVERY")
                        .label("Mise crédit " + (tl.getCredit() != null ? tl.getCredit().getReference() : ""))
                        .amount(tl.getAmount())
                        .date(tl.getCreatedDate() != null ? tl.getCreatedDate().toLocalDate().toString() : null)
                        .status("VALIDE")
                        .build()));
        credits.stream().limit(3).forEach(c -> activities.add(CustomerActivityDto.builder()
                .id(String.valueOf(c.getId()))
                .type("ORDER")
                .label("Crédit " + c.getReference())
                .amount(nullSafe(c.getTotalAmount()))
                .date(c.getBeginDate() != null ? c.getBeginDate().toString() : null)
                .status(mapCreditStatus(c.getStatus()))
                .build()));
        return activities.stream().limit(8).toList();
    }

    private CustomerArticleDto toArticleDto(Articles article, ArticlePhotoView photo) {
        String commercialName = article.getCommercialName();
        return CustomerArticleDto.builder()
                .id(String.valueOf(article.getId()))
                .name(article.getName())
                .commercialName(commercialName)
                .displayName(buildArticleDisplayName(commercialName, article.getName()))
                .description(article.getMarque() + " " + article.getModel())
                .category(article.getType())
                .creditSalePrice(article.getCreditSalePrice())
                .imageUrl(photo != null ? photo.displayPhotoUrl() : null)
                .available(warehouseStockPort != null
                        && warehouseStockPort.getTotalAvailableAcrossAgencies(article.getId()) > 0)
                .build();
    }

    private static String buildArticleDisplayName(String commercialName, String name) {
        if (!StringUtils.hasText(commercialName)) {
            return StringUtils.hasText(name) ? name.trim() : "";
        }
        if (!StringUtils.hasText(name) || commercialName.trim().equalsIgnoreCase(name.trim())) {
            return commercialName.trim();
        }
        return (commercialName.trim() + " " + name.trim()).trim();
    }

    private static int estimateInstallments(Credit credit) {
        // Une mise par jour : le nombre de mises vient du montant à rembourser, pas du nombre de dates
        // entre le début et la fin (qui en comptait une de trop).
        double due = nullSafe(credit.getTotalAmount()) - nullSafe(credit.getAdvance());
        if (credit.getDailyStake() != null && credit.getDailyStake() > 0 && due > 0) {
            return (int) Math.ceil(due / credit.getDailyStake());
        }
        if (credit.getBeginDate() != null && credit.getExpectedEndDate() != null) {
            return (int) ChronoUnit.DAYS.between(credit.getBeginDate(), credit.getExpectedEndDate()) + 1;
        }
        if (credit.getRemainingDaysCount() != null) {
            return Math.min(31, credit.getRemainingDaysCount());
        }
        return 12;
    }

    private static double nullSafe(Double value) {
        return value != null ? value : 0;
    }

    private static String mapCreditStatus(CreditStatus status) {
        if (status == null) return "INITIE";
        return switch (status) {
            case INPROGRESS -> "INPROGRESS";
            case SETTLED -> "LIVRE";
            default -> "INITIE";
        };
    }

    private static String mapOrderStatus(OrderStatus status) {
        if (status == null) return "INITIE";
        return switch (status) {
            case PENDING -> "INITIE";
            case ACCEPTED, READY -> "VALIDE";
            case SOLD -> "LIVRE";
            default -> "INITIE";
        };
    }
}
