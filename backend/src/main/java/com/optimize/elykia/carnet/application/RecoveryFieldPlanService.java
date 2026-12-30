package com.optimize.elykia.carnet.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.carnet.web.dto.FieldDayPlanDto;
import com.optimize.elykia.carnet.web.dto.FieldDayPlanRequestDto;
import com.optimize.elykia.carnet.web.dto.RmClientContactUpdateDto;
import com.optimize.elykia.carnet.web.dto.RmCollectorStatDto;
import com.optimize.elykia.carnet.web.dto.RmCommercialRefDto;
import com.optimize.elykia.carnet.web.dto.RmFieldTontineRowDto;
import com.optimize.elykia.carnet.web.dto.RmOfflinePackDto;
import com.optimize.elykia.carnet.web.dto.RmOfflinePackStatsDto;
import com.optimize.elykia.carnet.web.dto.RmPackClientDto;
import com.optimize.elykia.carnet.web.dto.RmPackTontineCollectorDto;
import com.optimize.elykia.carnet.web.dto.RmPackTontineMemberDto;
import com.optimize.elykia.carnet.web.dto.RmPackTontineMonthDto;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.sale.web.dto.CreditFieldControlDto;
import com.optimize.elykia.sale.web.dto.CreditLateDTO;
import com.optimize.elykia.tontine.web.dto.TontineMemberFieldControlDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberFieldControlLineDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberFieldControlCollectorDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberMonthlyAggregateDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberMonthlyByCommercialAggregateDto;
import com.optimize.elykia.sale.domain.FieldControlStatus;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditFieldControl;
import com.optimize.elykia.carnet.domain.RecoveryFieldDayPlan;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberAmountHistory;
import com.optimize.elykia.tontine.domain.TontineMemberFieldControl;
import com.optimize.elykia.carnet.domain.FieldDayPlanStatus;
import com.optimize.elykia.shared.carnet.RmFieldListProgress;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditFieldControlRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRecoveryQueryRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryFieldDayPlanRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberAmountHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberFieldControlRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.sale.application.CreditLateService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.organization.application.UserManagement;
import com.optimize.elykia.tontine.application.TontineMemberFieldControlService;
import com.optimize.elykia.tontine.domain.TontineAmountHistoryHelper;
import com.optimize.elykia.shared.carnet.EcartDecisionView;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
@Slf4j
@RequiredArgsConstructor
public class RecoveryFieldPlanService {

