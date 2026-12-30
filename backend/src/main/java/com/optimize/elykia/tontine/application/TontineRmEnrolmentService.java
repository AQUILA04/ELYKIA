package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.application.ClientCollectorAssignmentService;
import com.optimize.elykia.client.dto.BulkAssignCollectorsDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.RmEnrolmentDtos;
import com.optimize.elykia.tontine.web.dto.TontineMemberRespDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Inscription par le chef de recouvrement et prise en charge par le commercial (V2-R1, RG-33 à RG-46).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class TontineRmEnrolmentService {

    private final TontineService tontineService;
    private final TontineMemberFieldControlService fieldControlService;
    private final TontineMemberRepository memberRepository;
    private final TontineSessionRepository sessionRepository;
    private final ClientCollectorAssignmentService collectorAssignmentService;
    private final UserService userService;
    private final TontinePackOrderGenerationService orderGenerationService;
    private final Clock clock;

    private TontineNotifier notifier;

    @org.springframework.beans.factory.annotation.Autowired
    public void setNotifier(TontineNotifier notifier) {
        this.notifier = notifier;
    }

    public TontineMemberRespDto enrol(RmEnrolmentDtos.EnrolRequest request) {
        var replay = tontineService.findOwnEnrolment(request.member());
        if (replay.isPresent()) {
            return replay.get();
        }
        TontineSession session = request.member().getSessionId() == null ? null
                : sessionRepository.findById(request.member().getSessionId())
                        .orElseThrow(() -> new ResourceNotFoundException("Session non trouvée"));
        boolean closed = session != null && session.getStatus() == TontineSessionStatus.CLOSED;
        if (closed && request.fieldControl() == null) {
            throw new CustomValidationException(
                    "La collecte est clôturée : le contrôle de carnet est obligatoire pour inscrire ce membre.");
        }
        request.member().setLateEnrolmentControlled(closed);
        TontineMemberRespDto member = tontineService.registerMember(request.member());
        if (request.fieldControl() != null) {
            fieldControlService.create(member.id(), request.fieldControl());
        }
        if (closed) {
            // Sans effet tant que l'inscription attend sa prise en charge.
            orderGenerationService.generateForLateMember(member.id());
        }
        return member;
    }

    @Transactional(readOnly = true)
    public List<RmEnrolmentDtos.EnrolmentView> list(TontineAcknowledgementStatus status) {
        User user = userService.getCurrentUser();
        boolean ownOnly = CollectorAudienceSecurity.isPromoterOnly(user);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        List<TontineAcknowledgementStatus> statuses = status != null
                ? List.of(status)
                : List.of(TontineAcknowledgementStatus.PENDING, TontineAcknowledgementStatus.REJECTED);
        return memberRepository.findByAcknowledgementStatusInAndStateOrderByRegistrationDateAsc(statuses, State.ENABLED)
                .stream()
                .filter(m -> agencyId == null || agencyId.equals(m.getTontineSession().getAgencyId()))
                .filter(m -> !ownOnly || CollectorAudienceSecurity.matchesTontineCollector(user, collectorOf(m)))
                .map(this::toView)
                .toList();
    }

    public RmEnrolmentDtos.EnrolmentView takeCharge(Long memberId) {
        TontineMember member = requireMember(memberId);
        User user = requireOwnerOrManager(member);
        if (member.getAcknowledgementStatus() != TontineAcknowledgementStatus.PENDING
                && !(member.getAcknowledgementStatus() == TontineAcknowledgementStatus.REJECTED
                && TontineEnrolmentActors.isManager(user))) {
            throw new CustomValidationException("Cette inscription n'attend pas de prise en charge.");
        }
        member.setAcknowledgementStatus(TontineAcknowledgementStatus.ACKNOWLEDGED);
        member.setAcknowledgedBy(user.getUsername());
        member.setAcknowledgedAt(LocalDateTime.now(clock));
        member.setRejectedReason(null);
        TontineMember saved = memberRepository.save(member);
        if (notifier != null) {
            notifier.enrolmentSettled(memberId);
        }
        orderGenerationService.generateForLateMember(memberId);
        return toView(saved);
    }

    public RmEnrolmentDtos.EnrolmentView reject(Long memberId, String reason) {
        TontineMember member = requireMember(memberId);
        requireOwnerOrManager(member);
        if (member.getAcknowledgementStatus() != TontineAcknowledgementStatus.PENDING) {
            throw new CustomValidationException("Cette inscription n'attend pas de prise en charge.");
        }
        member.setAcknowledgementStatus(TontineAcknowledgementStatus.REJECTED);
        member.setRejectedReason(reason.trim());
        TontineMember saved = memberRepository.save(member);
        if (notifier != null) {
            notifier.enrolmentSettled(memberId);
            notifier.refused(saved, reason.trim());
        }
        return toView(saved);
    }

    /** RG-40 : le gestionnaire réattribue ; le nouveau commercial doit à son tour prendre en charge. */
    public RmEnrolmentDtos.EnrolmentView reassign(Long memberId, String commercialUsername) {
        TontineMember member = requireMember(memberId);
        User user = requireManager();
        if (!member.awaitsTakeCharge()) {
            throw new CustomValidationException("Cette inscription n'attend pas de prise en charge.");
        }
        BulkAssignCollectorsDto assignment = new BulkAssignCollectorsDto();
        assignment.setClientIds(List.of(member.getClient().getId()));
        assignment.setTontineCollector(commercialUsername.trim());
        collectorAssignmentService.bulkAssignCollectors(assignment);
        member.setReassignedBy(user.getUsername());
        member.setRejectedReason(null);
        member.setAcknowledgementStatus(TontineAcknowledgementStatus.PENDING);
        TontineMember saved = memberRepository.save(member);
        if (notifier != null) {
            notifier.enrolmentSettled(memberId);
            notifier.awaitingTakeCharge(saved);
        }
        return toView(saved);
    }

    /** RG-40 : annulation d'une inscription non prise en charge et sans cotisation. */
    public void cancel(Long memberId) {
        TontineMember member = requireMember(memberId);
        requireManager();
        if (!member.awaitsTakeCharge()) {
            throw new CustomValidationException("Seule une inscription non prise en charge s'annule ici.");
        }
        if (member.getTotalContribution() != null && member.getTotalContribution().signum() > 0) {
            throw new CustomValidationException(
                    "Des cotisations sont enregistrées : annulez-les ou réattribuez l'inscription.");
        }
        member.setState(State.DELETED);
        memberRepository.save(member);
        if (notifier != null) {
            notifier.enrolmentSettled(memberId);
        }
    }

    private TontineMember requireMember(Long memberId) {
        TontineMember member = memberRepository.findByIdForUpdate(memberId)
                .filter(m -> m.getState() == State.ENABLED)
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine introuvable."));
        Long agencyId = AgencyContext.getCurrentAgencyId();
        Long memberAgency = member.getTontineSession().getAgencyId();
        if (agencyId != null && (memberAgency == null || !agencyId.equals(memberAgency))) {
            throw new CustomValidationException("Ce membre n'appartient pas à votre agence.");
        }
        return member;
    }

    private User requireOwnerOrManager(TontineMember member) {
        User user = userService.getCurrentUser();
        if (TontineEnrolmentActors.isManager(user)
                || (CollectorAudienceSecurity.isPromoterOnly(user)
                && CollectorAudienceSecurity.matchesTontineCollector(user, collectorOf(member)))) {
            return user;
        }
        throw new CustomValidationException("Seul le commercial du client, ou le gestionnaire, peut traiter cette inscription.");
    }

    private User requireManager() {
        User user = userService.getCurrentUser();
        if (!TontineEnrolmentActors.isManager(user)) {
            throw new CustomValidationException("Action réservée au gestionnaire.");
        }
        return user;
    }

    private static String collectorOf(TontineMember member) {
        return member.getClient() != null ? member.getClient().getTontineCollector() : null;
    }

    private RmEnrolmentDtos.EnrolmentView toView(TontineMember m) {
        Client client = m.getClient();
        return new RmEnrolmentDtos.EnrolmentView(
                m.getId(),
                m.getTontineSession().getId(),
                m.getTontineSession().getName(),
                client != null ? client.getId() : null,
                client != null ? client.getFullName() : null,
                collectorOf(m),
                m.getEnrolledBy(),
                m.getEnrolmentOrigin(),
                Boolean.TRUE.equals(m.getLateEnrolment()),
                m.getAcknowledgementStatus(),
                m.getAcknowledgedBy(),
                m.getAcknowledgedAt(),
                m.getRejectedReason(),
                m.getRegistrationDate(),
                m.getAmount() != null ? m.getAmount().doubleValue() : null);
    }
}
