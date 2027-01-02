package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.tontine.web.dto.BulkTontineAssignCollectorDto;
import com.optimize.elykia.tontine.web.dto.TontineAllocationMigrationStatusDto;
import com.optimize.elykia.tontine.web.dto.TontineCatchupPreviewDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionRespDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberAmountHistoryArchiveDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberAmountHistoryItemDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberAmountHistoryRespDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberRespDto;
import com.optimize.elykia.tontine.web.dto.TontineSessionUpdateDto;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.dto.BulkAssignCollectorsDto;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRun;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineStakeRules;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineEnrolmentOrigin;
import com.optimize.elykia.tontine.domain.TontineMemberPack;
import com.optimize.elykia.tontine.domain.TontineMemberPackHistory;
import com.optimize.elykia.tontine.domain.TontineCollectionPackAllocation;
import com.optimize.elykia.tontine.domain.TontinePackCollectionSplit;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionPackAllocationRepository;
import com.optimize.elykia.tontine.domain.TontineMemberAmountHistory;
import com.optimize.elykia.tontine.domain.TontineMemberAmountHistoryArchive;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource;
import com.optimize.elykia.tontine.domain.TontineMemberUpdateScope;
import com.optimize.elykia.tontine.domain.TontineSessionKind;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.web.dto.CreateTontineSessionDto;
import org.springframework.security.access.AccessDeniedException;
import java.text.Normalizer;
import java.time.LocalTime;
import java.util.Locale;
import com.optimize.elykia.tontine.event.TontineCollectionCancelledEvent;
import com.optimize.elykia.tontine.event.TontineCollectionEvent;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberFieldControlRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberAmountHistoryArchiveRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberAmountHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.shared.monitoring.BusinessMetricsPublisher;
import com.optimize.elykia.shared.carnet.CarnetEcartRules;
import com.optimize.elykia.tontine.domain.TontineAllocationPolicy;
import com.optimize.elykia.tontine.domain.TontineAllocationPolicyResolver;
import com.optimize.elykia.tontine.domain.TontineAmountHistoryHelper;
import com.optimize.elykia.tontine.domain.TontineProjectedBalanceCalculator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import lombok.Getter;

@Slf4j
@Service
@Transactional
@Getter
public class TontineService extends GenericService<TontineMember, Long> {

    private static final DateTimeFormatter FR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TontineSessionRepository tontineSessionRepository;
    private final TontineCollectionRepository tontineCollectionRepository;
    private TontineMemberAmountHistoryRepository tontineMemberAmountHistoryRepository;
    private TontineMemberFieldControlRepository tontineMemberFieldControlRepository;
    private TontineMemberAmountHistoryArchiveRepository tontineMemberAmountHistoryArchiveRepository;
    private final ClientService clientService;
    private final UserService userService;
    private TontineMemberRelayService tontineMemberRelayService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setTontineMemberRelayService(TontineMemberRelayService tontineMemberRelayService) {
        this.tontineMemberRelayService = tontineMemberRelayService;
    }

