package com.optimize.elykia.core.service.tontine;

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
import com.optimize.elykia.core.dto.*;
import com.optimize.elykia.core.entity.report.TontineAllocationMigrationRun;
import com.optimize.elykia.core.entity.tontine.TontineCollection;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistory;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistoryArchive;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberRegistrationSource;
import com.optimize.elykia.core.enumaration.TontineMemberUpdateScope;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.event.TontineCollectionCancelledEvent;
import com.optimize.elykia.core.event.TontineCollectionEvent;
import com.optimize.elykia.core.repository.TontineCollectionRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberFieldControlRepository;
import com.optimize.elykia.core.repository.TontineMemberAmountHistoryArchiveRepository;
import com.optimize.elykia.core.repository.TontineMemberAmountHistoryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.util.UserProfilConstant;
import com.optimize.elykia.core.monitoring.BusinessMetricsPublisher;
import com.optimize.elykia.core.service.carnet.CarnetEcartRules;
import com.optimize.elykia.core.service.notification.AppNotificationService;
import com.optimize.elykia.core.service.tontine.allocation.TontineAllocationPolicy;
import com.optimize.elykia.core.service.tontine.allocation.TontineAllocationPolicyResolver;
import com.optimize.elykia.core.service.tontine.allocation.TontineAmountHistoryHelper;
import com.optimize.elykia.core.service.tontine.allocation.TontineProjectedBalanceCalculator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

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
    private final ParameterService parameterService;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private BusinessMetricsPublisher metricsPublisher;
    private TontineAllocationPolicyResolver allocationPolicyResolver;
    private TontineAllocationMigrationService allocationMigrationService;
    private TontineAmountHistoryHelper amountHistoryHelper;
    private TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private com.optimize.elykia.core.service.report.DailyTontineReportReconciler dailyTontineReportReconciler;
    private TontineDeliveryRepository tontineDeliveryRepository;
    private BusinessCalendar businessCalendar;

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

    @Autowired(required = false)
    public void setTontineDeliveryRepository(TontineDeliveryRepository tontineDeliveryRepository) {
        this.tontineDeliveryRepository = tontineDeliveryRepository;
    }

    @Autowired(required = false)
    public void setBusinessCalendar(BusinessCalendar businessCalendar) {
        this.businessCalendar = businessCalendar;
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
            com.optimize.elykia.core.service.report.DailyTontineReportReconciler dailyTontineReportReconciler) {
        this.dailyTontineReportReconciler = dailyTontineReportReconciler;
    }

    private TontineAllocationPolicy currentPolicy() {
        if (allocationPolicyResolver == null) {
            throw new IllegalStateException("TontineAllocationPolicyResolver non configuré");
        }
        return allocationPolicyResolver.resolve();
    }

    private void assertTontineWritesAllowed() {
        if (allocationMigrationService != null) {
            allocationMigrationService.assertWritesAllowed();
        }
    }

    public TontineSession getActiveSession() {
        int currentYear = LocalDate.now().getYear();
        return tontineSessionRepository.findByYear(currentYear)
                .orElseGet(() -> {
                    TontineSession newSession = new TontineSession();
                    newSession.setYear(currentYear);
                    newSession.setStartDate(LocalDate.of(currentYear, 2, 1));
                    newSession.setEndDate(LocalDate.of(currentYear, 11, 30));
                    newSession.setStatus(TontineSessionStatus.ACTIVE);
                    return tontineSessionRepository.save(newSession);
                });
    }

    public TontineSession updateCurrentSession(TontineSessionUpdateDto dto) {
        int currentYear = LocalDate.now().getYear();
        TontineSession session = tontineSessionRepository.findByYear(currentYear)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucune session de tontine active trouvée pour l'année en cours."));

        if (dto.getStartDate().getYear() != currentYear || dto.getEndDate().getYear() != currentYear) {
            throw new CustomValidationException("Les dates de début et de fin doivent être pour l'année en cours.");
        }

        session.setStartDate(dto.getStartDate());
        session.setEndDate(dto.getEndDate());
        if (dto.getSocietyShareAdjustmentMode() != null
                && dto.getSocietyShareAdjustmentMode() != session.getSocietyShareAdjustmentMode()) {
            if (session.getStatus() == TontineSessionStatus.ENDED) {
                throw new CustomValidationException(
                        "La session est terminée : le réajustement de la part société ne peut plus être modifié.");
            }
            session.setSocietyShareAdjustmentMode(dto.getSocietyShareAdjustmentMode());
        }

        return tontineSessionRepository.save(session);
    }

    /**
     * Clôture la session de l'année en cours et passe les membres en attente de livraison.
     * Utilisé par le scheduler et exposé pour les tests E2E / opérations admin.
     */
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

        log.info("Session tontine {} clôturée manuellement pour l'année {}.", session.getId(), session.getYear());
        return session;
    }

    /**
     * Réouvre la session de l'année en cours (tests E2E entre deux exécutions du golden path).
     */
    @Transactional
    public TontineSession reopenCurrentSessionForE2e() {
        TontineSession session = getActiveSession();
        if (session.getStatus() == TontineSessionStatus.ACTIVE) {
            return session;
        }
        session.setStatus(TontineSessionStatus.ACTIVE);
        log.info("Session tontine {} réouverte pour E2E (année {}).", session.getId(), session.getYear());
        return tontineSessionRepository.save(session);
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

    public TontineMemberRespDto registerMember(TontineMemberDto dto) {
        return registerMember(dto, TontineMemberRegistrationSource.STAFF);
    }

    public TontineMemberRespDto registerMember(TontineMemberDto dto, TontineMemberRegistrationSource registrationSource) {
        assertTontineWritesAllowed();
        Client client = clientService.getById(dto.getClientId());
        String reportCommercial = resolveEnrollmentCommercialUsername(client);
        TontineSession activeSession = getActiveSession();

        // Prevent duplicate registration for the same year
        Optional<TontineMember> existingMember = getRepository()
                .findByTontineSession_YearAndClient_Id(activeSession.getYear(), dto.getClientId());
        if (existingMember.isPresent()) {
            throw new CustomValidationException(
                    "Ce client est déjà enregistré pour la session de tontine de cette année.");
        }

        TontineMemberRegistrationSource source = registrationSource != null
                ? registrationSource
                : TontineMemberRegistrationSource.STAFF;

        TontineMember newMember = new TontineMember();
        newMember.setClient(client);
        newMember.setTontineSession(activeSession);
        newMember.setFrequency(dto.getFrequency());
        newMember.setRegistrationDate(LocalDateTime.now());
        newMember.setRegistrationSource(source);
        newMember.setAmount(dto.getAmount());
        newMember.setOperationConsentCode(dto.getOperationConsentCode());
        newMember.setSyncConsentCode(dto.getSyncConsentCode());
        String notes = normalizeNotes(dto.getNotes());
        newMember.setNotes(notes);

        // Initialize history with the first amount
        TontineMemberAmountHistory history = new TontineMemberAmountHistory();
        history.setTontineMember(newMember);
        history.setAmount(dto.getAmount());
        history.setStartDate(getEffectiveMemberStartDate(newMember)); 
        history.setNotes(notes);
        
        newMember.getAmountHistory().add(history);

        TontineMember savedMember = this.create(newMember);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new com.optimize.elykia.core.event.TontineMemberEnrolledEvent(
                    this,
                    reportCommercial,
                    savedMember.getClient().getFullName()));
        }
        clientService.updateTontineStatus(client.getId(), Boolean.TRUE);

        if (metricsPublisher != null) {
            metricsPublisher.tontineMemberRegistered(client.getCollector());
        }

        return TontineMemberRespDto.fromTontineMember(savedMember);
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

            // Amount has changed, handle history based on scope
            handleAmountChange(member, dto.getAmount(), scope, notes);

            // "amount" must always represent the stake applicable today.
            member.setAmount(getApplicableAmountForDate(member, LocalDate.now(), LocalDate.now()));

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
                globalEntry.setAmount(newAmount);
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
                currentEntry.setAmount(newAmount);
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
                futureEntry.setAmount(newAmount);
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

    public TontineCollectionRespDto recordCollection(TontineCollectionDto dto) {
        assertTontineWritesAllowed();
        TontineSession currentSession = getActiveSession();
        LocalDate today = LocalDate.now();
        LocalDate requestedDate = dto.getCollectionDate();
        // Date du jour (ou absente) = collecte live. Seule une date strictement passée est un rattrapage.
        boolean catchup = requestedDate != null && requestedDate.isBefore(today);
        boolean sessionClosed = TontineSessionStatus.CLOSED.equals(currentSession.getStatus());
        boolean deliveryTopUp = Boolean.TRUE.equals(dto.getIsDeliveryCollection());
        if (deliveryTopUp && TontineSessionStatus.ENDED.equals(currentSession.getStatus())) {
            throw new CustomValidationException(
                    "La campagne de tontine est terminée. Aucun complément de solde n'est possible.");
        }
        // Après clôture, la cotisation du jour est fermée. Le rattrapage d'un jour déjà passé reste ouvert.
        boolean catchupOnClosedSession = catchup && sessionClosed;
        if (!TontineSessionStatus.ACTIVE.equals(currentSession.getStatus())
                && !deliveryTopUp
                && !catchupOnClosedSession) {
            throw new CustomValidationException(
                    "La session de cette année est déjà clôturer, Vous ne pouvez plus enregistrer de collecte !");
        }

        // Check for duplicate reference
        if (StringUtils.hasText(dto.getReference())) {
            if (tontineCollectionRepository.existsByReference(dto.getReference())) {
                return TontineCollectionRespDto.fromTontineCollection(tontineCollectionRepository.findByReference(dto.getReference()).orElseThrow());
            }
        }

        TontineMember member = this.getById(dto.getMemberId());
        TontineDelivery handoverDelivery = null;
        String deliveryClientReference = null;
        if (deliveryTopUp) {
            DeliveryTopUpLink link = resolveDeliveryTopUp(member, dto.getAmount(), dto.getDeliveryId(),
                    dto.getDeliveryReference());
            handoverDelivery = link.delivery();
            deliveryClientReference = link.clientReference();
        }
        Client client = member.getClient();
        AppNotificationService.assertPromoterOwnsTontineCollector(
                userService.getCurrentUser(),
                client != null ? client.getTontineCollector() : null);

        LocalDate allocationDate = today;
        LocalDateTime collectionDateTime = LocalDateTime.now();
        if (catchup) {
            validateCatchupCollectionDate(member, currentSession, requestedDate);
            allocationDate = requestedDate;
            collectionDateTime = requestedDate.atStartOfDay();

            if (dto.getCatchupDailyStake() != null) {
                applyCatchupDailyStakeIfNeeded(member, allocationDate, dto.getCatchupDailyStake());
            }
        } else if (requestedDate != null && requestedDate.isAfter(today)) {
            throw new CustomValidationException(
                    "La date de rattrapage doit être strictement antérieure à la date du jour.");
        }

        // Propriétaire métier = collector tontine du client (pas l'opérateur RM/secrétaire).
        // L'opérateur reste dans reg_user_id (audit CreatedBy).
        String commercialUsername = resolveCollectionCommercialUsername(member);

        TontineCollection collection = new TontineCollection();
        collection.setTontineMember(member);
        collection.setAmount(dto.getAmount());
        collection.setIsDeliveryCollection(
                Objects.nonNull(dto.getIsDeliveryCollection()) ? dto.getIsDeliveryCollection() : Boolean.FALSE);
        collection.setBalanceTopUp(deliveryTopUp);
        if (handoverDelivery != null) {
            collection.setDelivery(handoverDelivery);
            if (!StringUtils.hasText(deliveryClientReference)) {
                deliveryClientReference = handoverDelivery.getReference();
            }
        }
        if (StringUtils.hasText(deliveryClientReference)) {
            collection.setDeliveryClientReference(deliveryClientReference.trim());
        }
        collection.setCollectionDate(collectionDateTime);
        collection.setOperationDate(com.optimize.elykia.core.util.OperationDates.resolve(dto.getOperationDate()));
        // Opération normale : jour même. Rattrapage : jour passé rattrapé.
        collection.setAccountingDate(allocationDate);
        collection.setCommercialUsername(commercialUsername);

        if (StringUtils.hasText(dto.getReference())) {
            collection.setReference(dto.getReference());
        }

        if (StringUtils.hasText(dto.getNotes())) {
            collection.setNotes(dto.getNotes());
        } else if (catchup) {
            collection.setNotes("Rattrapage");
        }

        collection.setOperationConsentCode(dto.getOperationConsentCode());
        collection.setConfirmedAmount(dto.getConfirmedAmount());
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

        if (metricsPublisher != null) {
            metricsPublisher.tontineCollectionRecorded(savedCollection.getCommercialUsername(), dto.getAmount());
        }

        // Event : même commercial que la ligne (collector métier au moment de la saisie)
        if (eventPublisher != null) {
            LocalDate operationDate = savedCollection.getCollectionDate().toLocalDate();
            LocalDate captureDate = savedCollection.getCreatedDate() != null
                    ? savedCollection.getCreatedDate().toLocalDate()
                    : LocalDate.now();
            eventPublisher.publishEvent(new com.optimize.elykia.core.event.TontineCollectionEvent(
                    this,
                    savedCollection.getAmount(),
                    savedCollection.getCommercialUsername(),
                    member.getClient().getFullName(),
                    operationDate,
                    captureDate,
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
        collection.setAmount(amount);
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
                        collection.getAmount() != null ? collection.getAmount() : 0d))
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
            double amount = collection.getAmount() != null ? collection.getAmount() : 0d;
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
                collection.getAmount() != null ? collection.getAmount() : 0d,
                alreadyExisted);
    }

    public TontineCatchupPreviewDto getCatchupPreview(Long memberId, LocalDate collectionDate) {
        TontineMember member = getById(memberId);
        TontineSession currentSession = getActiveSession();
        validateCatchupCollectionDate(member, currentSession, collectionDate);

        LocalDate monthStart = collectionDate.withDayOfMonth(1);
        LocalDate monthEnd = collectionDate.withDayOfMonth(collectionDate.lengthOfMonth());

        long existingCollectionsCount = tontineCollectionRepository.countByTontineMember_IdAndCollectionDateBetweenAndState(
                memberId,
                monthStart.atStartOfDay(),
                monthEnd.atTime(23, 59, 59),
                State.ENABLED);

        Double applicable = getApplicableAmountForDate(member, collectionDate, collectionDate);
        return new TontineCatchupPreviewDto(
                collectionDate,
                monthStart,
                monthEnd,
                applicable != null ? applicable : member.getAmount(),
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

        Double currentApplicable = getApplicableAmountForDate(member, allocationDate, allocationDate);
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
        monthEntry.setAmount(catchupDailyStake);
        monthEntry.setStartDate(monthStart);
        monthEntry.setEndDate(monthEnd);
        history.add(monthEntry);

        // Re-open historical rate from next month if needed.
        LocalDate nextMonthStart = monthEnd.plusDays(1);
        Double nextAmount = getApplicableAmountForDate(member, nextMonthStart, nextMonthStart);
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

    private boolean sameAmount(Double left, Double right) {
        if (left == null && right == null) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        return Math.abs(left - right) < 0.0001;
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

        LocalDate operationDate = collection.getCollectionDate() != null
                ? collection.getCollectionDate().toLocalDate()
                : LocalDate.now();
        LocalDate captureDate = collection.getCreatedDate() != null
                ? collection.getCreatedDate().toLocalDate()
                : operationDate;

        collection.setState(State.DELETED);
        tontineCollectionRepository.save(collection);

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
                    collection.getAmount(),
                    reportCommercial,
                    clientName,
                    collection.getReference(),
                    collection.getId(),
                    operationDate,
                    captureDate));
        }

        return TontineCollectionRespDto.fromId(collection.getId());
    }

    /**
     * Commercial propriétaire de la collecte / du rapport = collector tontine du client
     * au moment de la saisie (y compris si l'opérateur est RM ou secrétaire).
     */
    private String resolveCollectionCommercialUsername(TontineMember member) {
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
        currentPolicy().recalculateMemberFromCollections(member, collections);
        refreshOpenOrderRemaining(member);
    }

    /** Le reste d'une commande pas encore remise suit le solde dès qu'une collecte est enregistrée ou annulée. */
    private void refreshOpenOrderRemaining(TontineMember member) {
        if (tontineDeliveryRepository == null || member == null || member.getId() == null) {
            return;
        }
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED) {
            return;
        }
        tontineDeliveryRepository.findByTontineMemberId(member.getId()).ifPresent(delivery -> {
            double available = member.getAvailableContribution() != null ? member.getAvailableContribution() : 0.0;
            double total = delivery.getTotalAmount() != null ? delivery.getTotalAmount() : 0.0;
            delivery.setRemainingBalance(Math.max(0.0, available - total));
            tontineDeliveryRepository.save(delivery);
        });
    }

    private void validateCatchupCollectionDate(TontineMember member, TontineSession session, LocalDate collectionDate) {
        LocalDate today = LocalDate.now();
        if (!collectionDate.isBefore(today)) {
            throw new CustomValidationException(
                    "La date de rattrapage doit être strictement antérieure à la date du jour.");
        }

        LocalDate effectiveStart = getEffectiveMemberStartDate(member);
        if (collectionDate.isBefore(effectiveStart)) {
            throw new CustomValidationException(
                    "La date de rattrapage ne peut pas être antérieure au début de participation du membre ("
                            + effectiveStart + ").");
        }

        if (session.getEndDate() != null && collectionDate.isAfter(session.getEndDate())) {
            throw new CustomValidationException(
                    "La date de rattrapage ne peut pas être postérieure à la fin de la session ("
                            + session.getEndDate() + ").");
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
        return currentPolicy().calculateTargetSocietyShare(member, upToDateInclusive);
    }

    private Double getApplicableAmountForDate(TontineMember member, LocalDate date, LocalDate referenceDate) {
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
        if (run.getStatus() == com.optimize.elykia.core.enumaration.TontineAllocationMigrationRunStatus.PENDING
                || run.getStatus() == com.optimize.elykia.core.enumaration.TontineAllocationMigrationRunStatus.RUNNING) {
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

    public org.springframework.data.domain.Page<com.optimize.elykia.core.entity.report.TontineAllocationMigrationFailure>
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
            currentPolicy().recalculateMemberFromCollections(member, remaining);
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
        session.setTotalRevenue(totalRevenue != null ? totalRevenue : 0.0);
        tontineSessionRepository.save(session);
    }

    public Page<TontineMemberRespDto> getMembers(User currentUser, String search, String deliveryStatus, String commercial,
                                                 Boolean carnetVerified, String registrationSource, Pageable pageable) {
        return getMembers(currentUser, search, deliveryStatus, commercial, carnetVerified, registrationSource,
                false, pageable);
    }

    /**
     * @param excludeDelivered quand vrai, les membres déjà livrés sont écartés côté base (liste mobile « Tous »).
     *                         Si le filtre de statut demande explicitement DELIVERED, les livrés les plus récents
     *                         sont renvoyés en premier.
     */
    public Page<TontineMemberRespDto> getMembers(User currentUser, String search, String deliveryStatus, String commercial,
                                                 Boolean carnetVerified, String registrationSource,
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
        pageable = com.optimize.elykia.core.util.StablePageable.withIdTieBreaker(
                memberPageable(pageable, statusFilter == TontineMemberDeliveryStatus.DELIVERED));

        // Clean up search string
        String searchFilter = StringUtils.hasText(search) ? search : null;
        Page<TontineMemberRespDto> memberRespDtos= null;
        if (Objects.isNull(searchFilter)) {
            memberRespDtos= getRepository().findMembersDto(currentYear, commercialFilter, statusFilter, carnetVerified,
                    registrationSourceFilter, excludeFilter, pageable);
        } else {
            memberRespDtos = getRepository().findMembersDtoWithSearch(currentYear, commercialFilter, searchFilter,
                    statusFilter, carnetVerified, registrationSourceFilter, excludeFilter, pageable);
        }
        if (memberRespDtos != null) {
            memberRespDtos = memberRespDtos.map(TontineMemberRespDto::withoutPhantomDelivery);
        }
        return enrichFieldControlled(attachDeliveryItems(memberRespDtos));
    }

    /**
     * {@code TontineMember.delivery} est une collection. Un tri {@code delivery.deliveryDate}
     * devient {@code tm.delivery.deliveryDate} et Hibernate refuse le chemin pluriel.
     * On trie sur l'alias {@code d} du LEFT JOIN (commandes non annulées).
     */
    private Pageable memberPageable(Pageable pageable, boolean deliveredFirst) {
        if (pageable == null) {
            return null;
        }
        org.springframework.data.domain.Sort sort = pageable.getSort();
        boolean rewrite = deliveredFirst && sort.isUnsorted();
        if (!rewrite) {
            for (org.springframework.data.domain.Sort.Order order : sort) {
                if (order.getProperty() != null && order.getProperty().startsWith("delivery.")) {
                    rewrite = true;
                    break;
                }
            }
        }
        if (!rewrite) {
            return pageable;
        }
        java.util.List<org.springframework.data.domain.Sort.Order> orders = new java.util.ArrayList<>();
        if (deliveredFirst && sort.isUnsorted()) {
            orders.add(org.springframework.data.jpa.domain.JpaSort.unsafe(
                    org.springframework.data.domain.Sort.Direction.DESC, "d.deliveryDate").iterator().next()
                    .with(org.springframework.data.domain.Sort.NullHandling.NULLS_LAST));
            orders.add(org.springframework.data.domain.Sort.Order.desc("id"));
        } else {
            for (org.springframework.data.domain.Sort.Order order : sort) {
                String property = order.getProperty();
                if (property != null && property.startsWith("delivery.")) {
                    orders.add(org.springframework.data.jpa.domain.JpaSort.unsafe(
                            order.getDirection(), "d." + property.substring("delivery.".length())).iterator().next()
                            .with(order.getNullHandling()));
                } else {
                    orders.add(order);
                }
            }
        }
        return org.springframework.data.domain.PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(),
                org.springframework.data.domain.Sort.by(orders));
    }

    /**
     * La requête JPQL de liste construit la livraison avec {@code items = null} (un constructeur JPQL ne peut pas
     * porter une collection). Sans cela, le téléphone enregistre la commande mais jamais ses articles.
     * Un seul SELECT groupé pour toute la page (pas de N+1).
     */
    private Page<TontineMemberRespDto> attachDeliveryItems(Page<TontineMemberRespDto> page) {
        if (page == null || page.isEmpty() || tontineDeliveryRepository == null) {
            return page;
        }
        List<Long> deliveryIds = page.getContent().stream()
                .map(TontineMemberRespDto::delivery)
                .filter(Objects::nonNull)
                .map(TontineDeliveryRespDto::id)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (deliveryIds.isEmpty()) {
            return page;
        }
        Map<Long, List<TontineDeliveryItemRespDto>> itemsByDelivery = new HashMap<>();
        for (TontineDelivery delivery : tontineDeliveryRepository.findAllWithItemsByIdIn(deliveryIds)) {
            List<TontineDeliveryItemRespDto> items = delivery.getItems().stream()
                    .map(item -> new TontineDeliveryItemRespDto(
                            item.getId(),
                            null,
                            item.getArticles() != null ? item.getArticles().getId() : item.getArticleId(),
                            item.getArticles() != null && item.getArticles().getCommercialName() != null
                                    ? item.getArticles().getCommercialName() : item.getArticleName(),
                            item.getQuantity(),
                            item.getUnitPrice(),
                            item.getTotalPrice()))
                    .toList();
            itemsByDelivery.put(delivery.getId(), items);
        }
        return page.map(dto -> {
            TontineDeliveryRespDto delivery = dto.delivery();
            if (delivery == null || delivery.id() == null || delivery.items() != null) {
                return dto;
            }
            return dto.withDelivery(delivery.withItems(itemsByDelivery.getOrDefault(delivery.id(), List.of())));
        });
    }

    /**
     * Complément à la création ou à la remise. La date de livraison ne compte pas ici :
     * seule la remise des articles est limitée au jour prévu.
     * Un montant supérieur au manque est accepté : l'argent est encaissé et reste dans le solde.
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
        String reference = StringUtils.hasText(deliveryReference) ? deliveryReference.trim() : null;
        if (deliveryId == null && reference == null && tontineDeliveryRepository == null) {
            throw new CustomValidationException(
                    "Le complément de solde doit être rattaché à une commande.");
        }
        TontineDelivery delivery = null;
        if (deliveryId != null) {
            if (tontineDeliveryRepository == null) {
                throw new CustomValidationException("Le complément de solde doit être rattaché à une commande.");
            }
            delivery = tontineDeliveryRepository.findById(deliveryId)
                    .orElseThrow(() -> new CustomValidationException(
                            "Ce complément ne correspond pas à la commande en cours de ce membre."));
            if (delivery.getTontineMember() == null
                    || !member.getId().equals(delivery.getTontineMember().getId())
                    || delivery.getOrderStatus() != com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN) {
                throw new CustomValidationException(
                        "Ce complément ne correspond pas à la commande en cours de ce membre.");
            }
        } else if (reference != null && tontineDeliveryRepository != null) {
            delivery = tontineDeliveryRepository.findOpenByMemberAndReference(member.getId(), reference).orElse(null);
        } else if (tontineDeliveryRepository != null) {
            delivery = tontineDeliveryRepository.findByTontineMemberId(member.getId()).orElse(null);
        }
        if (delivery == null && reference == null) {
            throw new CustomValidationException(
                    "Le complément de solde doit être rattaché à une commande.");
        }
        return new DeliveryTopUpLink(delivery, reference);
    }

    private record DeliveryTopUpLink(TontineDelivery delivery, String clientReference) {
    }

    private LocalDate businessToday() {
        return businessCalendar != null
                ? businessCalendar.today()
                : LocalDate.now(java.time.ZoneId.of(BusinessCalendar.DEFAULT_ZONE));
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
            arch.setAmount(h.getAmount());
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

    @Transactional(readOnly = true)
    public Page<TontineCollectionHistoryDto> collectionHistory(Long memberId, Pageable pageable) {
        return TontineCollectionHistoryDto.fromPage(
                tontineCollectionRepository.findByTontineMember_IdAndState(memberId, State.ENABLED, pageable));
    }

    public Page<TontineCollectionRespDto> getCollections(Pageable pageable) {
        User currentUser = userService.getCurrentUser();
        int currentYear = LocalDate.now().getYear();

        String commercialFilter = null;
        if (currentUser.is(UserProfilConstant.PROMOTER)) {
            commercialFilter = currentUser.getUsername();
        }

        return tontineCollectionRepository.findCollectionsDto(currentYear, commercialFilter, State.ENABLED,
                com.optimize.elykia.core.util.StablePageable.withIdTieBreaker(pageable));
    }

    @Override
    public TontineMember getById(Long id) {
        TontineMember member = super.getById(id);
        Double totalDeliveryCollections = tontineCollectionRepository.sumDeliveryCollectionsByMember(id, State.ENABLED);
        member.setTotalDeliveryCollections(totalDeliveryCollections != null ? totalDeliveryCollections : 0.0);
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