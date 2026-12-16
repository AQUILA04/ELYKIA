package com.optimize.elykia.reporting.application;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.tontine.application.TontinePackTrackingAndDeliveryService;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Agrégations transverses du module Pilotage : compteurs clients 2027, synthèse des packs tontine et
 * échéancier des contrats du personnel.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PilotageInsightsService {

    private final ClientRepository clientRepository;
    private final StaffContractRepository staffContractRepository;
    private final StaffMemberRepository staffMemberRepository;
    private final TontinePackTrackingAndDeliveryService packTrackingService;
    private final Clock clock;

    /** Compteurs clients par statut d'activation, globalement et par commercial (RG-39). */
    public ClientStatusInsights clientStatusInsights(Long agencyId) {
        Long scope = scopeAgency(agencyId);
        LocalDate today = LocalDate.now(clock);
        // Début du cycle courant : 1er janvier de l'année en cours.
        List<Object[]> rows = clientRepository.countByActivationStatusGrouped(
                scope, today.withDayOfYear(1).atStartOfDay());

        Map<String, Map<ClientActivationStatus, long[]>> byCommercial = new LinkedHashMap<>();
        Map<ClientActivationStatus, long[]> totals = new EnumMap<>(ClientActivationStatus.class);
        for (Object[] row : rows) {
            String commercial = row[1] == null ? "—" : (String) row[1];
            ClientActivationStatus status = (ClientActivationStatus) row[2];
            long count = ((Number) row[3]).longValue();
            long renewed = row[4] == null ? 0L : ((Number) row[4]).longValue();
            accumulate(byCommercial.computeIfAbsent(commercial, k -> new EnumMap<>(ClientActivationStatus.class)),
                    status, count, renewed);
            accumulate(totals, status, count, renewed);
        }
        List<CommercialClientStatus> perCommercial = byCommercial.entrySet().stream()
                .map(e -> toCommercial(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(CommercialClientStatus::total).reversed())
                .toList();
        CommercialClientStatus global = toCommercial("TOTAL", totals);
        return new ClientStatusInsights(global, perCommercial);
    }

    /** Synthèse des packs tontine de la session (réutilise le tableau de bord packs : pas de double comptage). */
    public TontinePackDtos.PackDashboardView packSummary(Long sessionId, boolean includeFinancials) {
        return packTrackingService.buildDashboard(sessionId, AgencyContext.getCurrentAgencyId(), includeFinancials);
    }

    /** Contrats actifs arrivant à échéance (fin de contrat ou fin de période d'essai) dans {@code horizonDays}. */
    public List<ContractDeadline> contractSchedule(int horizonDays, Long agencyId) {
        if (horizonDays < 1 || horizonDays > 365) {
            throw new CustomValidationException("L'horizon doit être compris entre 1 et 365 jours.");
        }
        Long scope = scopeAgency(agencyId);
        LocalDate today = LocalDate.now(clock);
        LocalDate limit = today.plusDays(horizonDays);
        List<StaffContract> contracts = staffContractRepository.findActiveWithAlertableDates().stream()
                .filter(c -> scope == null || scope.equals(c.getAgencyId()))
                .toList();
        Map<Long, StaffMember> members = staffMemberRepository
                .findAllById(contracts.stream().map(StaffContract::getStaffMemberId).distinct().toList())
                .stream().collect(Collectors.toMap(StaffMember::getId, Function.identity()));

        return contracts.stream()
                .flatMap(c -> {
                    StaffMember m = members.get(c.getStaffMemberId());
                    String name = m == null ? "—" : m.getFullName();
                    java.util.stream.Stream.Builder<ContractDeadline> b = java.util.stream.Stream.builder();
                    if (inWindow(c.getEndDate(), today, limit)) {
                        b.add(new ContractDeadline(c.getId(), c.getContractNumber(), c.getStaffMemberId(), name,
                                c.getAgencyId(), "CONTRACT_END", c.getEndDate(),
                                java.time.temporal.ChronoUnit.DAYS.between(today, c.getEndDate())));
                    }
                    if (inWindow(c.getProbationEndDate(), today, limit)) {
                        b.add(new ContractDeadline(c.getId(), c.getContractNumber(), c.getStaffMemberId(), name,
                                c.getAgencyId(), "PROBATION_END", c.getProbationEndDate(),
                                java.time.temporal.ChronoUnit.DAYS.between(today, c.getProbationEndDate())));
                    }
                    return b.build();
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(ContractDeadline::dueDate))
                .toList();
    }

    private static boolean inWindow(LocalDate date, LocalDate from, LocalDate to) {
        return date != null && !date.isBefore(from) && !date.isAfter(to);
    }

    private static void accumulate(Map<ClientActivationStatus, long[]> map, ClientActivationStatus status,
                                   long count, long renewed) {
        long[] acc = map.computeIfAbsent(status, k -> new long[2]);
        acc[0] += count;
        acc[1] += renewed;
    }

    private static CommercialClientStatus toCommercial(String label, Map<ClientActivationStatus, long[]> map) {
        long active = value(map, ClientActivationStatus.ACTIVE, 0);
        long dormant = value(map, ClientActivationStatus.DORMANT, 0);
        long archived = value(map, ClientActivationStatus.ARCHIVED, 0);
        long pending = value(map, ClientActivationStatus.PENDING, 0);
        long renewed = value(map, ClientActivationStatus.ACTIVE, 1);
        // Seuls les anciens clients sont éligibles : les créations du cycle (actives, non renouvelées) sont exclues.
        long eligible = renewed + dormant;
        double rate = eligible == 0 ? 0.0 : Math.round(renewed * 10000.0 / eligible) / 100.0;
        return new CommercialClientStatus(label, active, dormant, archived, pending, active + dormant + archived + pending,
                renewed, rate);
    }

    private static long value(Map<ClientActivationStatus, long[]> map, ClientActivationStatus status, int idx) {
        long[] acc = map.get(status);
        return acc == null ? 0L : acc[idx];
    }

    private static Long scopeAgency(Long requested) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null) {
            if (requested != null && !current.equals(requested)) {
                throw new CustomValidationException("Accès refusé aux données d'une autre agence.");
            }
            return current;
        }
        return requested;
    }

    public record CommercialClientStatus(
            String commercialUsername,
            long active,
            long dormant,
            long archived,
            long pending,
            long total,
            long renewedThisCycle,
            double renewalRatePercent) {
    }

    public record ClientStatusInsights(CommercialClientStatus global, List<CommercialClientStatus> perCommercial) {
    }

    public record ContractDeadline(
            Long contractId,
            String contractNumber,
            Long staffMemberId,
            String staffFullName,
            Long agencyId,
            String kind,
            LocalDate dueDate,
            long daysLeft) {
    }
}