    private TontinePackEnrollmentService packEnrollmentService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setPackEnrollmentService(TontinePackEnrollmentService packEnrollmentService) {
        this.packEnrollmentService = packEnrollmentService;
    }
    private final ParameterService parameterService;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private BusinessMetricsPublisher metricsPublisher;
    private TontineAllocationPolicyResolver allocationPolicyResolver;
    private TontineAllocationMigrationService allocationMigrationService;
    private TontineAmountHistoryHelper amountHistoryHelper;
    private TontineCollectionPackAllocationRepository packAllocationRepository;
    private TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private com.optimize.elykia.tontine.application.DailyTontineReportReconciler dailyTontineReportReconciler;
    private java.time.Clock clock = java.time.Clock.systemDefaultZone();
    private TontineSettings tontineSettings;
    private TontineSyncRejectionService syncRejectionService;
    private TontineDeliveryReferenceService deliveryReferenceService;
    private com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository tontineDeliveryRepository;
    private TontineAvailableContributionAdjuster availableContributionAdjuster;
    private com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort;
    private TontineMembershipFeeService membershipFeeService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMembershipFeeService(TontineMembershipFeeService membershipFeeService) {
        this.membershipFeeService = membershipFeeService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setPortfolioAccessPort(com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort) {
        this.portfolioAccessPort = portfolioAccessPort;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAvailableContributionAdjuster(TontineAvailableContributionAdjuster availableContributionAdjuster) {
        this.availableContributionAdjuster = availableContributionAdjuster;
    }

    public TontineService(TontineMemberRepository repository,
                          TontineSessionRepository tontineSessionRepository,
                          TontineCollectionRepository tontineCollectionRepository,
                          ClientService clientService,
                          UserService userService,
                          ParameterService parameterService,
                          org.springframework.context.ApplicationEventPublisher eventPublisher) {
        super(repository);
        this.tontineSessionRepository = tontineSessionRepository;
        this.tontineCollectionRepository = tontineCollectionRepository;
        this.clientService = clientService;
        this.userService = userService;
        this.parameterService = parameterService;
        this.eventPublisher = eventPublisher;
    }

    @Autowired(required = false)
    public void setClock(java.time.Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Autowired(required = false)
    public void setTontineSettings(TontineSettings tontineSettings) {
        this.tontineSettings = tontineSettings;
    }

    @Autowired(required = false)
    public void setSyncRejectionService(TontineSyncRejectionService syncRejectionService) {
        this.syncRejectionService = syncRejectionService;
    }

    @Autowired(required = false)
    public void setDeliveryReferenceService(TontineDeliveryReferenceService deliveryReferenceService) {
        this.deliveryReferenceService = deliveryReferenceService;
    }

    @Autowired(required = false)
    public void setTontineDeliveryRepository(
            com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository tontineDeliveryRepository) {
        this.tontineDeliveryRepository = tontineDeliveryRepository;
    }

    @Autowired
    public void setTontineMemberAmountHistoryRepository(TontineMemberAmountHistoryRepository tontineMemberAmountHistoryRepository) {
        this.tontineMemberAmountHistoryRepository = tontineMemberAmountHistoryRepository;
    }

    @Autowired
    public void setTontineMemberFieldControlRepository(TontineMemberFieldControlRepository tontineMemberFieldControlRepository) {
        this.tontineMemberFieldControlRepository = tontineMemberFieldControlRepository;
    }

    @Autowired(required = false)
    public void setTontineMemberAmountHistoryArchiveRepository(TontineMemberAmountHistoryArchiveRepository tontineMemberAmountHistoryArchiveRepository) {
        this.tontineMemberAmountHistoryArchiveRepository = tontineMemberAmountHistoryArchiveRepository;
    }

    @Autowired(required = false)
    public void setMetricsPublisher(BusinessMetricsPublisher metricsPublisher) {
        this.metricsPublisher = metricsPublisher;
    }

    @Autowired
    public void setAllocationPolicyResolver(TontineAllocationPolicyResolver allocationPolicyResolver) {
        this.allocationPolicyResolver = allocationPolicyResolver;
    }

    @Autowired
    public void setAllocationMigrationService(TontineAllocationMigrationService allocationMigrationService) {
        this.allocationMigrationService = allocationMigrationService;
    }

    @Autowired
    public void setPackAllocationRepository(TontineCollectionPackAllocationRepository packAllocationRepository) {
        this.packAllocationRepository = packAllocationRepository;
    }

    @Autowired
    public void setAmountHistoryHelper(TontineAmountHistoryHelper amountHistoryHelper) {
        this.amountHistoryHelper = amountHistoryHelper;
    }

    @Autowired
    public void setProjectedBalanceCalculator(TontineProjectedBalanceCalculator projectedBalanceCalculator) {
        this.projectedBalanceCalculator = projectedBalanceCalculator;
    }

    @Autowired
    public void setDailyTontineReportReconciler(
            com.optimize.elykia.tontine.application.DailyTontineReportReconciler dailyTontineReportReconciler) {
        this.dailyTontineReportReconciler = dailyTontineReportReconciler;
    }

    private TontineAllocationPolicy policyFor(TontineMember member) {
        if (allocationPolicyResolver == null) {
            throw new IllegalStateException("TontineAllocationPolicyResolver non configuré");
        }
        return allocationPolicyResolver.resolve(member);
    }

    private void assertTontineWritesAllowed() {
        if (allocationMigrationService != null) {
            allocationMigrationService.assertWritesAllowed();
        }
    }

    public TontineSession getActiveSession() {
        return ensureAnnualSession(LocalDate.now(clock).getYear());
    }

    public TontineSession ensureAnnualSession(int year) {
        return ensureAnnualSession(com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId(), year);
    }

    /** Session annuelle d'une agence donnée, pour les traitements sans utilisateur connecté. */
    public TontineSession ensureAnnualSession(Long agencyId, int year) {
        Optional<TontineSession> existing = agencyId != null
                ? tontineSessionRepository.findByAgencyIdAndYearAndKind(agencyId, year, TontineSessionKind.ANNUAL)
                        .or(() -> tontineSessionRepository.findAllByYearAndKind(year, TontineSessionKind.ANNUAL).stream()
                                .filter(s -> s.getAgencyId() == null)
                                .findFirst())
                : tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL);
        return existing.orElseGet(() -> {
            TontineSession newSession = new TontineSession();
            newSession.setAgencyId(agencyId);
            newSession.setYear(year);
            newSession.setName("Session annuelle " + year);
            String baseCode = "ANNUELLE-" + year;
            String code = tontineSessionRepository.existsByCode(baseCode) && agencyId != null
                    ? "ANNUELLE-AG" + agencyId + "-" + year
                    : baseCode;
            newSession.setCode(code);
            newSession.setKind(TontineSessionKind.ANNUAL);
            newSession.setStartDate(LocalDate.of(year, 1, 1));
            newSession.setEndDate(LocalDate.of(year, 11, 30));
            newSession.setStatus(TontineSessionStatus.ACTIVE);
            newSession.setAutoCloseEnabled(Boolean.TRUE);
            newSession.setClosureRule("END_DATE");
            return tontineSessionRepository.save(newSession);
        });
    }

    public TontineSession createExtraSession(CreateTontineSessionDto dto) {
        assertCanManageSessions();
        if (dto.getEndDate() == null || dto.getStartDate() == null || !dto.getEndDate().isAfter(dto.getStartDate())) {
            throw new CustomValidationException("La date de fin doit être postérieure à la date de début.");
        }
        String name = dto.getName().trim();
        int year = dto.getStartDate().getYear();
        String code = resolveExtraSessionCode(dto.getCode(), name, year);

        TontineSession session = new TontineSession();
        session.setAgencyId(com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId());
        session.setName(name);
        session.setCode(code);
        session.setKind(TontineSessionKind.EXTRA);
        session.setYear(year);
        session.setStartDate(dto.getStartDate());
        session.setEndDate(dto.getEndDate());
        session.setStatus(TontineSessionStatus.ACTIVE);
        session.setTotalRevenue(TontineMoney.ZERO);
        session.setAutoCloseEnabled(Boolean.TRUE);
        session.setClosureRule("END_DATE");
        session.setMembershipFeeStaff(requireNonNegativeFee(dto.getMembershipFeeStaff()));
        session.setMembershipFeeCustomerSpace(requireNonNegativeFee(dto.getMembershipFeeCustomerSpace()));
        return tontineSessionRepository.save(session);
    }

    private static BigDecimal requireNonNegativeFee(BigDecimal fee) {
        BigDecimal amount = TontineMoney.of(fee);
        if (amount.signum() < 0) {
            throw new CustomValidationException("Le droit d'entrée ne peut pas être négatif.");
        }
        return amount;
    }

    public TontineSession updateCurrentSession(TontineSessionUpdateDto dto) {
        return updateSession(getActiveSession().getId(), dto);
    }

    public TontineSession updateSession(Long sessionId, TontineSessionUpdateDto dto) {
        assertCanManageSessions();
        TontineSession session = tontineSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session non trouvée"));
        if (session.getStatus() != TontineSessionStatus.ACTIVE) {
            throw new CustomValidationException("Seule une session ouverte peut être modifiée.");
        }
        if (dto.getEndDate() == null || dto.getStartDate() == null || !dto.getEndDate().isAfter(dto.getStartDate())) {
            throw new CustomValidationException("La date de fin doit être postérieure à la date de début.");
        }
        long outside = tontineCollectionRepository.countEnabledOutsideSessionRange(
                session.getId(),
                dto.getStartDate().atStartOfDay(),
                dto.getEndDate().atTime(LocalTime.MAX));
        if (outside > 0) {
            throw new CustomValidationException(
                    "Des cotisations existent en dehors de ces dates. Élargissez la période ou conservez les dates actuelles.");
        }
        int newYear = dto.getStartDate().getYear();
        if (session.getKind() == TontineSessionKind.ANNUAL) {
            Long sessionAgency = session.getAgencyId();
            Optional<TontineSession> duplicate = sessionAgency != null
                    ? tontineSessionRepository.findByAgencyIdAndYearAndKind(sessionAgency, newYear, TontineSessionKind.ANNUAL)
                    : tontineSessionRepository.findAllByYearAndKind(newYear, TontineSessionKind.ANNUAL).stream()
                            .filter(s -> s.getAgencyId() == null)
                            .findFirst();
            duplicate.filter(other -> !other.getId().equals(session.getId()))
                    .ifPresent(other -> {
                        throw new CustomValidationException("Une session annuelle existe déjà pour " + newYear + ".");
                    });
        }
        if (StringUtils.hasText(dto.getName())) {
            session.setName(dto.getName().trim());
        }
        session.setStartDate(dto.getStartDate());
        session.setEndDate(dto.getEndDate());
        session.setYear(dto.getStartDate().getYear());
        if (dto.getSocietyShareAdjustmentMode() != null
                && dto.getSocietyShareAdjustmentMode() != session.getSocietyShareAdjustmentMode()) {
            if (session.getStatus() == TontineSessionStatus.ENDED) {
                throw new CustomValidationException(
                        "La session est terminée : le réajustement de la part société ne peut plus être modifié.");
            }
            session.setSocietyShareAdjustmentMode(dto.getSocietyShareAdjustmentMode());
        }
        if (dto.getMembershipFeeStaff() != null) {
            session.setMembershipFeeStaff(requireNonNegativeFee(dto.getMembershipFeeStaff()));
        }
        if (dto.getMembershipFeeCustomerSpace() != null) {
            session.setMembershipFeeCustomerSpace(requireNonNegativeFee(dto.getMembershipFeeCustomerSpace()));
        }
        return tontineSessionRepository.save(session);
    }

    public List<TontineSession> listOperationalSessions() {
        ensureAnnualSession(LocalDate.now(clock).getYear());
        Long agencyId = com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId();
        return tontineSessionRepository.findAll().stream()
                .filter(session -> agencyId == null || session.getAgencyId() == null || agencyId.equals(session.getAgencyId()))
                .filter(session -> session.getStatus() == TontineSessionStatus.ACTIVE
                        || session.getStatus() == TontineSessionStatus.CLOSED)
                .sorted(Comparator
                        .comparing(TontineSession::getYear, Comparator.reverseOrder())
                        .thenComparing(session -> session.getKind() == TontineSessionKind.ANNUAL ? 0 : 1)
                        .thenComparing(TontineSession::getStartDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * Clôture la session de l'année en cours et passe les membres en attente de livraison.
     *
     * @deprecated Utiliser {@link TontineSessionClosureService#closeSession(Long, boolean, String)}.
     */
    @Deprecated(since = "2.35.0", forRemoval = true)
    public TontineSession closeCurrentSession() {
        TontineSession session = getActiveSession();
        if (session.getStatus() == TontineSessionStatus.CLOSED) {
            return session;
        }

        session.setStatus(TontineSessionStatus.CLOSED);
        tontineSessionRepository.save(session);

        TontineMemberRepository memberRepository = (TontineMemberRepository) getRepository();
        Pageable pageable = PageRequest.of(0, 100);
        Page<TontineMember> memberPage;
        do {
            memberPage = memberRepository.findByTontineSessionIdAndState(session.getId(), State.ENABLED, pageable);
            List<TontineMember> members = memberPage.getContent();
            if (!members.isEmpty()) {
                members.forEach(member -> {
                    if (TontineMemberDeliveryStatus.SESSION_INPROGRESS.equals(member.getDeliveryStatus())) {
                        member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
                    }
                });
                memberRepository.saveAll(members);
            }
            pageable = memberPage.nextPageable();
        } while (memberPage.hasNext());

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new com.optimize.elykia.tontine.event.TontineCollectionClosedEvent(session.getId()));
        }
        log.info("Session tontine {} clôturée manuellement pour l'année {}.", session.getId(), session.getYear());
        return session;
    }

    /**
     * @deprecated Outil E2E retiré de la production : utiliser {@link TontineSessionClosureService#reopenSession(Long, String, boolean)}.
     */
    @Deprecated(since = "2.35.0", forRemoval = true)
    @Transactional
    public TontineSession reopenCurrentSessionForE2e() {
        throw new CustomValidationException(
                "La réouverture E2E sans motif n'est plus autorisée. Utilisez POST /api/v2/tontine/sessions/{id}/reopen avec un motif.");
    }

    public Map<String, Object> registerMembers(Set<TontineMemberDto> dto) {
        Map<String, Object> response = new HashMap<>();
        List<TontineMemberRespDto> success = new ArrayList<>();
        List<TontineMemberDto> fail = new ArrayList<>();

        for (TontineMemberDto memberDto : dto) {
            try {
                TontineMemberRespDto member = registerMember(memberDto);
                success.add(member);
                response.put("success", success);
            } catch (Exception e) {
                fail.add(memberDto);
                response.put("fail", fail);
            }
        }

        return response;
    }

    /** Inscription déjà enregistrée par l'appelant avec la même mise : un envoi rejoué ne crée pas de doublon. */
    public Optional<TontineMemberRespDto> findOwnEnrolment(TontineMemberDto dto) {
        User current = userService.getCurrentUser();
        if (current == null || dto.getSessionId() == null) {
            return Optional.empty();
        }
        return getRepository()
                .findByTontineSession_IdAndClient_IdAndState(dto.getSessionId(), dto.getClientId(), State.ENABLED)
                .filter(member -> current.getUsername().equals(member.getEnrolledBy()))
                .filter(member -> dto.getAmount() != null && member.getAmount() != null
                        && TontineMoney.of(dto.getAmount()).compareTo(member.getAmount()) == 0)
                .map(TontineMemberRespDto::fromTontineMember);
    }

    public TontineMemberRespDto registerMember(TontineMemberDto dto) {
        return registerMember(dto, TontineMemberRegistrationSource.STAFF);
    }

    public TontineMemberRespDto registerMember(TontineMemberDto dto, TontineMemberRegistrationSource registrationSource) {
        assertTontineWritesAllowed();
        Client client = clientService.getById(dto.getClientId());
        client.requireActiveForNewOperation();
        com.optimize.elykia.client.api.CommercialWriteAccess.assertPromoterMayOperate(
                userService.getCurrentUser(),
                client.getId(),
                com.optimize.elykia.client.api.PortfolioActivityType.TONTINE,
                portfolioAccessPort);
        String reportCommercial = resolveEnrollmentCommercialUsername(client);
        TontineSession activeSession = resolveEnrollmentSession(dto.getSessionId());
        // RG-33 et RG-43 : après la clôture, seuls le chef de recouvrement et le gestionnaire inscrivent,
        // avec un contrôle de carnet, jusqu'à l'édition soldée.
        boolean late = activeSession.getStatus() == TontineSessionStatus.CLOSED
                && dto.isLateEnrolmentControlled()
                && TontineEnrolmentActors.mayEnrolAfterClose(userService.getCurrentUser());
        if (!late && activeSession.getStatus() != TontineSessionStatus.ACTIVE) {
            throw new CustomValidationException(
                    "La session « " + activeSession.getName() + " » n'accepte plus d'inscription.");
        }
        if (!late && activeSession.getEndDate() != null && LocalDate.now(clock).isAfter(activeSession.getEndDate())) {
            throw new CustomValidationException(
                    "La session « " + activeSession.getName() + " » est terminée.");
        }

        Optional<TontineMember> existingMember = getRepository()
                .findByTontineSession_IdAndClient_IdAndState(
                        activeSession.getId(), dto.getClientId(), State.ENABLED);
        if (existingMember.isPresent()) {
            throw new CustomValidationException(
                    "Ce client est déjà inscrit à la session « " + activeSession.getName() + " ».");
        }

        TontineMemberRegistrationSource source = registrationSource != null
                ? registrationSource
                : TontineMemberRegistrationSource.STAFF;

        List<Long> packIds = requestedPackIds(dto);
        if (packIds.isEmpty() && dto.getPackChoices() != null && !dto.getPackChoices().isEmpty()) {
            throw new CustomValidationException("Des choix d'articles sont envoyés sans pack.");
        }
        if (!packIds.isEmpty() && packEnrollmentService != null) {
            BigDecimal imposed = TontineMoney.of(packEnrollmentService.requiredDailyStake(packIds));
            if (dto.getAmount() != null && TontineMoney.of(dto.getAmount()).compareTo(imposed) != 0) {
                throw new CustomValidationException("La mise des packs choisis est de "
                        + imposed.stripTrailingZeros().toPlainString() + " FCFA par jour.");
            }
            dto.setAmount(imposed.doubleValue());
        }
        TontineStakeRules.requireMinimumDailyStake(TontineMoney.of(dto.getAmount()));

        TontineMember newMember = new TontineMember();
        newMember.setClient(client);
        newMember.setTontineSession(activeSession);
        newMember.setFrequency(dto.getFrequency());
        newMember.setRegistrationDate(LocalDateTime.now());
        newMember.setRegistrationSource(source);
        newMember.setAmount(TontineMoney.of(dto.getAmount()));
        newMember.setOperationConsentCode(dto.getOperationConsentCode());
        newMember.setSyncConsentCode(dto.getSyncConsentCode());
        String notes = normalizeNotes(dto.getNotes());
        newMember.setNotes(notes);

        applyEnrolmentOrigin(newMember, late);

        // Initialize history with the first amount
        TontineMemberAmountHistory history = new TontineMemberAmountHistory();
        history.setTontineMember(newMember);
        history.setAmount(TontineMoney.of(dto.getAmount()));
        history.setStartDate(getEffectiveMemberStartDate(newMember)); 
        history.setNotes(notes);
        
        newMember.getAmountHistory().add(history);

        TontineMember savedMember = this.create(newMember);
        if (membershipFeeService != null) {
            if (source == TontineMemberRegistrationSource.STAFF) {
                membershipFeeService.collectStaffFee(
                        savedMember,
                        activeSession,
                        client,
                        dto.getMembershipFeeAmount() == null ? null : TontineMoney.of(dto.getMembershipFeeAmount()),
                        Boolean.TRUE.equals(dto.getMembershipFeeConfirmed()));
                this.create(savedMember);
            } else {
                savedMember.setMembershipFeeAmount(membershipFeeService.feeFor(
                        activeSession, TontineMemberRegistrationSource.CUSTOMER_SPACE));
                savedMember.setMembershipFeeSource(TontineMemberRegistrationSource.CUSTOMER_SPACE);
                this.create(savedMember);
            }
        } else {
            savedMember.setMembershipFeeAmount(TontineMoney.ZERO);
            savedMember.setMembershipFeeSource(source);
        }
        if (!packIds.isEmpty() && packEnrollmentService != null) {
            packEnrollmentService.attachPacksOnEnrollment(savedMember, packIds, late, dto.getPackChoices());
        }

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new com.optimize.elykia.tontine.event.TontineMemberEnrolledEvent(
                    this,
                    reportCommercial,
                    savedMember.getClient().getFullName()));
        }
        clientService.updateTontineStatus(client.getId(), Boolean.TRUE);

        if (metricsPublisher != null) {
            metricsPublisher.tontineMemberRegistered(client.getCollector());
        }

        notifyEnrolment(savedMember);
        return TontineMemberRespDto.fromTontineMember(savedMember);
    }

    private TontineNotifier notifier;

    @org.springframework.beans.factory.annotation.Autowired
    public void setNotifier(TontineNotifier notifier) {
        this.notifier = notifier;
    }

    private void notifyEnrolment(TontineMember member) {
        if (notifier == null) {
            return;
        }
        if (member.getAcknowledgementStatus() == TontineAcknowledgementStatus.PENDING) {
            notifier.awaitingTakeCharge(member);
        } else if ("ACCEPTATION_DIRECTE".equals(member.getAcknowledgedBy())) {
            notifier.autoAcknowledged(member);
        }
        if (Boolean.TRUE.equals(member.getLateEnrolment())) {
            notifier.lateEnrolment(member);
        }
    }

    /** CH-23 : l'inscription du chef attend le commercial, sauf si l'acceptation directe est activée. */
    private void applyEnrolmentOrigin(TontineMember member, boolean late) {
        member.setLateEnrolment(late);
        User current = userService.getCurrentUser();
        if (current == null) {
            return;
        }
        member.setEnrolledBy(current.getUsername());
        if (!TontineEnrolmentActors.isRecoveryManagerOnly(current)) {
            return;
        }
        member.setEnrolmentOrigin(late ? TontineEnrolmentOrigin.CONTROL : TontineEnrolmentOrigin.OTHER);
        if (tontineSettings != null && tontineSettings.isRmEnrolmentDirectAcceptance()) {
            member.setAcknowledgementStatus(TontineAcknowledgementStatus.ACKNOWLEDGED);
            member.setAcknowledgedBy("ACCEPTATION_DIRECTE");
            member.setAcknowledgedAt(LocalDateTime.now(clock));
        } else {
            member.setAcknowledgementStatus(TontineAcknowledgementStatus.PENDING);
        }
    }

    private static List<Long> requestedPackIds(TontineMemberDto dto) {
        if (dto.getTontinePackIds() != null && !dto.getTontinePackIds().isEmpty()) {
            return dto.getTontinePackIds().stream().filter(Objects::nonNull).distinct().toList();
        }
        return dto.getTontinePackId() != null ? List.of(dto.getTontinePackId()) : List.of();
    }

    /** En pack, la mise est imposée par les offres suivies (CH-03 A). */
    private void assertStakeMatchesPacks(TontineMember member, BigDecimal requestedStake) {
        if (packEnrollmentService == null) {
            return;
        }
        BigDecimal imposed = packEnrollmentService.activePacks(member.getId()).stream()
                .map(TontineMemberPack::getDailyStake)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (imposed.signum() > 0 && requestedStake.compareTo(imposed) != 0) {
            throw new CustomValidationException("La mise de ce membre est fixée par ses packs : "
                    + imposed.stripTrailingZeros().toPlainString() + " FCFA par jour.");
        }
    }

    /** Pack pris en cours d'édition : la mise du membre augmente à partir du mois en cours. */
    public TontineMemberRespDto addMemberPack(Long memberId, Long packId) {
        assertTontineWritesAllowed();
        assertMayChangePack();
        TontineMember member = getById(memberId);
        BigDecimal addedStake = packEnrollmentService.addPack(member, packId);
        BigDecimal newStake = TontineMoney.of(member.getAmount()).add(addedStake);
        handleAmountChange(member, newStake.doubleValue(), TontineMemberUpdateScope.CURRENT_AND_FUTURE,
                "Pack ajouté");
        member.setAmount(TontineMoney.of(getApplicableAmountForDate(member, LocalDate.now(clock), LocalDate.now(clock))));
        return TontineMemberRespDto.fromTontineMember(this.update(member));
    }

    /** RG-35 : le chef de recouvrement choisit le pack à l'inscription, pas ensuite. */
    public void assertMayChangePack() {
        if (TontineEnrolmentActors.isRecoveryManagerOnly(userService.getCurrentUser())) {
            throw new CustomValidationException(
                    "Le chef de recouvrement ne change plus le pack après l'inscription.");
        }
    }

    /** Mise imposée par un changement de pack, à partir du mois en cours ; les collectes passées ne changent pas. */
    @org.springframework.context.event.EventListener
    public void onPackStakeImposed(com.optimize.elykia.tontine.event.TontineMemberStakeImposedEvent event) {
        TontineMember member = getById(event.memberId());
        if (member.getAmount() != null && member.getAmount().compareTo(event.dailyStake()) == 0) {
            return;
        }
        handleAmountChange(member, event.dailyStake().doubleValue(), TontineMemberUpdateScope.CURRENT_AND_FUTURE,
                "Changement de pack");
        member.setAmount(TontineMoney.of(getApplicableAmountForDate(member, LocalDate.now(clock), LocalDate.now(clock))));
        this.update(member);
    }

    /** Une montée de pack dont le versement est annulé revient à l'ancien pack. */
    public void revertPackRegularizations(List<Long> collectionIds) {
        if (packEnrollmentService != null) {
            collectionIds.forEach(packEnrollmentService::revertRegularization);
        }
    }

    /** Encaisse la période écoulée d'une montée de pack puis applique le nouveau pack, en une opération. */
    public TontineCollectionRespDto settlePackRegularization(
            Long historyId, BigDecimal amount, String reference, Long callerAgencyId) {
        assertTontineWritesAllowed();
        TontineMemberPackHistory history = packEnrollmentService.applyRegularizedChange(historyId, amount, callerAgencyId);
        TontineCollectionDto dto = new TontineCollectionDto();
        dto.setMemberId(history.getTontineMemberId());
        dto.setAmount(amount.doubleValue());
        dto.setReference(reference);
        dto.setNotes("Régularisation de montée de pack");
        dto.setPackRegularization(true);
        TontineCollectionRespDto collection = recordCollection(dto);
        history.setRegularizationCollectionId(collection.id());
        return collection;
    }

    public TontineMemberRespDto updateMember(Long id, TontineMemberDto dto) {
        assertTontineWritesAllowed();
        TontineMember member = getById(id);

        if (dto.getFrequency() != null) {
            member.setFrequency(dto.getFrequency());
        }

        String notes = normalizeNotes(dto.getNotes());
        if (notes != null) {
            member.setNotes(notes);
        }

        if (dto.getAmount() != null && !dto.getAmount().equals(member.getAmount())) {
            TontineMemberUpdateScope scope = dto.getUpdateScope() != null
                    ? dto.getUpdateScope()
                    : TontineMemberUpdateScope.CURRENT_AND_FUTURE;

            // Une mise ancienne sous le minimum reste telle quelle tant qu'elle n'est pas modifiée.
            BigDecimal requestedStake = TontineMoney.of(dto.getAmount());
            if (member.getAmount() == null || requestedStake.compareTo(member.getAmount()) != 0) {
                TontineStakeRules.requireMinimumDailyStake(requestedStake);
                assertStakeMatchesPacks(member, requestedStake);
            }

            // Amount has changed, handle history based on scope
            handleAmountChange(member, dto.getAmount(), scope, notes);

            // "amount" must always represent the stake applicable today.
            member.setAmount(TontineMoney.of(getApplicableAmountForDate(member, LocalDate.now(), LocalDate.now())));

            // Only GLOBAL should reallocate past collections.
            // FUTURE_ONLY and CURRENT_AND_FUTURE must keep historical allocations unchanged.
            if (scope == TontineMemberUpdateScope.GLOBAL) {
                recalculateMemberFromCollections(member);
                updateSessionRevenue(member.getTontineSession());
            }
        }

        return TontineMemberRespDto.fromTontineMember(this.update(member));
    }

    /**
     * Recule ou avance la date d'adhésion. Le début de participation suit cette date
     * (dans les limites de la session), ce qui ouvre les cotisations et rattrapages
     * depuis le nouveau jour, par exemple d'octobre vers avril.
     */
    public TontineMemberRespDto updateAdhesionDate(Long id, LocalDate registrationDate) {
        return updateAdhesionDate(id, registrationDate, false);
    }

    /**
     * Recul d'adhésion déclenché par l'acceptation d'un écart de carnet.
     * Autorisé sur la session du membre, active ou déjà clôturée.
     */
    public TontineMemberRespDto alignAdhesionForFieldControl(Long id, LocalDate registrationDate) {
        return updateAdhesionDate(id, registrationDate, true);
    }

    /**
     * Début de participation du membre, ou null si la session n'est pas chargée.
     */
    public LocalDate participationStart(TontineMember member) {
        if (member == null || member.getTontineSession() == null) {
            return null;
        }
        return getEffectiveMemberStartDate(member);
    }

    /**
     * Enregistre une mise propre à un mois encore sans cotisation.
     * Ne fait rien si elle égale la mise déjà en vigueur.
     */
    public void applyFieldControlMonthStake(Long memberId, LocalDate monthDate, Double dailyStake) {
        TontineMember member = getById(memberId);
        applyCatchupDailyStakeIfNeeded(member, monthDate, dailyStake);
        update(member);
    }

    /**
     * Corrige la mise d'un mois déjà cotisé, lue sur le carnet par le chef de recouvrement.
     * Les montants collectés ne bougent pas : seule l'allocation (jours, part société) est
     * recalculée. Aucune collecte ni dette n'est créée. Sans cotisation sur le mois,
     * se comporte comme {@link #applyFieldControlMonthStake}.
     */
    public void correctFieldControlMonthStake(Long memberId, LocalDate monthDate, Double dailyStake) {
        if (dailyStake == null || dailyStake <= 0) {
            return;
        }
        TontineMember member = getById(memberId);
        LocalDate monthStart = monthDate.withDayOfMonth(1);
        LocalDate monthEnd = monthDate.withDayOfMonth(monthDate.lengthOfMonth());
        if (sameAmount(getApplicableAmountForDate(member, monthDate, monthDate), dailyStake)) {
            return;
        }
        long existing = tontineCollectionRepository.countByTontineMember_IdAndCollectionDateBetweenAndState(
                memberId, monthStart.atStartOfDay(), monthEnd.atTime(23, 59, 59), State.ENABLED);
        if (existing == 0) {
            applyCatchupDailyStakeIfNeeded(member, monthDate, dailyStake);
            update(member);
            return;
        }
        rewriteMonthStake(member, monthStart, monthEnd, dailyStake);
        recalculateMemberFromCollections(member);
        updateSessionRevenue(member.getTontineSession());
        update(member);
    }

    private TontineMemberRespDto updateAdhesionDate(Long id, LocalDate registrationDate, boolean allowClosed) {
        assertTontineWritesAllowed();
        if (registrationDate == null) {
            throw new CustomValidationException("La date d'adhésion est obligatoire.");
        }

        TontineMember member = getById(id);
        TontineSession session = member.getTontineSession();
        boolean open = session != null && session.getStatus() == TontineSessionStatus.ACTIVE;
        boolean closed = session != null && session.getStatus() == TontineSessionStatus.CLOSED;
        if (session == null || !(open || (allowClosed && closed))) {
            throw new CustomValidationException(
                    "La date d'adhésion ne peut être modifiée que pendant la session en cours.");
        }

        LocalDate sessionStart = session.getStartDate();
        LocalDate sessionEnd = session.getEndDate();
        if (sessionStart != null && registrationDate.isBefore(sessionStart)) {
            throw new CustomValidationException(
                    "La date d'adhésion ne peut pas être antérieure au début de la session ("
                            + FR_DATE.format(sessionStart) + ").");
        }
        LocalDate latest = LocalDate.now();
        if (sessionEnd != null && sessionEnd.isBefore(latest)) {
            latest = sessionEnd;
        }
        if (registrationDate.isAfter(latest)) {
            throw new CustomValidationException(
                    "La date d'adhésion ne peut pas être postérieure au " + FR_DATE.format(latest) + ".");
        }

        if (member.getRegistrationDate() != null
                && member.getRegistrationDate().toLocalDate().equals(registrationDate)) {
            return TontineMemberRespDto.fromTontineMember(member);
        }

        List<TontineCollection> collections = tontineCollectionRepository
                .findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(member.getId(), State.ENABLED);
        if (!collections.isEmpty()) {
            LocalDate earliestCollection = collections.get(0).getCollectionDate().toLocalDate();
            if (registrationDate.isAfter(earliestCollection)) {
                throw new CustomValidationException(
                        "La date d'adhésion ne peut pas être postérieure à une cotisation déjà enregistrée ("
                                + FR_DATE.format(earliestCollection) + ").");
            }
        }

        member.setRegistrationDate(registrationDate.atStartOfDay());
        alignAmountHistoryWithAdhesion(member, participationStart(member, registrationDate));
        recalculateMemberFromCollections(member);
        updateSessionRevenue(session);
        return TontineMemberRespDto.fromTontineMember(this.update(member));
    }

    /**
     * Jour à partir duquel la mise s'applique : la date choisie, sans précéder le début de session.
     */
    private LocalDate participationStart(TontineMember member, LocalDate registrationDate) {
        LocalDate sessionStart = member.getTontineSession() != null
                ? member.getTontineSession().getStartDate()
                : null;
        if (sessionStart != null && registrationDate.isBefore(sessionStart)) {
            return sessionStart;
        }
        return registrationDate;
    }

    private void alignAmountHistoryWithAdhesion(TontineMember member, LocalDate newStart) {
        List<TontineMemberAmountHistory> history = member.getAmountHistory();
        if (history == null) {
            history = new ArrayList<>();
            member.setAmountHistory(history);
        }
        if (history.isEmpty()) {
            if (member.getAmount() == null) {
                return;
            }
            TontineMemberAmountHistory created = new TontineMemberAmountHistory();
            created.setTontineMember(member);
            created.setAmount(member.getAmount());
            created.setStartDate(newStart);
            history.add(created);
            return;
        }

        history.sort(Comparator.comparing(TontineMemberAmountHistory::getStartDate));
        LocalDate earliest = history.get(0).getStartDate();
        if (newStart.isBefore(earliest)) {
            history.get(0).setStartDate(newStart);
            return;
        }
        if (newStart.isEqual(earliest)) {
            return;
        }

        history.removeIf(entry -> entry.getEndDate() != null && entry.getEndDate().isBefore(newStart));
        for (TontineMemberAmountHistory entry : history) {
            if (entry.getStartDate().isBefore(newStart)) {
                entry.setStartDate(newStart);
            }
        }
        if (history.isEmpty() && member.getAmount() != null) {
            TontineMemberAmountHistory created = new TontineMemberAmountHistory();
            created.setTontineMember(member);
            created.setAmount(member.getAmount());
            created.setStartDate(newStart);
            history.add(created);
        }
    }

    private static String normalizeNotes(String notes) {
        return StringUtils.hasText(notes) ? notes.trim() : null;
    }

    private void handleAmountChange(TontineMember member, Double newAmount, TontineMemberUpdateScope scope,
                                    String notes) {
        if (scope == null) {
            scope = TontineMemberUpdateScope.CURRENT_AND_FUTURE; // Default behavior
        }

        LocalDate today = LocalDate.now();
        LocalDate firstDayOfCurrentMonth = today.withDayOfMonth(1);
        LocalDate firstDayOfNextMonth = today.plusMonths(1).withDayOfMonth(1);

        List<TontineMemberAmountHistory> history = member.getAmountHistory();
        
        // Sort history by start date
        history.sort(Comparator.comparing(TontineMemberAmountHistory::getStartDate));

        switch (scope) {
            case GLOBAL:
                // Archive previous history before clearing
                archiveCurrentHistoryBeforeGlobalReset(member, newAmount);
                // Clear history and create a single new entry from the beginning
                history.clear();
                TontineMemberAmountHistory globalEntry = new TontineMemberAmountHistory();
                globalEntry.setTontineMember(member);
                globalEntry.setAmount(TontineMoney.of(newAmount));
                globalEntry.setStartDate(getEffectiveMemberStartDate(member));
                globalEntry.setNotes(notes);
                history.add(globalEntry);
                break;

            case CURRENT_AND_FUTURE:
                // Close previous entry at end of last month
                // Create new entry starting first day of current month
                closeHistoryAt(history, firstDayOfCurrentMonth.minusDays(1));
                
                TontineMemberAmountHistory currentEntry = new TontineMemberAmountHistory();
                currentEntry.setTontineMember(member);
                currentEntry.setAmount(TontineMoney.of(newAmount));
                currentEntry.setStartDate(firstDayOfCurrentMonth);
                currentEntry.setNotes(notes);
                history.add(currentEntry);
                break;

            case FUTURE_ONLY:
                // Close previous entry at end of current month
                // Create new entry starting first day of next month
                closeHistoryAt(history, firstDayOfNextMonth.minusDays(1));

                TontineMemberAmountHistory futureEntry = new TontineMemberAmountHistory();
                futureEntry.setTontineMember(member);
                futureEntry.setAmount(TontineMoney.of(newAmount));
                futureEntry.setStartDate(firstDayOfNextMonth);
                futureEntry.setNotes(notes);
                history.add(futureEntry);
                break;
        }
    }

    private void closeHistoryAt(List<TontineMemberAmountHistory> history, LocalDate endDate) {
        // Find the active entry (where endDate is null or after the new endDate)
        // And close it.
        
        for (TontineMemberAmountHistory entry : history) {
            if (entry.getEndDate() == null || entry.getEndDate().isAfter(endDate)) {
                // This entry was supposed to go on, but we cut it short.
                // If the entry starts after the cut-off, it should be removed (it's in the future relative to the cut-off)
                if (entry.getStartDate().isAfter(endDate)) {
                    // This case shouldn't happen if we are just appending, but for safety with "FUTURE_ONLY" etc.
                    // If we are setting a future amount, we might be overwriting a previously set future amount.
                    // For now, let's assume we just close the current active one.
                } else {
                    entry.setEndDate(endDate);
                }
            }
        }
        // Remove entries that are completely after the new end date (if any, e.g. if we changed mind from Future to Current)
        history.removeIf(entry -> entry.getStartDate().isAfter(endDate));
    }

    /**
     * Plafond configurable d'une collecte (TONTINE_COLLECTION_MAX_FACTOR × mise, décision q. 10). Un rattrapage
     * couvre plusieurs jours d'épargne : son plafond est au moins le nombre de jours couverts × la mise, pour qu'un
     * rattrapage permis (jusqu'à TONTINE_CATCHUP_MAX_DAYS jours) ne soit jamais refusé par le plafond.
     */
    private void assertWithinCollectionCeiling(TontineMember member, Double amount, LocalDate cotisationDate,
                                               LocalDate receivedOn, boolean deliveryTopUp) {
        if (deliveryTopUp || tontineSettings == null || !TontineMoney.isPositive(member.getAmount())) {
            return;
        }
        int maxFactor = tontineSettings.collectionMaxFactor();
        if (maxFactor <= 0) {
            return;
        }
        long coveredDays = cotisationDate != null && receivedOn != null && cotisationDate.isBefore(receivedOn)
                ? java.time.temporal.ChronoUnit.DAYS.between(cotisationDate, receivedOn) + 1
                : 1;
        long factor = Math.max(maxFactor, coveredDays);
        java.math.BigDecimal maxAllowed = com.optimize.elykia.tontine.domain.TontineMoney.multiply(
                com.optimize.elykia.tontine.domain.TontineMoney.of(member.getAmount()),
                java.math.BigDecimal.valueOf(factor));
        java.math.BigDecimal requestedAmount = com.optimize.elykia.tontine.domain.TontineMoney.of(amount);
        if (com.optimize.elykia.tontine.domain.TontineMoney.exceeds(requestedAmount, maxAllowed)) {
            throw new CustomValidationException(String.format(
                    "Montant (%s FCFA) supérieur au plafond autorisé (%d × mise = %s FCFA).",
                    com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(requestedAmount),
                    factor,
                    com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(maxAllowed)));
        }
    }

    private Map<Long, BigDecimal> splitBetweenPacks(
            TontineMember member, TontineCollectionDto dto, boolean deliveryTopUp) {
        if (packEnrollmentService == null || deliveryTopUp || member.getTontinePackId() == null) {
            return Map.of();
        }
        List<TontineMemberPack> links = packEnrollmentService.activePacks(member.getId());
        // Un seul pack : tout lui revient, sans contrainte de multiple.
        if (links.size() < 2) {
            return links.isEmpty() ? Map.of()
                    : Map.of(links.getFirst().getId(), TontineMoney.of(dto.getAmount()));
        }
        return TontinePackCollectionSplit.split(TontineMoney.of(dto.getAmount()), links, dto.getCoveredPackIds());
    }

    private void savePackShares(TontineCollection collection, Map<Long, BigDecimal> shares) {
        if (packAllocationRepository == null) {
            return;
        }
        shares.forEach((memberPackId, amount) -> {
            TontineCollectionPackAllocation allocation = new TontineCollectionPackAllocation();
            allocation.setCollectionId(collection.getId());
            allocation.setMemberPackId(memberPackId);
            allocation.setAmount(amount);
            packAllocationRepository.save(allocation);
        });
    }

    public TontineCollectionRespDto recordCollection(TontineCollectionDto dto) {
        assertTontineWritesAllowed();
        // Check for duplicate reference (K1 : idempotence stricte par référence de pièce)
        if (StringUtils.hasText(dto.getReference())) {
            if (tontineCollectionRepository.existsByReference(dto.getReference())) {
                return TontineCollectionRespDto.fromTontineCollection(tontineCollectionRepository.findByReference(dto.getReference()).orElseThrow());
            }
        }

        TontineMember member = this.getById(dto.getMemberId());
        if (member.getDeliveryStatus() != null && member.getDeliveryStatus().isTerminal()) {
            throw new CustomValidationException(
                    "Ce membre est déjà livré ou soldé : aucune cotisation ne peut plus être enregistrée.");
        }

        TontineSession currentSession = member.getTontineSession() != null
                ? member.getTontineSession()
                : getActiveSession();
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);

        boolean deliveryTopUp = Boolean.TRUE.equals(dto.getIsDeliveryCollection());

        // Jour d'encaissement déclaré par le poste : jamais dans le futur ; une date passée n'est admise que pour
        // une pièce saisie hors ligne sur le téléphone du commercial (référence mobile), jamais pour une saisie web.
        LocalDate declaredReceivedOn = dto.getReceivedOn() != null
                ? dto.getReceivedOn()
                : (dto.getOperationDate() != null
                        ? com.optimize.elykia.shared.util.OperationDates.resolve(dto.getOperationDate()).toLocalDate()
                        : null);
        boolean mobileOfflineCapture = StringUtils.hasText(dto.getReference())
                && CollectorAudienceSecurity.isPromoterOnly(userService.getCurrentUser());
        if (declaredReceivedOn != null && declaredReceivedOn.isAfter(today)) {
            throw new CustomValidationException(
                    "La date d'encaissement (" + declaredReceivedOn + ") ne peut pas être postérieure à la date du jour.");
        }
        if (declaredReceivedOn != null && declaredReceivedOn.isBefore(today) && !mobileOfflineCapture) {
            throw new CustomValidationException(
                    "Seule une collecte saisie hors ligne sur le téléphone du commercial peut porter une date d'encaissement passée. "
                            + "Pour un jour d'épargne passé, saisissez un rattrapage.");
        }

        // K3 : une collecte saisie hors ligne AVANT la date de fin de session et synchronisée après clôture est conservée.
        LocalDate effectiveSessionEnd = currentSession.effectiveEndDate();
        LocalDate capturedDate = mobileOfflineCapture ? declaredReceivedOn : null;
        boolean offlineCapturedBeforeClose = !deliveryTopUp
                && TontineSessionStatus.CLOSED.equals(currentSession.getStatus())
                && capturedDate != null
                && effectiveSessionEnd != null
                && !capturedDate.isAfter(effectiveSessionEnd);

        TontineDelivery linkedDelivery = null;
        String deliveryClientReference = null;
        if (deliveryTopUp) {
            DeliveryTopUpLink link = resolveDeliveryTopUp(member, dto.getAmount(), dto.getDeliveryId(), dto.getDeliveryReference());
            linkedDelivery = link.delivery();
            deliveryClientReference = link.clientReference();
        } else if (!offlineCapturedBeforeClose) {
            currentSession = requireWritableSession(member);
        }

        Client client = member.getClient();
        assertPromoterCanOperateOnTontineMember(userService.getCurrentUser(), member, client);

        LocalDateTime operationDateTime = dto.getOperationDate() != null
                ? com.optimize.elykia.shared.util.OperationDates.resolve(dto.getOperationDate())
                : now;
        LocalDate receivedOn = dto.getReceivedOn() != null
                ? dto.getReceivedOn()
                : (dto.getOperationDate() != null ? operationDateTime.toLocalDate() : today);

        LocalDate requestedCotisation = dto.getCotisationDate() != null
                ? dto.getCotisationDate()
                : dto.getCollectionDate();
        assertWithinCollectionCeiling(member, dto.getAmount(), requestedCotisation, receivedOn,
                deliveryTopUp || dto.isPackRegularization());
        Map<Long, BigDecimal> packShares = splitBetweenPacks(member, dto, deliveryTopUp);

        // Une saisie hors ligne du téléphone garde son jour : la synchronisation ne la redate pas à aujourd'hui.
        boolean keptOfflineDay = offlineCapturedBeforeClose
                || (mobileOfflineCapture && receivedOn.isBefore(today));
        LocalDate allocationDate = keptOfflineDay ? receivedOn : today;
        LocalDateTime collectionDateTime = keptOfflineDay ? operationDateTime : now;

        // Date du jour (ou absente) = collecte live. Seule une date strictement passée est un rattrapage.
        if (requestedCotisation != null && requestedCotisation.isBefore(receivedOn)) {
            validateCatchupCollectionDate(member, currentSession, requestedCotisation, receivedOn);
            allocationDate = requestedCotisation;
            collectionDateTime = requestedCotisation.atStartOfDay();

            if (dto.getCatchupDailyStake() != null) {
                applyCatchupDailyStakeIfNeeded(member, allocationDate, dto.getCatchupDailyStake());
            }
        } else if (requestedCotisation != null && requestedCotisation.isAfter(today)) {
            throw new CustomValidationException(
                    "La date de cotisation ne peut pas être postérieure à la date du jour.");
        }

        // Propriétaire métier = collector tontine du client (pas l'opérateur RM/secrétaire).
        String commercialUsername = resolveCollectionCommercialUsername(member);

        TontineCollection collection = new TontineCollection();
        collection.setTontineMember(member);
        collection.setAmount(TontineMoney.of(dto.getAmount()));
        collection.setIsDeliveryCollection(
                Objects.nonNull(dto.getIsDeliveryCollection()) ? dto.getIsDeliveryCollection() : Boolean.FALSE);
        collection.setBalanceTopUp(deliveryTopUp);
        if (linkedDelivery != null) {
            collection.setTontineDeliveryId(linkedDelivery.getId());
            if (deliveryClientReference == null) {
                deliveryClientReference = linkedDelivery.getReference();
            }
        }
        if (deliveryClientReference != null && !deliveryClientReference.isBlank()) {
            collection.setDeliveryClientReference(deliveryClientReference.trim());
        }
        collection.setCollectionDate(collectionDateTime);
        collection.setOperationDate(operationDateTime);
        // Deux dates explicites (lot 5) : cotisationDate = jour d'épargne ; receivedOn = jour réel d'encaissement Finance.
        collection.setCotisationDate(allocationDate);
        collection.setReceivedOn(receivedOn);
        collection.setAccountingDate(allocationDate);
        collection.setCommercialUsername(commercialUsername);
        if (deliveryReferenceService != null) {
            collection.setAuthenticityCode(deliveryReferenceService.resolveAuthenticityCode(null));
        }

        if (StringUtils.hasText(dto.getReference())) {
            collection.setReference(dto.getReference());
        }

        if (StringUtils.hasText(dto.getNotes())) {
            collection.setNotes(dto.getNotes());
        } else if (requestedCotisation != null && requestedCotisation.isBefore(receivedOn)) {
            collection.setNotes("Rattrapage");
        }

        collection.setOperationConsentCode(dto.getOperationConsentCode());
        collection.setConfirmedAmount(TontineMoney.of(dto.getConfirmedAmount()));
        collection.setSyncConsentCode(dto.getSyncConsentCode());
        collection.setAdvanceToNextMonth(
                dto.getAdvanceToNextMonth() != null ? dto.getAdvanceToNextMonth() : Boolean.FALSE);
        collection.setContributionMonth(allocationDate.withDayOfMonth(1));

        List<TontineCollection> collectionsForReplay = new ArrayList<>(
                tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(
                        member.getId(), State.ENABLED));
        collectionsForReplay.add(collection);
        recalculateMemberFromCollections(member, collectionsForReplay);

        super.update(member);
        updateSessionRevenue(member.getTontineSession());

        TontineCollection savedCollection = tontineCollectionRepository.save(collection);
        savePackShares(savedCollection, packShares);

        if (syncRejectionService != null && StringUtils.hasText(savedCollection.getReference())) {
            syncRejectionService.markResolved(
                    savedCollection.getReference(),
                    com.optimize.elykia.tontine.domain.TontineSyncItemType.COLLECTION,
                    savedCollection.getId());
        }

        if (metricsPublisher != null) {
            metricsPublisher.tontineCollectionRecorded(savedCollection.getCommercialUsername(), dto.getAmount());
        }

        // Event : même commercial que la ligne ; receivedOn = jour réel d'encaissement pour le registre Finance.
        if (eventPublisher != null) {
            LocalDate cotisationDay = savedCollection.getCotisationDate() != null
                    ? savedCollection.getCotisationDate()
                    : savedCollection.getCollectionDate().toLocalDate();
            LocalDate captureDate = savedCollection.getCreatedDate() != null
                    ? savedCollection.getCreatedDate().toLocalDate()
                    : today;
            LocalDate cashReceiptDate = savedCollection.getReceivedOn() != null
                    ? savedCollection.getReceivedOn()
                    : captureDate;
            eventPublisher.publishEvent(new com.optimize.elykia.tontine.event.TontineCollectionEvent(
                    this,
                    TontineMoney.toNullableDouble(savedCollection.getAmount()),
                    savedCollection.getCommercialUsername(),
                    member.getClient().getFullName(),
                    cotisationDay,
                    captureDate,
                    cashReceiptDate,
                    savedCollection.getId(),
                    savedCollection.getReference()));
        }

        return TontineCollectionRespDto.fromTontineCollection(savedCollection);
    }

    public record FieldControlTontinePosting(
            Long collectionId,
            String reference,
            String commercialUsername,
            String clientName,
            LocalDate operationDate,
            double amount,
            boolean alreadyExisted) {
    }

    /**
     * Collecte interne d'un écart de carnet. Le commercial est celui de la ligne contrôlée,
     * pas le collecteur actuel du client, et l'opérateur n'a pas à être ce commercial.
     * L'événement de caisse est publié par {@link #publishFieldControlCollection}.
     */
    public FieldControlTontinePosting recordFieldControlCollection(
            Long memberId,
            double amount,
            LocalDate operationDate,
            String commercialUsername,
            String reference) {
        assertTontineWritesAllowed();
        if (StringUtils.hasText(reference) && tontineCollectionRepository.existsByReference(reference)) {
            TontineCollection existing = tontineCollectionRepository.findByReference(reference).orElseThrow();
            return toFieldControlPosting(existing, true);
        }
        if (!StringUtils.hasText(commercialUsername)) {
            throw new CustomValidationException("Le commercial de la ligne de carnet est obligatoire.");
        }
        if (amount <= 0.5d) {
            throw new CustomValidationException("Le montant de la mise de carnet est nul.");
        }
        TontineMember member = getById(memberId);
        TontineSession currentSession = member.getTontineSession();
        if (currentSession == null
                || (currentSession.getStatus() != TontineSessionStatus.ACTIVE
                && currentSession.getStatus() != TontineSessionStatus.CLOSED)) {
            throw new CustomValidationException(
                    "La session de ce membre ne permet plus d'enregistrer une collecte de contrôle carnet.");
        }
        LocalDate today = LocalDate.now();
        LocalDate allocationDate = today;
        LocalDateTime collectionDateTime = LocalDateTime.now();
        boolean catchup = operationDate != null && operationDate.isBefore(today);
        if (catchup) {
            validateCatchupCollectionDate(member, currentSession, operationDate);
            allocationDate = operationDate;
            collectionDateTime = operationDate.atStartOfDay();
        } else if (operationDate != null && operationDate.isAfter(today)) {
            throw new CustomValidationException(
                    "La date de rattrapage doit être strictement antérieure à la date du jour.");
        }

        TontineCollection collection = new TontineCollection();
        collection.setTontineMember(member);
        collection.setAmount(TontineMoney.of(amount));
        collection.setIsDeliveryCollection(Boolean.FALSE);
        collection.setCollectionDate(collectionDateTime);
        collection.setOperationDate(LocalDateTime.now());
        collection.setAccountingDate(allocationDate);
        collection.setCommercialUsername(commercialUsername.trim());
        collection.setReference(reference);
        collection.setNotes(catchup ? "Rattrapage contrôle carnet" : "Contrôle carnet");
        collection.setAdvanceToNextMonth(Boolean.FALSE);
        collection.setContributionMonth(allocationDate.withDayOfMonth(1));

        List<TontineCollection> collectionsForReplay = new ArrayList<>(
                tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(
                        member.getId(), State.ENABLED));
        collectionsForReplay.add(collection);
        recalculateMemberFromCollections(member, collectionsForReplay);
        super.update(member);
        updateSessionRevenue(member.getTontineSession());
        TontineCollection saved = tontineCollectionRepository.save(collection);
        if (metricsPublisher != null) {
            metricsPublisher.tontineCollectionRecorded(saved.getCommercialUsername(), amount);
        }
        return toFieldControlPosting(saved, false);
    }

    /**
     * Retire l'excédent d'un mois (système supérieur au carnet) pour un commercial.
     * Les cotisations les plus récentes sont annulées en premier. Si la dernière dépasse
     * le reste à annuler, elle est recréée au montant encore conforme au carnet.
     *
     * <p>Seules les cotisations enregistrées jusqu'à {@code snapshotAt} (instant où le contrôle a
     * figé le montant système) peuvent être annulées : celles enregistrées après ne font pas
     * partie du contrôle et restent intactes. {@code snapshotAt} null = aucune borne.
     *
     * @return le montant réellement retiré
     */
    @Transactional
    public double reduceFieldControlExcess(
            Long memberId,
            String commercialUsername,
            int year,
            int month,
            double excess,
            LocalDateTime snapshotAt) {
        if (!CarnetEcartRules.isPositive(excess)) {
            return 0d;
        }
        if (!StringUtils.hasText(commercialUsername)) {
            throw new CustomValidationException("Le commercial de la ligne de carnet est obligatoire.");
        }
        String commercial = commercialUsername.trim();
        List<TontineCollection> newestFirst = tontineCollectionRepository
                .findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(memberId, State.ENABLED)
                .stream()
                .filter(collection -> matchesCommercialMonth(collection, commercial, year, month))
                .filter(collection -> recordedBy(collection, snapshotAt))
                .sorted(Comparator.comparing(TontineCollection::getCollectionDate).reversed()
                        .thenComparing(TontineCollection::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        List<CarnetEcartRules.MonthCollection> slices = newestFirst.stream()
                .map(collection -> new CarnetEcartRules.MonthCollection(
                        collection.getId(),
                        TontineMoney.toNullableDouble(collection.getAmount())))
                .toList();
        List<CarnetEcartRules.ReductionStep> steps = CarnetEcartRules.planMonthReduction(slices, excess);
        Map<Long, TontineCollection> byId = new HashMap<>();
        for (TontineCollection collection : newestFirst) {
            byId.put(collection.getId(), collection);
        }
        double removed = 0d;
        for (CarnetEcartRules.ReductionStep step : steps) {
            TontineCollection collection = byId.get(step.collectionId());
            if (collection == null || collection.getCollectionDate() == null) {
                throw new CustomValidationException("Cotisation introuvable pour annuler l'excédent du carnet.");
            }
            double amount = TontineMoney.toDouble(collection.getAmount());
            LocalDate day = collection.getCollectionDate().toLocalDate();
            cancelCollection(collection.getId());
            double keep = step.keepAmount();
            removed += amount - keep;
            if (keep > CarnetEcartRules.MONEY_EPSILON) {
                recordFieldControlCollection(
                        memberId,
                        keep,
                        day,
                        commercial,
                        "FC-TONTINE-KEEP-" + collection.getId());
                if (dailyTontineReportReconciler != null) {
                    dailyTontineReportReconciler.reconcile(commercial, day);
                    LocalDate today = LocalDate.now();
                    if (day.isBefore(today)) {
                        dailyTontineReportReconciler.reconcile(commercial, today);
                    }
                }
            }
        }
        return removed;
    }

    /** Vrai si la cotisation existait déjà à l'instant du snapshot du contrôle (ou si aucune borne). */
    static boolean recordedBy(TontineCollection collection, LocalDateTime snapshotAt) {
        if (snapshotAt == null || collection.getCreatedDate() == null) {
            return true;
        }
        return !collection.getCreatedDate().isAfter(snapshotAt);
    }

    private static boolean matchesCommercialMonth(
            TontineCollection collection,
            String commercial,
            int year,
            int month) {
        if (collection.getCollectionDate() == null || collection.getCommercialUsername() == null) {
            return false;
        }
        return collection.getCollectionDate().getYear() == year
                && collection.getCollectionDate().getMonthValue() == month
                && commercial.equalsIgnoreCase(collection.getCommercialUsername().trim());
    }

    public void publishFieldControlCollection(FieldControlTontinePosting posting) {
        if (posting == null || posting.alreadyExisted() || eventPublisher == null) {
            return;
        }
        LocalDate operationDate = posting.operationDate() != null ? posting.operationDate() : LocalDate.now();
        eventPublisher.publishEvent(new TontineCollectionEvent(
                this,
                posting.amount(),
                posting.commercialUsername(),
                posting.clientName(),
                operationDate,
                LocalDate.now(),
                posting.collectionId(),
                posting.reference()));
    }

    private FieldControlTontinePosting toFieldControlPosting(TontineCollection collection, boolean alreadyExisted) {
        String clientName = collection.getTontineMember() != null && collection.getTontineMember().getClient() != null
                ? collection.getTontineMember().getClient().getFullName()
                : null;
        LocalDate operationDate = collection.getCollectionDate() != null
                ? collection.getCollectionDate().toLocalDate()
                : LocalDate.now();
        return new FieldControlTontinePosting(
                collection.getId(),
                collection.getReference(),
                collection.getCommercialUsername(),
                clientName,
                operationDate,
                TontineMoney.toNullableDouble(collection.getAmount()),
                alreadyExisted);
    }

    public TontineCatchupPreviewDto getCatchupPreview(Long memberId, LocalDate collectionDate) {
        TontineMember member = getById(memberId);
        TontineSession currentSession = member.getTontineSession() != null
                ? member.getTontineSession()
                : getActiveSession();
        validateCatchupCollectionDate(member, currentSession, collectionDate);

        LocalDate monthStart = collectionDate.withDayOfMonth(1);
        LocalDate monthEnd = collectionDate.withDayOfMonth(collectionDate.lengthOfMonth());

        long existingCollectionsCount = tontineCollectionRepository.countByTontineMember_IdAndCollectionDateBetweenAndState(
                memberId,
                monthStart.atStartOfDay(),
                monthEnd.atTime(23, 59, 59),
                State.ENABLED);

        java.math.BigDecimal applicable = getApplicableAmountForDate(member, collectionDate, collectionDate);
        return new TontineCatchupPreviewDto(
                collectionDate,
                monthStart,
                monthEnd,
                TontineMoney.toDouble(applicable != null ? applicable : member.getAmount()),
                existingCollectionsCount > 0,
                existingCollectionsCount);
    }

    private void applyCatchupDailyStakeIfNeeded(TontineMember member, LocalDate allocationDate, Double catchupDailyStake) {
        if (catchupDailyStake == null || catchupDailyStake <= 0) {
            return;
        }

        LocalDate monthStart = allocationDate.withDayOfMonth(1);
        LocalDate monthEnd = allocationDate.withDayOfMonth(allocationDate.lengthOfMonth());
        LocalDateTime monthStartDateTime = monthStart.atStartOfDay();
        LocalDateTime monthEndDateTime = monthEnd.atTime(23, 59, 59);

        java.math.BigDecimal currentApplicable = getApplicableAmountForDate(member, allocationDate, allocationDate);
        if (sameAmount(currentApplicable, catchupDailyStake)) {
            return;
        }

        long existingCollectionsInMonth = tontineCollectionRepository.countByTontineMember_IdAndCollectionDateBetweenAndState(
                member.getId(), monthStartDateTime, monthEndDateTime, State.ENABLED);
        if (existingCollectionsInMonth > 0) {
            throw new CustomValidationException(
                    "Impossible de modifier la mise pour ce mois : des collectes existent déjà sur la période.");
        }

        rewriteMonthStake(member, monthStart, monthEnd, catchupDailyStake);
    }

    private void rewriteMonthStake(
            TontineMember member, LocalDate monthStart, LocalDate monthEnd, Double catchupDailyStake) {
        List<TontineMemberAmountHistory> history = member.getAmountHistory();
        if (history == null) {
            history = new ArrayList<>();
            member.setAmountHistory(history);
        }
        history.sort(Comparator.comparing(TontineMemberAmountHistory::getStartDate));

        // Close or remove entries overlapping the target month.
        for (TontineMemberAmountHistory entry : history) {
            boolean startsBeforeOrInMonth = !entry.getStartDate().isAfter(monthEnd);
            boolean endsAfterOrInMonth = entry.getEndDate() == null || !entry.getEndDate().isBefore(monthStart);
            if (!(startsBeforeOrInMonth && endsAfterOrInMonth)) {
                continue;
            }

            if (entry.getStartDate().isBefore(monthStart)) {
                entry.setEndDate(monthStart.minusDays(1));
            } else {
                entry.setEndDate(monthStart.minusDays(1));
            }
        }
        history.removeIf(entry -> entry.getEndDate() != null && entry.getStartDate().isAfter(entry.getEndDate()));

        // Add month-specific stake.
        TontineMemberAmountHistory monthEntry = new TontineMemberAmountHistory();
        monthEntry.setTontineMember(member);
        monthEntry.setAmount(TontineMoney.of(catchupDailyStake));
        monthEntry.setStartDate(monthStart);
        monthEntry.setEndDate(monthEnd);
        history.add(monthEntry);

        // Re-open historical rate from next month if needed.
        LocalDate nextMonthStart = monthEnd.plusDays(1);
        java.math.BigDecimal nextAmount = getApplicableAmountForDate(member, nextMonthStart, nextMonthStart);
        if (!sameAmount(nextAmount, catchupDailyStake)) {
            TontineMemberAmountHistory nextEntry = new TontineMemberAmountHistory();
            nextEntry.setTontineMember(member);
            nextEntry.setAmount(nextAmount);
            nextEntry.setStartDate(nextMonthStart);
            nextEntry.setEndDate(null);
            history.add(nextEntry);
        }

        history.sort(Comparator.comparing(TontineMemberAmountHistory::getStartDate));
    }

    private boolean sameAmount(java.math.BigDecimal left, Double right) {
        if (left == null && right == null) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        return TontineMoney.equalsExact(left, TontineMoney.of(right));
    }

    public TontineCollectionRespDto cancelCollection(Long collectionId) {
        assertTontineWritesAllowed();
        TontineCollection collection = tontineCollectionRepository.findById(collectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Collecte introuvable."));

        if (State.DELETED.equals(collection.getState())) {
            throw new CustomValidationException("Cette collecte est déjà annulée.");
        }

        TontineMember member = collection.getTontineMember();
        if (member == null) {
            throw new CustomValidationException("Membre associé à la collecte introuvable.");
        }
        if (member.getDeliveryStatus() != null && member.getDeliveryStatus().isTerminal()) {
            throw new CustomValidationException(
                    "Impossible d'annuler une collecte d'un membre déjà livré ou soldé.");
        }

        // K6 : l'annulation ne doit pas découvrir une commande validée ou prête.
        if (member.getDeliveryStatus() != null && member.getDeliveryStatus().isReadyOrValidated()) {
            com.optimize.elykia.tontine.domain.TontineDelivery delivery = member.getDelivery();
            if (delivery == null && tontineDeliveryRepository != null) {
                delivery = tontineDeliveryRepository.findByTontineMemberId(member.getId()).orElse(null);
            }
            if (delivery != null) {
                java.math.BigDecimal orderTotal = com.optimize.elykia.tontine.domain.TontineMoney.of(delivery.getTotalAmount());
                java.math.BigDecimal currentAvailable = com.optimize.elykia.tontine.domain.TontineMoney.of(member.getAvailableContribution());
                java.math.BigDecimal collectionNet = com.optimize.elykia.tontine.domain.TontineMoney.maxZero(
                        com.optimize.elykia.tontine.domain.TontineMoney.subtract(
                                com.optimize.elykia.tontine.domain.TontineMoney.of(collection.getAmount()),
                                com.optimize.elykia.tontine.domain.TontineMoney.of(collection.getSocietyShareAmount())));
                java.math.BigDecimal balanceAfter = com.optimize.elykia.tontine.domain.TontineMoney.maxZero(
                        com.optimize.elykia.tontine.domain.TontineMoney.subtract(currentAvailable, collectionNet));
                if (com.optimize.elykia.tontine.domain.TontineMoney.exceeds(orderTotal, balanceAfter)) {
                    java.math.BigDecimal gap = com.optimize.elykia.tontine.domain.TontineMoney.subtract(orderTotal, balanceAfter);
                    throw new CustomValidationException(String.format(
                            "Annulation impossible : commande validée de %s F, solde après annulation %s F (écart %s F). Ramenez d'abord la commande au solde.",
                            com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(orderTotal),
                            com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(balanceAfter),
                            com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(gap)));
                }
            }
        }

        LocalDate today = LocalDate.now(clock);
        LocalDate operationDate = collection.getCotisationDate() != null
                ? collection.getCotisationDate()
                : (collection.getCollectionDate() != null ? collection.getCollectionDate().toLocalDate() : today);
        LocalDate captureDate = collection.getCreatedDate() != null
                ? collection.getCreatedDate().toLocalDate()
                : operationDate;
        LocalDate receivedOn = collection.getReceivedOn() != null ? collection.getReceivedOn() : captureDate;

        collection.setState(State.DELETED);
        tontineCollectionRepository.save(collection);
        revertPackRegularizations(List.of(collection.getId()));

        recalculateMemberFromCollections(member);
        super.update(member);
        updateSessionRevenue(member.getTontineSession());

        // IMPORTANT : utiliser le commercial persisté sur la collecte (historique),
        // pas client.tontineCollector actuel — après réaffectation A→B, l'annulation
        // d'une collecte faite sous A doit impacter uniquement le rapport de A.
        String reportCommercial = collection.getCommercialUsername();
        if (dailyTontineReportReconciler != null && StringUtils.hasText(reportCommercial)) {
            dailyTontineReportReconciler.reconcile(reportCommercial, operationDate);
            if (!captureDate.equals(operationDate)) {
                dailyTontineReportReconciler.reconcile(reportCommercial, captureDate);
            }
        }

        if (eventPublisher != null) {
            String clientName = member.getClient() != null ? member.getClient().getFullName() : "N/A";
            eventPublisher.publishEvent(new TontineCollectionCancelledEvent(
                    this,
                    TontineMoney.toNullableDouble(collection.getAmount()),
                    reportCommercial,
                    clientName,
                    collection.getReference(),
                    collection.getId(),
                    operationDate,
                    captureDate,
                    receivedOn));
        }

        return TontineCollectionRespDto.fromId(collection.getId());
    }

    /**
     * Commercial propriétaire de la collecte / du rapport = collector tontine du client
     * au moment de la saisie (y compris si l'opérateur est RM ou secrétaire).
     */
    private void assertPromoterCanOperateOnTontineMember(User user, TontineMember member, Client client) {
        if (!CollectorAudienceSecurity.isPromoterOnly(user)) {
            return;
        }
        if (tontineMemberRelayService != null
                && tontineMemberRelayService.canCommercialOperateOnMember(user.getUsername(), member)) {
            return;
        }
        CollectorAudienceSecurity.assertPromoterOwnsTontineCollector(
                user, client != null ? client.getTontineCollector() : null);
        if (client != null) {
            com.optimize.elykia.client.api.CommercialWriteAccess.assertPromoterMayOperate(
                    user, client.getId(),
                    com.optimize.elykia.client.api.PortfolioActivityType.TONTINE,
                    portfolioAccessPort);
        }
    }

    private String resolveCollectionCommercialUsername(TontineMember member) {
        User current = userService.getCurrentUser();
        if (current != null && CollectorAudienceSecurity.isPromoterOnly(current)
                && tontineMemberRelayService != null
                && tontineMemberRelayService.canCommercialOperateOnMember(current.getUsername(), member)) {
            return current.getUsername();
        }
        Client client = member.getClient();
        if (client == null || !StringUtils.hasText(client.getTontineCollector())) {
            throw new CustomValidationException(
                    "Le client n'a pas de commercial tontine associé : impossible d'enregistrer la collecte.");
        }
        return client.getTontineCollector();
    }

    /**
     * Le rapport journalier est réservé aux commerciaux : l'adhésion (y compris auto-inscription
     * Espace Client) est imputée au commercial tontine du client, jamais à l'auteur de la saisie.
     */
    private String resolveEnrollmentCommercialUsername(Client client) {
        if (client == null || !StringUtils.hasText(client.getTontineCollector())) {
            throw new CustomValidationException(
                    "Le client n'a pas de commercial tontine associé : impossible d'enregistrer l'adhésion.");
        }
        return client.getTontineCollector().trim();
    }

    private void recalculateMemberFromCollections(TontineMember member) {
        List<TontineCollection> enabledCollections = tontineCollectionRepository
                .findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(member.getId(), State.ENABLED);
        recalculateMemberFromCollections(member, enabledCollections);
        tontineCollectionRepository.saveAll(enabledCollections);
    }

    private void recalculateMemberFromCollections(TontineMember member, List<TontineCollection> collections) {
        policyFor(member).recalculateMemberFromCollections(member, collections);
        if (availableContributionAdjuster != null) {
            availableContributionAdjuster.subtractActiveSettlements(member);
        }
    }

    private TontineSession resolveEnrollmentSession(Long sessionId) {
        if (sessionId == null) {
            return getActiveSession();
        }
        return tontineSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session non trouvée"));
    }

    private TontineSession requireWritableSession(TontineMember member) {
        TontineSession session = member.getTontineSession() != null
                ? member.getTontineSession()
                : getActiveSession();
        if (!TontineSessionStatus.ACTIVE.equals(session.getStatus())) {
            throw new CustomValidationException(
                    "La session « " + sessionLabel(session) + " » est clôturée. Vous ne pouvez plus enregistrer de collecte.");
        }
        LocalDate today = LocalDate.now(clock);
        if (session.getStartDate() != null && today.isBefore(session.getStartDate())) {
            throw new CustomValidationException(
                    "La session « " + sessionLabel(session) + " » n'a pas encore commencé.");
        }
        LocalDate effectiveEnd = session.effectiveEndDate();
        if (effectiveEnd != null && today.isAfter(effectiveEnd)) {
            throw new CustomValidationException(
                    "La session « " + sessionLabel(session) + " » est terminée. Vous ne pouvez plus enregistrer de collecte.");
        }
        return session;
    }

    private void assertCanManageSessions() {
        User current = userService != null ? userService.getCurrentUser() : null;
        boolean allowed = current != null && (current.is(UserProfilConstant.GESTIONNAIRE)
                || current.is(UserProfilConstant.ADMIN)
                || current.is(UserProfilConstant.SU));
        if (!allowed) {
            throw new AccessDeniedException(
                    "Seul un gestionnaire, un admin ou un super-admin peut créer ou modifier une session de tontine.");
        }
    }

    private String resolveExtraSessionCode(String requestedCode, String name, int year) {
        String code = StringUtils.hasText(requestedCode)
                ? requestedCode.trim().toUpperCase(Locale.ROOT).replace(' ', '-')
                : buildSessionCode(name, year);
        if (code.startsWith("ANNUELLE-")) {
            throw new CustomValidationException("Ce code est réservé à la session annuelle.");
        }
        if (!code.matches("[A-Z0-9][A-Z0-9-]{0,38}")) {
            throw new CustomValidationException("Le code de session ne peut contenir que des lettres, des chiffres et des tirets.");
        }
        if (tontineSessionRepository.existsByCode(code)) {
            throw new CustomValidationException("Ce code de session est déjà utilisé.");
        }
        return code;
    }

    private String buildSessionCode(String name, int year) {
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = normalized.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-").replaceAll("^-|-$", "");
        if (!StringUtils.hasText(slug)) {
            slug = "SESSION";
        }
        if (slug.length() > 24) {
            slug = slug.substring(0, 24).replaceAll("-$", "");
        }
        String base = slug + "-" + year;
        String code = base;
        int suffix = 2;
        while (tontineSessionRepository.existsByCode(code) || code.startsWith("ANNUELLE-")) {
            code = base + "-" + suffix++;
        }
        return code;
    }

    private String sessionLabel(TontineSession session) {
        if (session != null && StringUtils.hasText(session.getName())) {
            return session.getName();
        }
        return session != null && session.getYear() != null
                ? "Session " + session.getYear()
                : "Session";
    }

    private void validateCatchupCollectionDate(TontineMember member, TontineSession session, LocalDate collectionDate) {
        validateCatchupCollectionDate(member, session, collectionDate, LocalDate.now(clock));
    }

    private void validateCatchupCollectionDate(
            TontineMember member, TontineSession session, LocalDate collectionDate, LocalDate referenceDate) {
        LocalDate ref = referenceDate != null ? referenceDate : LocalDate.now(clock);
        if (!collectionDate.isBefore(ref)) {
            throw new CustomValidationException(
                    "La date de rattrapage doit être strictement antérieure à la date du jour.");
        }

        if (tontineSettings != null) {
            int maxDays = tontineSettings.catchupMaxDays();
            if (maxDays > 0 && collectionDate.isBefore(ref.minusDays(maxDays))) {
                throw new CustomValidationException(
                        "Un rattrapage ne peut pas remonter à plus de " + maxDays + " jour(s) en arrière.");
            }
        }

        LocalDate effectiveStart = getEffectiveMemberStartDate(member);
        if (collectionDate.isBefore(effectiveStart)) {
            throw new CustomValidationException(
                    "La date de rattrapage ne peut pas être antérieure au début de participation du membre ("
                            + effectiveStart + ").");
        }

        LocalDate effectiveEnd = session.effectiveEndDate();
        if (effectiveEnd != null && collectionDate.isAfter(effectiveEnd)) {
            throw new CustomValidationException(
                    "La date de rattrapage ne peut pas être postérieure à la fin de la session ("
                            + effectiveEnd + ").");
        }
    }

    private LocalDate getEffectiveMemberStartDate(TontineMember member) {
        if (amountHistoryHelper != null) {
            return amountHistoryHelper.getEffectiveMemberStartDate(member);
        }
        LocalDate startDate = member.getTontineSession().getStartDate();
        boolean useRegistrationDate = parameterService.isEnabled("USE_MEMBER_REGISTRATION_DATE_FOR_SHARE");
        if (useRegistrationDate && member.getRegistrationDate() != null) {
            LocalDate regDate = member.getRegistrationDate().toLocalDate();
            if (regDate.isAfter(startDate)) {
                startDate = regDate;
            }
        }
        return startDate;
    }

    double calculateTargetSocietyShare(TontineMember member, LocalDate upToDateInclusive) {
        return TontineMoney.toDouble(policyFor(member).calculateTargetSocietyShare(member, upToDateInclusive));
    }

    private java.math.BigDecimal getApplicableAmountForDate(TontineMember member, LocalDate date, LocalDate referenceDate) {
        if (amountHistoryHelper != null) {
            return amountHistoryHelper.getApplicableAmountForDate(member, date, referenceDate);
        }
        LocalDate lookupDate = date.withDayOfMonth(date.lengthOfMonth());
        if (lookupDate.isAfter(referenceDate)) {
            lookupDate = referenceDate;
        }
        final LocalDate endOfMonth = lookupDate;

        return member.getAmountHistory().stream()
                .filter(h -> !h.getStartDate().isAfter(endOfMonth))
                .filter(h -> h.getEndDate() == null || !h.getEndDate().isBefore(endOfMonth))
                .sorted(Comparator.comparing(TontineMemberAmountHistory::getStartDate).reversed())
                .map(TontineMemberAmountHistory::getAmount)
                .findFirst()
                .orElse(member.getAmount());
    }

    public TontineAllocationMigrationStatusDto getAllocationMigrationStatus() {
        if (allocationMigrationService == null) {
            return TontineAllocationMigrationStatusDto.idle();
        }
        TontineAllocationMigrationRun run = allocationMigrationService.getLatestActiveOrRecentRun();
        if (run == null) {
            return TontineAllocationMigrationStatusDto.idle();
        }
        if (run.getStatus() == com.optimize.elykia.tontine.domain.TontineAllocationMigrationRunStatus.PENDING
                || run.getStatus() == com.optimize.elykia.tontine.domain.TontineAllocationMigrationRunStatus.RUNNING) {
            return TontineAllocationMigrationStatusDto.from(run);
        }
        return TontineAllocationMigrationStatusDto.idle();
    }

    public org.springframework.data.domain.Page<TontineAllocationMigrationStatusDto> listAllocationMigrationRuns(
            int page, int size) {
        requireAllocationMigrationService();
        return allocationMigrationService.listRuns(page, size).map(TontineAllocationMigrationStatusDto::from);
    }

    public TontineAllocationMigrationStatusDto getAllocationMigrationRun(Long runId) {
        requireAllocationMigrationService();
        return TontineAllocationMigrationStatusDto.from(allocationMigrationService.getRun(runId));
    }

    public org.springframework.data.domain.Page<com.optimize.elykia.tontine.domain.TontineAllocationMigrationFailure>
    listAllocationMigrationFailures(Long runId, int page, int size) {
        requireAllocationMigrationService();
        return allocationMigrationService.listFailures(runId, page, size);
    }

    public TontineAllocationMigrationStatusDto retryAllocationMigrationRun(Long runId) {
        requireAllocationMigrationService();
        return TontineAllocationMigrationStatusDto.from(allocationMigrationService.retryRun(runId));
    }

    private void requireAllocationMigrationService() {
        if (allocationMigrationService == null) {
            throw new CustomValidationException("Service de migration allocation indisponible.");
        }
    }

    public TontineAllocationMigrationRun triggerAllocationRecalculation(String triggeredBy) {
        if (allocationMigrationService == null) {
            throw new CustomValidationException("Service de migration allocation indisponible.");
        }
        String currentVersion = parameterService.getValue("TONTINE_SOCIETY_SHARE_VERSION");
        String version = currentVersion != null ? currentVersion.trim().toUpperCase() : "V1";
        return allocationMigrationService.startMigration(version, version, triggeredBy);
    }

    /**
     * Replays each member once from the collections still enabled.
     * Lines of other commercials stay in the list and keep their amount.
     */
    public void replayMembersFromEnabledCollections(List<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return;
        }
        List<TontineMember> members = new ArrayList<>();
        getRepository().findAllById(memberIds).forEach(members::add);
        List<TontineCollection> lines = tontineCollectionRepository
                .findByTontineMember_IdInAndStateOrderByCollectionDateAscIdAsc(memberIds, State.ENABLED);
        Map<Long, List<TontineCollection>> byMember = new HashMap<>();
        for (TontineCollection line : lines) {
            Long memberId = line.getTontineMember().getId();
            byMember.computeIfAbsent(memberId, id -> new ArrayList<>()).add(line);
        }
        for (TontineMember member : members) {
            List<TontineCollection> remaining = byMember.getOrDefault(member.getId(), List.of());
            policyFor(member).recalculateMemberFromCollections(member, remaining);
            if (availableContributionAdjuster != null) {
                availableContributionAdjuster.subtractActiveSettlements(member);
            }
            if (!remaining.isEmpty()) {
                tontineCollectionRepository.saveAll(remaining);
            }
            getRepository().save(member);
        }
    }

    /**
     * Rejoue le membre après une saisie de part société : la part saisie (ou son retrait) est appliquée
     * par la politique d'allocation, puis le chiffre d'affaires de la session est recalculé.
     */
    public void recalculateMemberAfterSocietyShareChange(TontineMember member) {
        recalculateMemberFromCollections(member);
        getRepository().save(member);
        if (member.getTontineSession() != null) {
            updateSessionRevenue(member.getTontineSession());
        }
    }

    public void refreshSessionRevenue(Long sessionId) {
        TontineSession session = tontineSessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomValidationException("Session tontine introuvable."));
        updateSessionRevenue(session);
    }

    private void updateSessionRevenue(TontineSession session) {
        Double totalRevenue = getRepository().sumSocietyShareByTontineSessionId(session.getId(),
                com.optimize.common.entities.enums.State.ENABLED);
        session.setTotalRevenue(TontineMoney.of(totalRevenue));
        tontineSessionRepository.save(session);
    }

    public Page<TontineMemberRespDto> getMembers(User currentUser, String search, String deliveryStatus, String commercial,
                                                 Boolean carnetVerified, String registrationSource, Pageable pageable) {
        return getMembers(currentUser, search, deliveryStatus, commercial, carnetVerified, registrationSource,
                null, false, pageable);
    }

    public Page<TontineMemberRespDto> getMembers(User currentUser, String search, String deliveryStatus, String commercial,
                                                 Boolean carnetVerified, String registrationSource, Long sessionId,
                                                 Pageable pageable) {
        return getMembers(currentUser, search, deliveryStatus, commercial, carnetVerified, registrationSource,
                sessionId, false, pageable);
    }

    public Page<TontineMemberRespDto> getMembers(User currentUser, String search, String deliveryStatus, String commercial,
                                                 Boolean carnetVerified, String registrationSource,
                                                 boolean excludeDelivered, Pageable pageable) {
        return getMembers(currentUser, search, deliveryStatus, commercial, carnetVerified, registrationSource,
                null, excludeDelivered, pageable);
    }

    /**
     * @param sessionId        session ciblée ; à défaut, la session annuelle de l'année en cours.
     * @param excludeDelivered quand vrai, les membres déjà livrés sont écartés côté base (liste mobile « Tous »).
     *                         Si le filtre de statut demande explicitement DELIVERED, les livrés les plus récents
     *                         sont renvoyés en premier.
     */
    public Page<TontineMemberRespDto> getMembers(User currentUser, String search, String deliveryStatus, String commercial,
                                                 Boolean carnetVerified, String registrationSource, Long sessionId,
                                                 boolean excludeDelivered, Pageable pageable) {
        int currentYear = LocalDate.now().getYear();


        // Determine the commercial filter
        String commercialFilter = commercial;
        if (currentUser.is(UserProfilConstant.PROMOTER)) {
            commercialFilter = currentUser.getUsername();
        }

        // Determine the delivery status filter
        TontineMemberDeliveryStatus statusFilter = null;
        if (StringUtils.hasText(deliveryStatus)) {
            try {
                statusFilter = TontineMemberDeliveryStatus.valueOf(deliveryStatus.toUpperCase());
            } catch (IllegalArgumentException e) {
                // Ignore invalid status
            }
        }

        TontineMemberRegistrationSource registrationSourceFilter = null;
        if (StringUtils.hasText(registrationSource)) {
            try {
                registrationSourceFilter = TontineMemberRegistrationSource.valueOf(registrationSource.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                // Ignore invalid source
            }
        }

        boolean excludeFilter = excludeDelivered && statusFilter != TontineMemberDeliveryStatus.DELIVERED;
        if (statusFilter == TontineMemberDeliveryStatus.DELIVERED && pageable != null && pageable.getSort().isUnsorted()) {
            pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                    org.springframework.data.domain.Sort.by(
                            org.springframework.data.domain.Sort.Order.desc("delivery.deliveryDate").nullsLast(),
                            org.springframework.data.domain.Sort.Order.desc("id")));
        }

        // Clean up search string
        String searchFilter = StringUtils.hasText(search) ? search : null;
        Page<TontineMemberRespDto> memberRespDtos= null;
        if (Objects.isNull(searchFilter)) {
            memberRespDtos= getRepository().findMembersDto(currentYear, commercialFilter, statusFilter, carnetVerified,
                    registrationSourceFilter, sessionId, excludeFilter, pageable);
        } else {
            memberRespDtos = getRepository().findMembersDtoWithSearch(currentYear, commercialFilter, searchFilter,
                    statusFilter, carnetVerified, registrationSourceFilter, sessionId, excludeFilter, pageable);
        }
        if (memberRespDtos != null) {
            memberRespDtos = memberRespDtos.map(TontineMemberRespDto::withoutPhantomDelivery);
        }
        return enrichFieldControlled(memberRespDtos);
    }

    /**
     * Complément à la commande ou à la remise. Une session close reste fermée aux cotisations
     * ordinaires ; seul ce complément peut encore s'écrire, jusqu'à la fin de campagne.
     */
    private DeliveryTopUpLink resolveDeliveryTopUp(TontineMember member, Double amount, Long deliveryId,
                                                   String deliveryReference) {
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED) {
            throw new CustomValidationException("Ce membre est déjà livré.");
        }
        TontineSession session = member.getTontineSession();
        if (session != null && session.getStatus() == TontineSessionStatus.ENDED) {
            throw new CustomValidationException(
                    "La campagne de tontine est terminée. Aucun complément de solde n'est possible.");
        }
        if (amount == null || amount <= 0.0d) {
            throw new CustomValidationException("Le montant du complément de solde doit être positif.");
        }
        String reference = deliveryReference != null && !deliveryReference.isBlank() ? deliveryReference.trim() : null;
        com.optimize.elykia.tontine.domain.TontineDelivery delivery = null;
        if (deliveryId != null) {
            if (tontineDeliveryRepository == null) {
                throw new CustomValidationException("Le complément de solde doit être rattaché à une commande.");
            }
            delivery = tontineDeliveryRepository.findById(deliveryId)
                    .orElseThrow(() -> new CustomValidationException(
                            "Ce complément ne correspond pas à la commande en cours de ce membre."));
            if (delivery.getTontineMember() == null
                    || !member.getId().equals(delivery.getTontineMember().getId())
                    || delivery.getOrderStatus() != com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus.OPEN) {
                throw new CustomValidationException(
                        "Ce complément ne correspond pas à la commande en cours de ce membre.");
            }
        } else if (reference != null && tontineDeliveryRepository != null) {
            delivery = tontineDeliveryRepository.findOpenByMemberAndReference(member.getId(), reference).orElse(null);
        } else if (tontineDeliveryRepository != null) {
            delivery = tontineDeliveryRepository.findByTontineMemberId(member.getId()).orElse(null);
        }
        if (delivery == null && reference == null) {
            throw new CustomValidationException("Le complément de solde doit être rattaché à une commande.");
        }
        return new DeliveryTopUpLink(delivery, reference);
    }

    private record DeliveryTopUpLink(com.optimize.elykia.tontine.domain.TontineDelivery delivery, String clientReference) {
    }

    public TontineMemberRespDto getMemberResponse(Long id) {
        TontineMember member = getById(id);
        TontineMemberRespDto dto = TontineMemberRespDto.fromTontineMember(member);
        if (dto != null && projectedBalanceCalculator != null) {
            dto = dto.withProjectedBalance(projectedBalanceCalculator.project(member));
        }
        if (dto == null || tontineMemberFieldControlRepository == null || member.getId() == null) {
            return dto;
        }
        boolean controlled = tontineMemberFieldControlRepository
                .existsByTontineMember_IdAndState(member.getId(), State.ENABLED);
        return dto.withFieldControlled(controlled);
    }

    private Page<TontineMemberRespDto> enrichFieldControlled(Page<TontineMemberRespDto> page) {
        if (page == null || page.isEmpty() || tontineMemberFieldControlRepository == null) {
            return page;
        }
        List<Long> ids = page.getContent().stream()
                .map(TontineMemberRespDto::id)
                .filter(Objects::nonNull)
                .toList();
        if (ids.isEmpty()) {
            return page;
        }
        List<Long> found = tontineMemberFieldControlRepository.findMemberIdsWithEnabledControl(ids);
        Set<Long> controlled = found == null ? Set.of() : new HashSet<>(found);
        return page.map(dto -> dto.withFieldControlled(dto.id() != null && controlled.contains(dto.id())));
    }

    public Page<TontineMemberRespDto> getMembers(User currentUser, String search, String deliveryStatus, String commercial,
                                                 Boolean carnetVerified, Pageable pageable) {
        return getMembers(currentUser, search, deliveryStatus, commercial, carnetVerified, null, pageable);
    }

    public List<TontineMemberAmountHistoryRespDto> getMembersHistory(String commercial) {
        User currentUser = userService.getCurrentUser();
        int currentYear = LocalDate.now().getYear();

        String commercialFilter = commercial;
        if (currentUser.is(UserProfilConstant.PROMOTER)) {
            commercialFilter = currentUser.getUsername();
        }

        return tontineMemberAmountHistoryRepository.findHistoryDto(currentYear, commercialFilter);
    }

    public Page<TontineMemberAmountHistoryRespDto> getMembersHistoryPage(String commercial, Pageable pageable) {
        User currentUser = userService.getCurrentUser();
        int currentYear = LocalDate.now().getYear();

        String commercialFilter = commercial;
        if (currentUser.is(UserProfilConstant.PROMOTER)) {
            commercialFilter = currentUser.getUsername();
        }

        return tontineMemberAmountHistoryRepository.findHistoryDtoPage(currentYear, commercialFilter, pageable);
    }

    public List<TontineMemberAmountHistoryItemDto> getMemberAmountHistory(Long memberId) {
        TontineMember member = getById(memberId);
        return TontineMemberAmountHistoryItemDto.fromList(
                tontineMemberAmountHistoryRepository.findByTontineMember_IdOrderByStartDateAsc(member.getId()));
    }

    public List<TontineMemberAmountHistoryArchiveDto> getMemberAmountHistoryArchives(Long memberId) {
        TontineMember member = getById(memberId);
        if (tontineMemberAmountHistoryArchiveRepository == null) {
            return List.of();
        }
        return TontineMemberAmountHistoryArchiveDto.fromList(
                tontineMemberAmountHistoryArchiveRepository
                        .findByTontineMember_IdOrderByArchivedAtDescStartDateAsc(member.getId()));
    }

    private void archiveCurrentHistoryBeforeGlobalReset(TontineMember member, Double newAmount) {
        List<TontineMemberAmountHistory> currentHistory = member.getAmountHistory();
        if (currentHistory == null || currentHistory.isEmpty() || tontineMemberAmountHistoryArchiveRepository == null) {
            return;
        }

        String batchId = UUID.randomUUID().toString();
        String archivedBy = "SYSTEM";
        if (userService != null && userService.getCurrentUser() != null) {
            archivedBy = userService.getCurrentUser().getUsername();
        }
        LocalDateTime now = LocalDateTime.now();

        List<TontineMemberAmountHistoryArchive> archives = new ArrayList<>();
        for (TontineMemberAmountHistory h : currentHistory) {
            TontineMemberAmountHistoryArchive arch = new TontineMemberAmountHistoryArchive();
            arch.setTontineMember(member);
            arch.setBatchId(batchId);
            arch.setAmount(TontineMoney.toNullableDouble(h.getAmount()));
            arch.setStartDate(h.getStartDate());
            arch.setEndDate(h.getEndDate());
            arch.setOriginalCreationDate(h.getCreationDate());
            arch.setArchivedAt(now);
            arch.setArchivedBy(archivedBy);
            arch.setNewAmount(newAmount);
            arch.setNotes(h.getNotes());
            arch.setState(State.ENABLED);
            archives.add(arch);
        }

        tontineMemberAmountHistoryArchiveRepository.saveAll(archives);
        log.info("Archivé {} tranches d'historique de mise pour le membre {} (batchId: {}, par: {}) avant reset GLOBAL.",
                archives.size(), member.getId(), batchId, archivedBy);
    }

    public Page<TontineCollectionRespDto> getCollections(Pageable pageable) {
        User currentUser = userService.getCurrentUser();
        int currentYear = LocalDate.now().getYear();

        String commercialFilter = null;
        if (currentUser.is(UserProfilConstant.PROMOTER)) {
            commercialFilter = currentUser.getUsername();
        }

        return tontineCollectionRepository.findCollectionsDto(currentYear, commercialFilter, State.ENABLED, pageable);
    }

    @Override
    public TontineMember getById(Long id) {
        TontineMember member = super.getById(id);
        Double totalDeliveryCollections = tontineCollectionRepository.sumDeliveryCollectionsByMember(id, State.ENABLED);
        member.setTotalDeliveryCollections(TontineMoney.of(totalDeliveryCollections));
        return member;
    }

    @Transactional
    public void bulkAssignCollector(BulkTontineAssignCollectorDto dto) {
        if (dto.getMemberIds() == null || dto.getMemberIds().isEmpty()) {
            throw new CustomValidationException("La liste des membres ne peut pas être vide.");
        }
        if (!StringUtils.hasText(dto.getTontineCollector())) {
            throw new CustomValidationException("Le commercial tontine est obligatoire.");
        }

        List<TontineMember> members = getRepository().findAllById(dto.getMemberIds());
        if (members.isEmpty()) {
            throw new CustomValidationException("Aucun membre trouvé pour les identifiants fournis.");
        }

        List<Long> clientIds = members.stream()
                .map(TontineMember::getClient)
                .filter(Objects::nonNull)
                .map(Client::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (clientIds.isEmpty()) {
            throw new CustomValidationException("Aucun client associé aux membres sélectionnés.");
        }

        BulkAssignCollectorsDto bulkDto = new BulkAssignCollectorsDto();
        bulkDto.setClientIds(clientIds);
        bulkDto.setTontineCollector(dto.getTontineCollector().trim());
        bulkDto.setTransferInProgressCredits(false);

        String currentUsername = userService.getCurrentUser().getUsername();
        clientService.bulkAssignCollectors(bulkDto, currentUsername);
    }

    @Override
    public TontineMemberRepository getRepository() {
        return (TontineMemberRepository) repository;
    }
}