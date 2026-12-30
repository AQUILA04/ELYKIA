package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.application.CatalogPackService;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberFieldControlRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackReportDtos.ControlReport;
import com.optimize.elykia.tontine.web.dto.TontinePackReportDtos.ControlRow;
import com.optimize.elykia.tontine.web.dto.TontinePackReportDtos.LifeEdition;
import com.optimize.elykia.tontine.web.dto.TontinePackReportDtos.LifeEvent;
import com.optimize.elykia.tontine.web.dto.TontinePackReportDtos.PackLife;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Rapports v3.0 : inscriptions au contrôle (RG-47) et vie d'un pack. Aucun coût ni marge. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TontinePackReportService {

    private final TontineMemberRepository memberRepository;
    private final TontineMemberPackRepository memberPackRepository;
    private final TontineMemberFieldControlRepository fieldControlRepository;
    private final TontinePackRepository packRepository;
    private final CatalogPackService catalogPackService;

    public ControlReport controlReport(Long sessionId) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        List<TontineMember> members = memberRepository.findByTontineSession_IdAndState(sessionId, State.ENABLED)
                .stream()
                .filter(m -> agencyId == null || agencyId.equals(m.getTontineSession().getAgencyId()))
                .toList();
        Map<Long, Integer> packCounts = members.stream().collect(Collectors.toMap(TontineMember::getId,
                m -> memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(m.getId()).size()));
        Map<Integer, Long> packsPerMember = packCounts.values().stream()
                .collect(Collectors.groupingBy(count -> count, TreeMap::new, Collectors.counting()));

        List<TontineMember> controlled = members.stream()
                .filter(m -> m.getEnrolmentOrigin() != null || Boolean.TRUE.equals(m.getLateEnrolment()))
                .toList();
        Map<Long, Integer> gaps = fieldControlRepository
                .findByTontineMember_IdIn(controlled.stream().map(TontineMember::getId).toList())
                .stream()
                .filter(c -> c.getDifferenceAmount() != null && c.getDifferenceAmount() != 0)
                .collect(Collectors.groupingBy(c -> c.getTontineMember().getId(), Collectors.summingInt(c -> 1)));

        List<ControlRow> rows = controlled.stream().map(m -> new ControlRow(
                m.getId(),
                m.getClient() != null ? m.getClient().getFullName() : null,
                m.getClient() != null ? m.getClient().getTontineCollector() : null,
                m.getEnrolledBy(),
                m.getRegistrationDate(),
                m.getAcknowledgementStatus(),
                Boolean.TRUE.equals(m.getLateEnrolment()),
                m.getAcknowledgedAt() != null && m.getRegistrationDate() != null
                        ? Duration.between(m.getRegistrationDate(), m.getAcknowledgedAt()).toHours() : null,
                m.getRejectedReason(),
                gaps.getOrDefault(m.getId(), 0),
                packCounts.get(m.getId()))).toList();

        var delays = rows.stream().map(ControlRow::confirmationDelayHours).filter(h -> h != null)
                .mapToLong(Long::longValue).average();
        return new ControlReport(
                count(rows, TontineAcknowledgementStatus.PENDING),
                count(rows, TontineAcknowledgementStatus.ACKNOWLEDGED),
                count(rows, TontineAcknowledgementStatus.REJECTED),
                rows.stream().filter(ControlRow::late).count(),
                delays.isPresent() ? delays.getAsDouble() : null,
                packsPerMember,
                rows);
    }

    public PackLife packLife(Long packId) {
        TontinePack pack = packRepository.findById(packId)
                .orElseThrow(() -> new ResourceNotFoundException("Pack introuvable."));
        List<TontinePack> editions = pack.getCatalogPackId() == null
                ? List.of(pack)
                : packRepository.findByCatalogPackIdOrderByTontineSessionIdDesc(pack.getCatalogPackId());
        List<LifeEvent> history = pack.getCatalogPackId() == null
                ? List.of()
                : catalogPackService.history(pack.getCatalogPackId()).stream()
                        .map(h -> new LifeEvent(h.action(), h.actor(), h.occurredAt(), h.reason()))
                        .toList();
        return new PackLife(pack.getId(), pack.getName(), history, editions.stream()
                .map(p -> new LifeEdition(p.getId(), p.getTontineSessionId(), p.getName(), p.getCatalogPackVersionId(),
                        p.getStatus().name(), p.getEnrolledCount(), p.getQuota()))
                .toList());
    }

    private static long count(List<ControlRow> rows, TontineAcknowledgementStatus status) {
        return rows.stream().filter(r -> r.status() == status).count();
    }
}