    private static final int MAX_COMMERCIALS = 5;
    private static final long BYTES_PER_LATE_CREDIT_ESTIMATE = 8_000L;
    private static final long BYTES_PER_TONTINE_MEMBER_ESTIMATE = 3_000L;
    private static final List<Integer> TONTINE_CALENDAR_MONTHS =
            List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);

    private final RecoveryFieldDayPlanRepository planRepository;
    private final CreditLateService creditLateService;
    private final CreditRepository creditRepository;
    private final CreditRecoveryQueryRepository creditRecoveryQueryRepository;
    private final CreditFieldControlRepository creditFieldControlRepository;
    private final TontineMemberRepository tontineMemberRepository;
    private final com.optimize.elykia.carnet.infrastructure.persistence.CarnetTontineQueryRepository carnetTontineQueryRepository;
    private final TontineCollectionRepository tontineCollectionRepository;
    private final TontineMemberFieldControlRepository tontineMemberFieldControlRepository;
    private final ClientService clientService;
    private final ObjectMapper objectMapper;
    private final CarnetEcartRecontrolPolicy recontrolPolicy;
    private final ParameterService parameterService;
    private final TontineMemberAmountHistoryRepository amountHistoryRepository;
    private final TontineAmountHistoryHelper amountHistoryHelper;
    private final UserManagement userManagement;

    private com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository tontineSessionRepository;

    private java.time.Clock clock = java.time.Clock.systemDefaultZone();

    @org.springframework.beans.factory.annotation.Autowired
    public void setClock(java.time.Clock clock) {
        this.clock = clock;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setTontineSessionRepository(
            com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository repository) {
        this.tontineSessionRepository = repository;
    }

    public FieldDayPlanDto createOrReplacePlan(FieldDayPlanRequestDto request, String recoveryManagerUsername) {
        validateRequest(request);

        LocalDate planDate = request.getPlanDate();
        planRepository.findByRecoveryManagerUsernameAndPlanDateAndStatus(
                recoveryManagerUsername, planDate, FieldDayPlanStatus.ACTIVE
        ).ifPresent(existing -> {
            existing.setStatus(FieldDayPlanStatus.CLOSED);
            planRepository.save(existing);
            planRepository.flush();
        });

        RecoveryFieldDayPlan plan = new RecoveryFieldDayPlan();
        plan.setAgencyId(com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId());
        plan.setRecoveryManagerUsername(recoveryManagerUsername);
        plan.setPlanDate(planDate);
        plan.setStatus(FieldDayPlanStatus.ACTIVE);
        plan.setCommercialUsernamesJson(toJson(normalizeUsernames(request.getCommercialUsernames())));
        plan.setQuartersJson(toJson(normalizeQuarters(request.getQuarters())));

        return toDto(planRepository.save(plan));
    }

    @Transactional(readOnly = true)
    public Optional<FieldDayPlanDto> getTodayPlan(String recoveryManagerUsername) {
        return planRepository.findByRecoveryManagerUsernameAndPlanDateAndStatus(
                recoveryManagerUsername, LocalDate.now(), FieldDayPlanStatus.ACTIVE
        ).map(this::toDto);
    }

    public FieldDayPlanDto updatePlan(Long planId, FieldDayPlanRequestDto request, String recoveryManagerUsername) {
        validateRequest(request);
        RecoveryFieldDayPlan plan = planRepository.findByIdAndRecoveryManagerUsername(planId, recoveryManagerUsername)
                .orElseThrow(() -> new ApplicationException("Plan terrain introuvable"));
        if (plan.getStatus() != FieldDayPlanStatus.ACTIVE) {
            throw new ApplicationException("Seul un plan ACTIVE peut être modifié");
        }
        if (!plan.getPlanDate().equals(LocalDate.now())) {
            throw new ApplicationException("Modification autorisée uniquement pour le plan du jour");
        }

        plan.setCommercialUsernamesJson(toJson(normalizeUsernames(request.getCommercialUsernames())));
        plan.setQuartersJson(toJson(normalizeQuarters(request.getQuarters())));
        return toDto(planRepository.save(plan));
    }

    public FieldDayPlanDto closePlan(Long planId, String recoveryManagerUsername) {
        RecoveryFieldDayPlan plan = planRepository.findByIdAndRecoveryManagerUsername(planId, recoveryManagerUsername)
                .orElseThrow(() -> new ApplicationException("Plan terrain introuvable"));
        plan.setStatus(FieldDayPlanStatus.CLOSED);
        return toDto(planRepository.save(plan));
    }

    public RmPackClientDto updateClientContact(Long clientId, RmClientContactUpdateDto dto, String recoveryManagerUsername) {
        FieldDayPlanDto plan = getTodayPlan(recoveryManagerUsername)
                .orElseThrow(() -> new ApplicationException("Aucun plan terrain ACTIVE pour aujourd'hui"));

        Client client = clientService.getById(clientId);
        assertClientInActivePlan(client, plan);

        boolean hasPhone = StringUtils.hasText(dto.getPhone());
        boolean hasGeo = dto.getLatitude() != null || dto.getLongitude() != null || StringUtils.hasText(dto.getMll());
        if (!hasPhone && !hasGeo) {
            throw new ApplicationException("Fournissez au moins le téléphone ou la géolocalisation");
        }
        if ((dto.getLatitude() == null) != (dto.getLongitude() == null)) {
            throw new ApplicationException("Latitude et longitude doivent être fournies ensemble");
        }

        clientService.updatePhoneAndGeo(
                clientId,
                dto.getPhone(),
                dto.getLatitude(),
                dto.getLongitude(),
                dto.getMll()
        );
        Client updated = clientService.getById(clientId);
        return RmPackClientDto.builder()
                .id(updated.getId())
                .firstname(updated.getFirstname())
                .lastname(updated.getLastname())
                .fullName(updated.getFullName())
                .phone(updated.getPhone())
                .quarter(updated.getQuarter())
                .collector(updated.getCollector())
                .tontineCollector(updated.getTontineCollector())
                .latitude(updated.getLatitude())
                .longitude(updated.getLongitude())
                .mll(updated.getMll())
                .build();
    }

    private void assertClientInActivePlan(Client client, FieldDayPlanDto plan) {
        List<String> commercials = plan.getCommercialUsernames() != null ? plan.getCommercialUsernames() : List.of();
        String collector = client.getCollector();
        boolean collectorOk = StringUtils.hasText(collector)
                && commercials.stream().anyMatch(c -> c.equalsIgnoreCase(collector.trim()));
        if (!collectorOk) {
            throw new ApplicationException("Client hors périmètre du plan (commercial)");
        }

        List<String> quarters = plan.getQuarters() != null ? plan.getQuarters() : List.of();
        if (!quarters.isEmpty()) {
            String clientQuarter = client.getQuarter();
            boolean quarterOk = StringUtils.hasText(clientQuarter)
                    && quarters.stream().anyMatch(q -> q.equalsIgnoreCase(clientQuarter.trim()));
            if (!quarterOk) {
                throw new ApplicationException("Client hors périmètre du plan (quartier)");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<RmCollectorStatDto> getCollectorStats() {
        int sessionYear = LocalDate.now().getYear();
        Set<String> usernameSet = new LinkedHashSet<>();
        creditRepository.findDistinctCollectors().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .forEach(usernameSet::add);
        tontineMemberRepository.findDistinctTontineCollectorsBySessionYear(sessionYear, State.ENABLED).stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .forEach(usernameSet::add);

        Map<String, Long> tontineMemberCounts = loadInProgressTontineCounts(sessionYear, usernameSet);

        List<RmCollectorStatDto> stats = new ArrayList<>();
        for (String username : usernameSet) {
            List<CreditLateDTO> lates = creditLateService.getLateCredits(username, null, null);
            List<String> quarters = lates.stream()
                    .map(CreditLateDTO::getClientQuarter)
                    .filter(StringUtils::hasText)
                    .map(String::trim)
                    .distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.toCollection(ArrayList::new));
            if (quarters.isEmpty()) {
                quarters.addAll(loadPortfolioQuarters(username, sessionYear));
                quarters = quarters.stream()
                        .distinct()
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .collect(Collectors.toList());
            }
            double total = lates.stream()
                    .mapToDouble(d -> d.getTotalAmountRemaining() != null ? d.getTotalAmountRemaining() : 0.0)
                    .sum();
            stats.add(RmCollectorStatDto.builder()
                    .username(username)
                    .lateCount(lates.size())
                    .totalAmountRemaining(total)
                    .tontineMemberCount(tontineMemberCounts.getOrDefault(username, 0L))
                    .quarters(quarters)
                    .build());
        }
        stats.sort(Comparator.comparingLong(RmCollectorStatDto::getLateCount).reversed()
                .thenComparing(Comparator.comparingLong(RmCollectorStatDto::getTontineMemberCount).reversed())
                .thenComparing(RmCollectorStatDto::getUsername, String.CASE_INSENSITIVE_ORDER));
        return stats;
    }

    /**
     * Commerciaux qui suivent une tontine en cours, même sans retard crédit ni retard de cotisation.
     */
    private Map<String, Long> loadInProgressTontineCounts(int sessionYear, Set<String> usernameSet) {
        Map<String, Long> counts = new HashMap<>();
        List<Object[]> rows = tontineMemberRepository.countInProgressByTontineCollector(
                sessionYear, State.ENABLED, TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        if (rows == null) {
            return counts;
        }
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || row[0] == null) {
                continue;
            }
            String username = canonicalUsername(usernameSet, row[0].toString().trim());
            if (!StringUtils.hasText(username)) {
                continue;
            }
            long count = row[1] instanceof Number number ? number.longValue() : 0L;
            if (count <= 0) {
                continue;
            }
            counts.merge(username, count, Long::sum);
            usernameSet.add(username);
        }
        return counts;
    }

    private String canonicalUsername(Set<String> usernameSet, String raw) {
        if (!StringUtils.hasText(raw)) {
            return raw;
        }
        for (String existing : usernameSet) {
            if (existing.equalsIgnoreCase(raw)) {
                return existing;
            }
        }
        return raw;
    }

    private List<String> loadPortfolioQuarters(String username, int sessionYear) {
        Set<String> quarters = new LinkedHashSet<>();
        creditRecoveryQueryRepository.findDistinctClientQuartersByCollector(username).stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .forEach(quarters::add);
        tontineMemberRepository.findDistinctQuartersBySessionYearAndTontineCollector(
                sessionYear, username, State.ENABLED).stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .forEach(quarters::add);
        return new ArrayList<>(quarters);
    }

    @Transactional(readOnly = true)
    public RmOfflinePackDto buildOfflinePack(Long planId, String recoveryManagerUsername, boolean includeTontine) {
        RecoveryFieldDayPlan plan = planRepository.findByIdAndRecoveryManagerUsername(planId, recoveryManagerUsername)
                .orElseThrow(() -> new ApplicationException("Plan terrain introuvable"));
        if (plan.getStatus() != FieldDayPlanStatus.ACTIVE) {
            throw new ApplicationException("Le pack offline n'est disponible que pour un plan ACTIVE");
        }

        List<String> commercials = fromJson(plan.getCommercialUsernamesJson());
        List<String> quarters = fromJson(plan.getQuartersJson());
        Set<String> quarterFilter = quarters.stream()
                .filter(StringUtils::hasText)
                .map(q -> q.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        List<CreditLateDTO> lateCredits = loadPlanCredits(commercials, quarterFilter, false);
        List<CreditLateDTO> inProgressCredits = loadPlanCredits(commercials, quarterFilter, true);

        Map<Long, RmPackClientDto> clientsById = new LinkedHashMap<>();
        addPackClients(clientsById, lateCredits);
        addPackClients(clientsById, inProgressCredits);

        LinkedHashSet<Long> creditIds = new LinkedHashSet<>();
        inProgressCredits.stream().map(CreditLateDTO::getId).filter(Objects::nonNull).forEach(creditIds::add);
        lateCredits.stream().map(CreditLateDTO::getId).filter(Objects::nonNull).forEach(creditIds::add);
        List<CreditFieldControlDto> controlsToday = loadLatestFieldControls(new ArrayList<>(creditIds));

        List<RmPackTontineMemberDto> tontineMembers = includeTontine
                ? loadTontineMembers(commercials, quarterFilter, clientsById)
                : List.of();
        List<Long> tontineMemberIds = tontineMembers.stream()
                .map(RmPackTontineMemberDto::getId)
                .filter(Objects::nonNull)
                .toList();
        List<TontineMemberFieldControlDto> tontineControlsToday = includeTontine
                ? loadLatestTontineFieldControls(tontineMemberIds)
                : List.of();

        List<RmCommercialRefDto> commercialRefs = commercials.stream()
                .map(u -> RmCommercialRefDto.builder().username(u).displayName(u).build())
                .toList();

        long estimatedBytes = (lateCredits.size() + inProgressCredits.size()) * BYTES_PER_LATE_CREDIT_ESTIMATE
                + clientsById.size() * 2_000L
                + tontineMembers.size() * BYTES_PER_TONTINE_MEMBER_ESTIMATE;

        var session = tontineSessionRepository == null ? null
                : tontineSessionRepository.findByYear(LocalDate.now(clock).getYear()).orElse(null);
        return RmOfflinePackDto.builder()
                .planId(plan.getId())
                .planDate(plan.getPlanDate())
                .generatedAt(Instant.now())
                .stats(RmOfflinePackStatsDto.builder()
                        .lateCredits(lateCredits.size())
                        .clients(clientsById.size())
                        .tontineMembers(tontineMembers.size())
                        .estimatedBytes(estimatedBytes)
                        .build())
                .commercials(commercialRefs)
                .promoters(promoterRefs())
                .lateCredits(lateCredits)
                .inProgressCredits(inProgressCredits)
                .clients(new ArrayList<>(clientsById.values()))
                .creditFieldControlsToday(controlsToday)
                .tontineMembers(tontineMembers)
                .tontineFieldControlsToday(tontineControlsToday)
                .tontineAutoVerifyOnFieldControl(parameterService != null && parameterService.isEnabled(
                        TontineMemberFieldControlService.AUTO_VERIFY_PARAMETER_KEY))
                .tontineSessionId(session != null ? session.getId() : null)
                .tontineCollectionClosed(session != null
                        && session.getStatus() == com.optimize.elykia.tontine.domain.TontineSessionStatus.CLOSED)
                .tontineStaffFee(session != null ? TontineMoney.toNullableDouble(session.getMembershipFeeStaff()) : null)
                .build();
    }

    private List<RmCommercialRefDto> promoterRefs() {
        if (userManagement == null) {
            return List.of();
        }
        List<User> promoters = userManagement.getPromoters();
        if (promoters == null || promoters.isEmpty()) {
            return List.of();
        }
        List<RmCommercialRefDto> refs = new ArrayList<>();
        for (User promoter : promoters) {
            if (promoter == null || !StringUtils.hasText(promoter.getUsername())) {
                continue;
            }
            String username = promoter.getUsername().trim();
            String display = ((promoter.getFirstname() == null ? "" : promoter.getFirstname().trim()) + " "
                    + (promoter.getLastname() == null ? "" : promoter.getLastname().trim())).trim();
            refs.add(RmCommercialRefDto.builder()
                    .username(username)
                    .displayName(StringUtils.hasText(display) ? display : username)
                    .build());
        }
        return refs;
    }

    private List<CreditLateDTO> loadPlanCredits(
            List<String> commercials,
            Set<String> quarterFilter,
            boolean inProgress) {
        List<CreditLateDTO> credits = new ArrayList<>();
        for (String commercial : commercials) {
            List<CreditLateDTO> forCommercial = inProgress
                    ? creditLateService.getInProgressCredits(commercial)
                    : creditLateService.getLateCredits(commercial, null, null);
            if (quarterFilter.isEmpty()) {
                credits.addAll(forCommercial);
            } else {
                forCommercial.stream()
                        .filter(dto -> matchesQuarter(dto.getClientQuarter(), quarterFilter))
                        .forEach(credits::add);
            }
        }
        return credits;
    }

    private static boolean matchesQuarter(String quarter, Set<String> quarterFilter) {
        return quarter != null && quarterFilter.contains(quarter.trim().toLowerCase(Locale.ROOT));
    }

    private void addPackClients(Map<Long, RmPackClientDto> clientsById, List<CreditLateDTO> credits) {
        for (CreditLateDTO credit : credits) {
            if (credit.getClientId() == null || clientsById.containsKey(credit.getClientId())) {
                continue;
            }
            clientsById.put(credit.getClientId(), loadClientDto(credit));
        }
    }

    public Page<RmFieldTontineRowDto> pageTontineMembers(
            String search, int page, int size, RmFieldListProgress progress) {
        String folded = foldSearch(search);
        String digits = folded.replaceAll("\\D", "");
        // Motif complet, jamais null : un paramètre null est lié en bytea et Postgres refuse LIKE.
        String searchPattern = folded.isEmpty() ? "" : "%" + folded + "%";
        String digitsPattern = digits.isEmpty() ? "" : "%" + digits + "%";
        RmFieldListProgress effective = progress != null ? progress : RmFieldListProgress.ALL;
        Page<RmFieldTontineRowDto> rows = carnetTontineQueryRepository.pageFieldRows(
                LocalDate.now().getYear(),
                State.ENABLED,
                searchPattern,
                digitsPattern,
                effective.name(),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 40)));
        List<Long> memberIds = rows.getContent().stream()
                .map(RmFieldTontineRowDto::getId)
                .filter(Objects::nonNull)
                .toList();
        if (memberIds.isEmpty()) {
            return rows;
        }
        Map<Long, TontineMemberFieldControl> latestByMember = dedupeLatestTontine(
                tontineMemberFieldControlRepository.findLatestByMemberIds(memberIds));
        Map<Long, EcartDecisionView> views = recontrolPolicy != null
                ? recontrolPolicy.viewTontines(latestByMember.values())
                : Map.of();
        return rows.map(row -> {
            TontineMemberFieldControl control = latestByMember.get(row.getId());
            if (control == null) {
                return row;
            }
            EcartDecisionView view = control.getId() != null
                    ? views.getOrDefault(control.getId(), EcartDecisionView.none())
                    : EcartDecisionView.none();
            String status = control.getStatus() != null ? control.getStatus().name() : null;
            return row.withLatestControl(
                    status,
                    control.getDifferenceAmount(),
                    control.getObservedAt(),
                    view.status(),
                    view.modifiable());
        });
    }

    public RmPackTontineMemberDto getTontineMemberForField(Long id) {
        TontineMember member = tontineMemberRepository.findById(id)
                .orElseThrow(() -> new ApplicationException("Membre tontine introuvable"));
        Client client = member.getClient();
        if (client == null) {
            throw new ApplicationException("Membre tontine sans client");
        }
        int sessionYear = member.getTontineSession() != null && member.getTontineSession().getYear() != null
                ? member.getTontineSession().getYear()
                : LocalDate.now().getYear();
        Map<String, Double> monthAmounts = new HashMap<>();
        for (TontineMemberMonthlyAggregateDto agg : tontineCollectionRepository.sumMonthlyByMemberId(id, State.ENABLED)) {
            monthAmounts.put(agg.getYear() + "-" + agg.getMonth(), agg.getTotalAmount());
        }
        List<TontineMemberAmountHistory> history =
                amountHistoryRepository.findByTontineMember_IdOrderByStartDateAsc(id);
        List<RmPackTontineMonthDto> months = buildSessionMonths(
                sessionYear, monthAmounts, TontineMoney.toNullableDouble(member.getAmount()), history);
        Map<String, LocalDateTime> firstCollectionDates = loadFirstCollectionDates(List.of(id));
        List<RmPackTontineCollectorDto> collectors = buildCollectorsForMember(
                id,
                sessionYear,
                client.getTontineCollector(),
                tontineCollectionRepository.sumMonthlyByMemberIdAndCommercial(id, State.ENABLED),
                firstCollectionDates,
                TontineMoney.toNullableDouble(member.getAmount()),
                history);
        String firstname = client.getFirstname() != null ? client.getFirstname() : "";
        String lastname = client.getLastname() != null ? client.getLastname() : "";
        String fullName = (firstname + " " + lastname).trim();
        if (!StringUtils.hasText(fullName)) {
            fullName = "Client #" + client.getId();
        }
        return RmPackTontineMemberDto.builder()
                .id(member.getId())
                .clientId(client.getId())
                .clientName(fullName)
                .clientPhone(client.getPhone())
                .clientQuarter(client.getQuarter())
                .tontineCollector(client.getTontineCollector())
                .sessionYear(sessionYear)
                .amount(TontineMoney.toNullableDouble(member.getAmount()))
                .totalContribution(TontineMoney.toNullableDouble(member.getTotalContribution()))
                .deliveryStatus(member.getDeliveryStatus() != null ? member.getDeliveryStatus().name() : null)
                .carnetVerified(Boolean.TRUE.equals(member.getCarnetVerified()))
                .carnetVerifiedAt(member.getCarnetVerifiedAt())
                .carnetVerifiedBy(member.getCarnetVerifiedBy())
                .societyShare(TontineMoney.toNullableDouble(member.getSocietyShare()))
                .societyShareStatus(member.getSocietyShareStatus() != null ? member.getSocietyShareStatus().name() : "AUTO")
                .societyShareLocked(Boolean.TRUE.equals(member.getSocietyShareLocked()))
                .societyShareComputed(TontineMoney.toDouble(member.getSocietyShareComputed() != null ? member.getSocietyShareComputed() : member.getSocietyShare()))
                .availableContribution(TontineMoney.toNullableDouble(member.getAvailableContribution()))
                .regularContribution(Math.max(0.0, TontineMoney.toDouble(member.getTotalContribution())
                        - TontineMoney.toDouble(member.getTotalDeliveryCollections())))
                .societyShareAdjustmentMode(com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentMode.orDefault(
                        member.getTontineSession() != null ? member.getTontineSession().getSocietyShareAdjustmentMode() : null).name())
                .months(months)
                .collectors(collectors)
                .build();
    }

    private static String foldSearch(String search) {
        if (search == null) {
            return "";
        }
        return Normalizer.normalize(search, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private List<RmPackTontineMemberDto> loadTontineMembers(
            List<String> commercials,
            Set<String> quarterFilter,
            Map<Long, RmPackClientDto> clientsById) {
        if (commercials == null || commercials.isEmpty()) {
            return List.of();
        }
        int sessionYear = LocalDate.now().getYear();
        List<TontineMember> members = tontineMemberRepository.findActiveBySessionYearAndTontineCollectors(
                sessionYear, commercials, State.ENABLED);
        if (members.isEmpty()) {
            return List.of();
        }

        Map<Long, Map<String, Double>> amountsByMemberMonth = new HashMap<>();
        List<TontineMemberMonthlyAggregateDto> aggregates = tontineCollectionRepository
                .sumMonthlyBySessionYearAndTontineCollectors(sessionYear, commercials, State.ENABLED);
        for (TontineMemberMonthlyAggregateDto agg : aggregates) {
            if (agg.getMemberId() == null) {
                continue;
            }
            String key = agg.getYear() + "-" + agg.getMonth();
            amountsByMemberMonth
                    .computeIfAbsent(agg.getMemberId(), id -> new HashMap<>())
                    .put(key, agg.getTotalAmount());
        }

        Map<Long, List<TontineMemberMonthlyByCommercialAggregateDto>> byCommercialAggs = new HashMap<>();
        for (TontineMemberMonthlyByCommercialAggregateDto agg : tontineCollectionRepository
                .sumMonthlyBySessionYearAndCommercialForCollectors(sessionYear, commercials, State.ENABLED)) {
            if (agg.getMemberId() == null) {
                continue;
            }
            byCommercialAggs.computeIfAbsent(agg.getMemberId(), id -> new ArrayList<>()).add(agg);
        }
        List<Long> memberIds = members.stream()
                .map(TontineMember::getId)
                .filter(Objects::nonNull)
                .toList();
        Map<String, LocalDateTime> firstCollectionDates = loadFirstCollectionDates(memberIds);
        Map<Long, List<TontineMemberAmountHistory>> historyByMember = loadAmountHistories(memberIds);

        List<RmPackTontineMemberDto> result = new ArrayList<>();
        for (TontineMember member : members) {
            Client client = member.getClient();
            if (client == null) {
                continue;
            }
            String quarter = client.getQuarter();
            if (!quarterFilter.isEmpty()) {
                if (!StringUtils.hasText(quarter)
                        || !quarterFilter.contains(quarter.trim().toLowerCase(Locale.ROOT))) {
                    continue;
                }
            }

            if (client.getId() != null && !clientsById.containsKey(client.getId())) {
                clientsById.put(client.getId(), toPackClientFromEntity(client, client.getTontineCollector()));
            }

            String firstname = client.getFirstname() != null ? client.getFirstname() : "";
            String lastname = client.getLastname() != null ? client.getLastname() : "";
            String fullName = (firstname + " " + lastname).trim();
            if (!StringUtils.hasText(fullName)) {
                fullName = "Client #" + client.getId();
            }

            Map<String, Double> monthAmounts = amountsByMemberMonth.getOrDefault(member.getId(), Map.of());
            List<TontineMemberAmountHistory> history =
                    historyByMember.getOrDefault(member.getId(), List.of());
            List<RmPackTontineMonthDto> months = buildSessionMonths(
                    sessionYear, monthAmounts, TontineMoney.toNullableDouble(member.getAmount()), history);
            List<RmPackTontineCollectorDto> collectors = buildCollectorsForMember(
                    member.getId(),
                    sessionYear,
                    client.getTontineCollector(),
                    byCommercialAggs.getOrDefault(member.getId(), List.of()),
                    firstCollectionDates,
                    TontineMoney.toNullableDouble(member.getAmount()),
                    history);

            result.add(RmPackTontineMemberDto.builder()
                    .id(member.getId())
                    .clientId(client.getId())
                    .clientName(fullName)
                    .clientPhone(client.getPhone())
                    .clientQuarter(quarter)
                    .tontineCollector(client.getTontineCollector())
                    .sessionYear(member.getTontineSession() != null ? member.getTontineSession().getYear() : sessionYear)
                    .amount(TontineMoney.toNullableDouble(member.getAmount()))
                    .totalContribution(TontineMoney.toNullableDouble(member.getTotalContribution()))
                    .deliveryStatus(member.getDeliveryStatus() != null ? member.getDeliveryStatus().name() : null)
                    .carnetVerified(Boolean.TRUE.equals(member.getCarnetVerified()))
                    .carnetVerifiedAt(member.getCarnetVerifiedAt())
                    .carnetVerifiedBy(member.getCarnetVerifiedBy())
                    .societyShare(TontineMoney.toNullableDouble(member.getSocietyShare()))
                    .societyShareStatus(member.getSocietyShareStatus() != null ? member.getSocietyShareStatus().name() : "AUTO")
                    .societyShareLocked(Boolean.TRUE.equals(member.getSocietyShareLocked()))
                    .societyShareComputed(TontineMoney.toDouble(member.getSocietyShareComputed() != null ? member.getSocietyShareComputed() : member.getSocietyShare()))
                    .availableContribution(TontineMoney.toNullableDouble(member.getAvailableContribution()))
                    .regularContribution(Math.max(0.0, TontineMoney.toDouble(member.getTotalContribution())
                            - TontineMoney.toDouble(member.getTotalDeliveryCollections())))
                    .societyShareAdjustmentMode(com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentMode.orDefault(
                            member.getTontineSession() != null ? member.getTontineSession().getSocietyShareAdjustmentMode() : null).name())
                    .months(months)
                    .collectors(collectors)
                    .build());
        }
        return result;
    }

    private List<RmPackTontineMonthDto> buildSessionMonths(
            int sessionYear,
            Map<String, Double> monthAmounts,
            Double currentAmount,
            List<TontineMemberAmountHistory> history) {
        List<RmPackTontineMonthDto> months = new ArrayList<>();
        for (Integer calendarMonth : TONTINE_CALENDAR_MONTHS) {
            String key = sessionYear + "-" + calendarMonth;
            double dailyAmount = TontineMoney.toDouble(amountHistoryHelper.getDailyAmountForMonth(
                    TontineMoney.of(currentAmount), history, YearMonth.of(sessionYear, calendarMonth)));
            months.add(RmPackTontineMonthDto.builder()
                    .year(sessionYear)
                    .month(calendarMonth)
                    .systemAmount(monthAmounts.getOrDefault(key, 0d))
                    .dailyAmount(dailyAmount)
                    .build());
        }
        return months;
    }

    private Map<Long, List<TontineMemberAmountHistory>> loadAmountHistories(List<Long> memberIds) {
        Map<Long, List<TontineMemberAmountHistory>> byMember = new HashMap<>();
        if (memberIds == null || memberIds.isEmpty()) {
            return byMember;
        }
        for (TontineMemberAmountHistory entry : amountHistoryRepository.findByMemberIds(memberIds)) {
            if (entry.getTontineMember() == null || entry.getTontineMember().getId() == null) {
                continue;
            }
            byMember.computeIfAbsent(entry.getTontineMember().getId(), id -> new ArrayList<>()).add(entry);
        }
        return byMember;
    }

    /** Clé composite memberId|commercialUsername → première date de collecte. */
    private Map<String, LocalDateTime> loadFirstCollectionDates(List<Long> memberIds) {
        Map<String, LocalDateTime> byKey = new HashMap<>();
        if (memberIds == null || memberIds.isEmpty()) {
            return byKey;
        }
        for (Object[] row : tontineCollectionRepository
                .findFirstCollectionDateByMemberAndCommercial(memberIds, State.ENABLED)) {
            if (row == null || row.length < 3 || row[0] == null || row[1] == null || row[2] == null) {
                continue;
            }
            Long memberId = ((Number) row[0]).longValue();
            String commercial = String.valueOf(row[1]).trim();
            LocalDateTime first = row[2] instanceof LocalDateTime
                    ? (LocalDateTime) row[2]
                    : null;
            if (first == null || !StringUtils.hasText(commercial)) {
                continue;
            }
            byKey.put(memberCommercialKey(memberId, commercial), first);
        }
        return byKey;
    }

    private static String memberCommercialKey(Long memberId, String commercial) {
        return memberId + "|" + commercial.toLowerCase(Locale.ROOT);
    }

    private List<RmPackTontineCollectorDto> buildCollectorsForMember(
            Long memberId,
            int sessionYear,
            String currentCollector,
            List<TontineMemberMonthlyByCommercialAggregateDto> aggregates,
            Map<String, LocalDateTime> firstCollectionDates,
            Double currentAmount,
            List<TontineMemberAmountHistory> history) {
        Map<String, Map<String, Double>> monthsByCommercial = new LinkedHashMap<>();
        Map<String, Double> totals = new HashMap<>();
        for (TontineMemberMonthlyByCommercialAggregateDto agg : aggregates) {
            if (!StringUtils.hasText(agg.getCommercialUsername())) {
                continue;
            }
            String commercial = agg.getCommercialUsername().trim();
            String monthKey = agg.getYear() + "-" + agg.getMonth();
            monthsByCommercial
                    .computeIfAbsent(commercial, key -> new HashMap<>())
                    .merge(monthKey, agg.getTotalAmount(), Double::sum);
            totals.merge(commercial, agg.getTotalAmount(), Double::sum);
        }
        if (StringUtils.hasText(currentCollector)
                && monthsByCommercial.keySet().stream()
                .noneMatch(c -> c.equalsIgnoreCase(currentCollector.trim()))) {
            monthsByCommercial.put(currentCollector.trim(), new HashMap<>());
            totals.putIfAbsent(currentCollector.trim(), 0d);
        }

        List<String> ordered = new ArrayList<>(monthsByCommercial.keySet());
        ordered.sort((a, b) -> {
            LocalDateTime fa = firstCollectionDates.get(memberCommercialKey(memberId, a));
            LocalDateTime fb = firstCollectionDates.get(memberCommercialKey(memberId, b));
            if (fa == null && fb == null) {
                return a.compareToIgnoreCase(b);
            }
            if (fa == null) {
                return 1;
            }
            if (fb == null) {
                return -1;
            }
            int cmp = fa.compareTo(fb);
            return cmp != 0 ? cmp : a.compareToIgnoreCase(b);
        });

        List<RmPackTontineCollectorDto> result = new ArrayList<>();
        for (String commercial : ordered) {
            Map<String, Double> monthAmounts = monthsByCommercial.getOrDefault(commercial, Map.of());
            result.add(RmPackTontineCollectorDto.builder()
                    .commercialUsername(commercial)
                    .currentCollector(StringUtils.hasText(currentCollector)
                            && commercial.equalsIgnoreCase(currentCollector.trim()))
                    .totalAmount(totals.getOrDefault(commercial, 0d))
                    .months(buildSessionMonths(sessionYear, monthAmounts, currentAmount, history))
                    .build());
        }
        return result;
    }

    /**
     * Dernier contrôle de chaque membre du pack, quelle que soit sa date
     * (le champ JSON historique reste {@code tontineFieldControlsToday}).
     */
    private List<TontineMemberFieldControlDto> loadLatestTontineFieldControls(List<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return List.of();
        }
        List<TontineMemberFieldControl> controls = dedupeLatestTontine(
                tontineMemberFieldControlRepository.findLatestByMemberIds(memberIds)).values().stream().toList();
        Map<Long, EcartDecisionView> views = recontrolPolicy != null
                ? recontrolPolicy.viewTontines(controls)
                : Map.of();
        return controls.stream()
                .map(entity -> toTontineFieldControlDto(entity, views.get(entity.getId())))
                .toList();
    }

    private Map<Long, TontineMemberFieldControl> dedupeLatestTontine(List<TontineMemberFieldControl> controls) {
        Map<Long, TontineMemberFieldControl> best = new LinkedHashMap<>();
        if (controls == null) {
            return best;
        }
        for (TontineMemberFieldControl control : controls) {
            Long memberId = control.getTontineMember() != null ? control.getTontineMember().getId() : null;
            if (memberId == null) {
                continue;
            }
            TontineMemberFieldControl current = best.get(memberId);
            if (current == null || isNewer(control, current)) {
                best.put(memberId, control);
            }
        }
        return best;
    }

    private TontineMemberFieldControlDto toTontineFieldControlDto(
            TontineMemberFieldControl entity,
            EcartDecisionView view) {
        List<TontineMemberFieldControlLineDto> lines = entity.getLines() == null
                ? List.of()
                : entity.getLines().stream()
                .map(line -> TontineMemberFieldControlLineDto.builder()
                        .id(line.getId())
                        .year(line.getYear())
                        .month(line.getMonth())
                        .commercialUsername(line.getCommercialUsername())
                        .notebookAmount(line.getNotebookAmount())
                        .systemAmount(line.getSystemAmount())
                        .differenceAmount(line.getDifferenceAmount())
                        .build())
                .toList();

        Map<String, double[]> byCommercial = new LinkedHashMap<>();
        for (TontineMemberFieldControlLineDto line : lines) {
            if (!StringUtils.hasText(line.getCommercialUsername())) {
                continue;
            }
            double[] acc = byCommercial.computeIfAbsent(
                    line.getCommercialUsername(), key -> new double[2]);
            acc[0] += line.getNotebookAmount() != null ? line.getNotebookAmount() : 0d;
            acc[1] += line.getSystemAmount() != null ? line.getSystemAmount() : 0d;
        }
        List<TontineMemberFieldControlCollectorDto> collectors = byCommercial.entrySet().stream()
                .map(entry -> {
                    double notebook = entry.getValue()[0];
                    double system = entry.getValue()[1];
                    double difference = notebook - system;
                    return TontineMemberFieldControlCollectorDto.builder()
                            .commercialUsername(entry.getKey())
                            .notebookTotalAmount(notebook)
                            .systemTotalAmount(system)
                            .differenceAmount(difference)
                            .status(Math.abs(difference) < 0.0001d
                                    ? FieldControlStatus.CONFORME
                                    : FieldControlStatus.ECART)
                            .build();
                })
                .toList();

        return TontineMemberFieldControlDto.builder()
                .id(entity.getId())
                .tontineMemberId(entity.getTontineMember() != null ? entity.getTontineMember().getId() : null)
                .reference(entity.getReference())
                .notebookTotalAmount(entity.getNotebookTotalAmount())
                .systemTotalAmount(entity.getSystemTotalAmount())
                .differenceAmount(entity.getDifferenceAmount())
                .status(entity.getStatus())
                .observedAt(entity.getObservedAt())
                .observedBy(entity.getObservedBy())
                .note(entity.getNote())
                .lines(lines)
                .collectors(collectors)
                .uncontrolledCollectors(List.of())
                .ecartDecisionStatus(view != null ? view.status() : null)
                .modifiable(view != null && view.modifiable())
                .build();
    }

    private RmPackClientDto loadClientDto(CreditLateDTO late) {
        Double latitude = null;
        Double longitude = null;
        String mll = null;
        String firstname = null;
        String lastname = null;
        String tontineCollector = null;
        String profilPhotoUrl = null;
        String profilPhotoThumbUrl = null;
        try {
            Optional<Credit> credit = creditRepository.findById(late.getId());
            if (credit.isPresent() && credit.get().getClient() != null) {
                Client client = credit.get().getClient();
                firstname = client.getFirstname();
                lastname = client.getLastname();
                tontineCollector = client.getTontineCollector();
                latitude = client.getLatitude();
                longitude = client.getLongitude();
                mll = client.getMll();
                profilPhotoUrl = client.getProfilPhotoUrl();
                profilPhotoThumbUrl = client.getProfilPhotoThumbUrl();
            }
        } catch (Exception e) {
            log.warn("Unable to load geo for client {}: {}", late.getClientId(), e.getMessage());
        }

        String fullName = late.getClientName();
        return RmPackClientDto.builder()
                .id(late.getClientId())
                .firstname(firstname)
                .lastname(lastname)
                .fullName(fullName)
                .phone(late.getClientPhone())
                .quarter(late.getClientQuarter())
                .collector(late.getCollector())
                .tontineCollector(tontineCollector)
                .latitude(latitude)
                .longitude(longitude)
                .mll(mll)
                .profilPhotoUrl(profilPhotoUrl)
                .profilPhotoThumbUrl(profilPhotoThumbUrl)
                .build();
    }

    private RmPackClientDto toPackClientFromEntity(Client client, String fallbackCollector) {
        String firstname = client.getFirstname() != null ? client.getFirstname() : "";
        String lastname = client.getLastname() != null ? client.getLastname() : "";
        String fullName = (firstname + " " + lastname).trim();
        if (!StringUtils.hasText(fullName)) {
            fullName = "Client #" + client.getId();
        }
        return RmPackClientDto.builder()
                .id(client.getId())
                .firstname(client.getFirstname())
                .lastname(client.getLastname())
                .fullName(fullName)
                .phone(client.getPhone())
                .quarter(client.getQuarter())
                .collector(StringUtils.hasText(client.getCollector()) ? client.getCollector() : fallbackCollector)
                .tontineCollector(client.getTontineCollector())
                .latitude(client.getLatitude())
                .longitude(client.getLongitude())
                .mll(client.getMll())
                .profilPhotoUrl(client.getProfilPhotoUrl())
                .profilPhotoThumbUrl(client.getProfilPhotoThumbUrl())
                .build();
    }

    /**
     * Dernier contrôle de chaque crédit du pack, quelle que soit sa date
     * (champ JSON historique {@code creditFieldControlsToday}).
     * Les cartes Terrain s'appuient sur ce contrôle pour compter tout le travail
     * déjà fait sur les dossiers téléchargés.
     */
    private List<CreditFieldControlDto> loadLatestFieldControls(List<Long> creditIds) {
        if (creditIds.isEmpty()) {
            return List.of();
        }
        List<CreditFieldControl> controls = dedupeLatestCredit(
                creditFieldControlRepository.findLatestByCreditIds(creditIds));
        Map<Long, EcartDecisionView> views = recontrolPolicy != null
                ? recontrolPolicy.viewCredits(controls)
                : Map.of();
        return controls.stream()
                .map(entity -> toFieldControlDto(entity, views.get(entity.getId())))
                .toList();
    }

    private List<CreditFieldControl> dedupeLatestCredit(List<CreditFieldControl> controls) {
        Map<Long, CreditFieldControl> best = new LinkedHashMap<>();
        if (controls == null) {
            return List.of();
        }
        for (CreditFieldControl control : controls) {
            Long creditId = control.getCredit() != null ? control.getCredit().getId() : null;
            if (creditId == null) {
                continue;
            }
            CreditFieldControl current = best.get(creditId);
            if (current == null || isNewer(control.getObservedAt(), control.getId(),
                    current.getObservedAt(), current.getId())) {
                best.put(creditId, control);
            }
        }
        return new ArrayList<>(best.values());
    }

    private static boolean isNewer(TontineMemberFieldControl candidate, TontineMemberFieldControl current) {
        return isNewer(candidate.getObservedAt(), candidate.getId(), current.getObservedAt(), current.getId());
    }

    private static boolean isNewer(
            LocalDateTime candidateAt,
            Long candidateId,
            LocalDateTime currentAt,
            Long currentId) {
        if (candidateAt == null) {
            return false;
        }
        if (currentAt == null) {
            return true;
        }
        int compared = candidateAt.compareTo(currentAt);
        if (compared != 0) {
            return compared > 0;
        }
        long left = candidateId != null ? candidateId : 0L;
        long right = currentId != null ? currentId : 0L;
        return left > right;
    }

    private CreditFieldControlDto toFieldControlDto(CreditFieldControl entity, EcartDecisionView view) {
        return CreditFieldControlDto.builder()
                .id(entity.getId())
                .creditId(entity.getCredit() != null ? entity.getCredit().getId() : null)
                .reference(entity.getReference())
                .notebookTotalAmount(entity.getNotebookTotalAmount())
                .systemTotalAmountPaid(entity.getSystemTotalAmountPaid())
                .differenceAmount(entity.getDifferenceAmount())
                .status(entity.getStatus())
                .observedAt(entity.getObservedAt())
                .observedBy(entity.getObservedBy())
                .note(entity.getNote())
                .ecartDecisionStatus(view != null ? view.status() : null)
                .modifiable(view != null && view.modifiable())
                .build();
    }

    private void validateRequest(FieldDayPlanRequestDto request) {
        if (request.getCommercialUsernames() == null || request.getCommercialUsernames().isEmpty()) {
            throw new ApplicationException("Au moins un commercial est requis");
        }
        List<String> normalized = normalizeUsernames(request.getCommercialUsernames());
        if (normalized.size() > MAX_COMMERCIALS) {
            throw new ApplicationException("Maximum " + MAX_COMMERCIALS + " commerciaux par plan");
        }
        if (normalized.isEmpty()) {
            throw new ApplicationException("Au moins un commercial est requis");
        }
    }

    private List<String> normalizeUsernames(List<String> usernames) {
        if (usernames == null) {
            return List.of();
        }
        return usernames.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
    }

    private List<String> normalizeQuarters(List<String> quarters) {
        if (quarters == null) {
            return List.of();
        }
        return quarters.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
    }

    private FieldDayPlanDto toDto(RecoveryFieldDayPlan plan) {
        return FieldDayPlanDto.builder()
                .id(plan.getId())
                .recoveryManagerUsername(plan.getRecoveryManagerUsername())
                .planDate(plan.getPlanDate())
                .status(plan.getStatus())
                .commercialUsernames(fromJson(plan.getCommercialUsernamesJson()))
                .quarters(fromJson(plan.getQuartersJson()))
                .build();
    }

    private String toJson(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values != null ? values : List.of());
        } catch (JacksonException e) {
            throw new ApplicationException("Erreur sérialisation plan terrain");
        }
    }

    private List<String> fromJson(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JacksonException e) {
            log.warn("Invalid plan JSON: {}", e.getMessage());
            return List.of();
        }
    }
}
