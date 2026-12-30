package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.CommercialCashDayPort;
import com.optimize.elykia.shared.pdf.PdfDocumentIdentity;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Lot 4 (§5.1 & §5.7) : préparation de clôture en lecture seule (7 points de contrôle),
 * clôture automatique paramétrée session par session et agence par agence, prolongation motivée,
 * réouverture motivée réservée ADM, clôture finale ENDED et fiche de clôture PDF.
 */
@Service
@Slf4j
public class TontineSessionClosureService {

    private static final DateTimeFormatter FR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FR_DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final TontineSessionRepository sessionRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineCollectionRepository collectionRepository;
    private final TontineSessionClosureRepository closureRepository;
    private final TontineCollectionCancelRequestRepository cancelRequestRepository;
    private final TontineSyncRejectionRepository syncRejectionRepository;
    private final UserService userService;
    private final TontineSettings settings;

    private CommercialCashDayPort commercialCashDayPort;
    private TemplateEngine templateEngine;
    private PdfHtmlRenderer pdfHtmlRenderer;
    private ObjectMapper objectMapper;
    private Clock clock = Clock.systemDefaultZone();
    private org.springframework.transaction.support.TransactionTemplate perSessionTransaction;

    @Autowired
    public TontineSessionClosureService(
            TontineSessionRepository sessionRepository,
            TontineMemberRepository memberRepository,
            TontineCollectionRepository collectionRepository,
            TontineSessionClosureRepository closureRepository,
            TontineCollectionCancelRequestRepository cancelRequestRepository,
            TontineSyncRejectionRepository syncRejectionRepository,
            UserService userService,
            TontineSettings settings) {
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.collectionRepository = collectionRepository;
        this.closureRepository = closureRepository;
        this.cancelRequestRepository = cancelRequestRepository;
        this.syncRejectionRepository = syncRejectionRepository;
        this.userService = userService;
        this.settings = settings;
    }

    @Autowired(required = false)
    public void setCommercialCashDayPort(CommercialCashDayPort commercialCashDayPort) {
        this.commercialCashDayPort = commercialCashDayPort;
    }

    @Autowired(required = false)
    public void setTemplateEngine(TemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    @Autowired(required = false)
    public void setPdfHtmlRenderer(PdfHtmlRenderer pdfHtmlRenderer) {
        this.pdfHtmlRenderer = pdfHtmlRenderer;
    }

    @Autowired(required = false)
    public void setObjectMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Autowired(required = false)
    public void setTransactionManager(org.springframework.transaction.PlatformTransactionManager transactionManager) {
        if (transactionManager != null) {
            this.perSessionTransaction = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
            this.perSessionTransaction.setPropagationBehavior(
                    org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        }
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional(readOnly = true)
    public SessionClosureCheckReport computeChecks(Long sessionId) {
        TontineSession session = requireSessionScoped(sessionId);
        List<TontineMember> members = memberRepository.findByTontineSessionIdAndState(session.getId(), State.ENABLED);

        BigDecimal totalGross = TontineMoney.ZERO;
        BigDecimal totalShare = TontineMoney.ZERO;
        BigDecimal totalAvailable = TontineMoney.ZERO;
        long unverifiedCarnets = 0;
        long unvalidatedSocietyShare = 0;
        long incoherentBalances = 0;
        long deliveredCount = 0;
        long settledCount = 0;

        boolean shareValidationRequired = session.getSocietyShareAdjustmentMode() == TontineSocietyShareAdjustmentMode.MANDATORY;

        for (TontineMember member : members) {
            BigDecimal gross = TontineMoney.of(member.getTotalContribution());
            BigDecimal share = TontineMoney.of(member.getSocietyShare());
            BigDecimal available = TontineMoney.of(member.getAvailableContribution());
            totalGross = TontineMoney.add(totalGross, gross);
            totalShare = TontineMoney.add(totalShare, share);
            totalAvailable = TontineMoney.add(totalAvailable, available);

            if (!Boolean.TRUE.equals(member.getCarnetVerified())) {
                unverifiedCarnets++;
            }
            if (shareValidationRequired && (member.getSocietyShareStatus() == null
                    || member.getSocietyShareStatus() == TontineSocietyShareStatus.AUTO)) {
                unvalidatedSocietyShare++;
            }
            if (!TontineMoney.equalsExact(gross, TontineMoney.add(available, share))) {
                incoherentBalances++;
            }
            if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED) {
                deliveredCount++;
            } else if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
                settledCount++;
            }
        }

        long unresolvedSyncRejections = syncRejectionRepository.countByTontineSessionIdAndResolvedAtIsNull(session.getId());
        long pendingCancelRequests = cancelRequestRepository.countBySessionIdAndStatus(
                session.getId(), TontineRequestStatus.PENDING);

        long unsettledFinanceDays = 0;
        if (commercialCashDayPort != null && session.getAgencyId() != null) {
            List<LocalDate> receivedDates = collectionRepository.findDistinctReceivedDatesBySession(
                    session.getId(), State.ENABLED);
            for (LocalDate day : receivedDates) {
                unsettledFinanceDays += commercialCashDayPort.unsettled(session.getAgencyId(), day);
            }
        }

        List<ClosureCheckItem> checks = new ArrayList<>();
        checks.add(new ClosureCheckItem(
                "UNSYNCED_COLLECTIONS",
                "Collectes synchronisées",
                unresolvedSyncRejections == 0 ? "OK" : "WARNING",
                false,
                unresolvedSyncRejections == 0
                        ? "Aucune collecte en attente ou rejetée connue sur la session."
                        : unresolvedSyncRejections + " pièce(s) rejetée(s) à corriger et renvoyer par les commerciaux.",
                "/tontine/inbox"));
        checks.add(new ClosureCheckItem(
                "SYNC_REJECTIONS",
                "Journal des synchronisations rejetées",
                unresolvedSyncRejections == 0 ? "OK" : "WARNING",
                false,
                unresolvedSyncRejections == 0
                        ? "Aucun rejet non résolu."
                        : unresolvedSyncRejections + " rejet(s) non encore renvoyé(s) avec succès.",
                "/tontine/inbox"));
        checks.add(new ClosureCheckItem(
                "FINANCE_DAYS_UNSETTLED",
                "Journées de collectes versées",
                unsettledFinanceDays == 0 ? "OK" : "WARNING",
                false,
                unsettledFinanceDays == 0
                        ? "Toutes les journées avec collectes sont versées ou en écart décidé."
                        : unsettledFinanceDays + " journée(s) commerciale(s) encore ouverte(s) en Finance.",
                "/finance/days"));
        checks.add(new ClosureCheckItem(
                "CARNET_VERIFICATION",
                "Carnets contrôlés",
                unverifiedCarnets == 0 ? "OK" : "WARNING",
                false,
                unverifiedCarnets == 0
                        ? "Tous les carnets de la session sont vérifiés."
                        : unverifiedCarnets + " membre(s) sans contrôle de carnet vérifié (avertissement).",
                "/tontine/carnets"));
        checks.add(new ClosureCheckItem(
                "SOCIETY_SHARE_VALIDATED",
                "Part société validée",
                unvalidatedSocietyShare == 0 ? "OK" : "BLOCKING",
                true,
                unvalidatedSocietyShare == 0
                        ? "Part société validée ou mode libre."
                        : unvalidatedSocietyShare + " membre(s) avec part société non validée.",
                "/tontine/society-share"));
        checks.add(new ClosureCheckItem(
                "PENDING_CANCEL_REQUESTS",
                "Demandes d'annulation en attente",
                pendingCancelRequests == 0 ? "OK" : "WARNING",
                false,
                pendingCancelRequests == 0
                        ? "Aucune demande d'annulation en attente chez l'administrateur."
                        : pendingCancelRequests + " demande(s) d'annulation en attente de décision ADM.",
                "/tontine/inbox"));
        checks.add(new ClosureCheckItem(
                "BALANCES_COHERENT",
                "Cohérence des soldes (collectes = disponible + part société)",
                incoherentBalances == 0 ? "OK" : "BLOCKING",
                true,
                incoherentBalances == 0
                        ? "Somme des collectes exactement égale à la somme des soldes disponibles et parts société."
                        : incoherentBalances + " membre(s) présentent un écart de solde.",
                "/tontine/members"));

        int blockingCount = (int) checks.stream().filter(c -> "BLOCKING".equals(c.severity())).count();
        int warningCount = (int) checks.stream().filter(c -> "WARNING".equals(c.severity())).count();

        return new SessionClosureCheckReport(
                session.getId(),
                session.getName(),
                session.getCode(),
                session.getAgencyId(),
                session.getStatus().name(),
                session.getStartDate(),
                session.effectiveEndDate(),
                Boolean.TRUE.equals(session.getAutoCloseEnabled()),
                session.getClosureRule(),
                members.size(),
                deliveredCount,
                settledCount,
                totalGross,
                totalShare,
                totalAvailable,
                blockingCount,
                warningCount,
                checks);
    }

    private org.springframework.context.ApplicationEventPublisher events;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setEvents(org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
    }

    private void publishCollectionClosed(Long sessionId) {
        if (events != null) {
            events.publishEvent(new com.optimize.elykia.tontine.event.TontineCollectionClosedEvent(sessionId));
        }
    }

    @Transactional
    public TontineSessionClosure closeSession(Long sessionId, boolean automatic, String reason) {
        TontineSession session = sessionRepository.lockById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session de tontine introuvable."));
        assertAgencyAccess(session);
        if (session.getStatus() == TontineSessionStatus.ENDED) {
            throw new CustomValidationException("Cette session est déjà soldée.");
        }

        SessionClosureCheckReport report = computeChecks(session.getId());
        if (session.getStatus() == TontineSessionStatus.ACTIVE) {
            session.setStatus(TontineSessionStatus.CLOSED);
            sessionRepository.save(session);
            transitionInProgressMembersToPending(session.getId());
            publishCollectionClosed(session.getId());
        }

        TontineSessionClosure audit = recordAudit(
                session,
                automatic ? TontineSessionClosureAction.AUTO_CLOSE : TontineSessionClosureAction.MANUAL_CLOSE,
                report,
                automatic ? "scheduler" : currentUsername(),
                StringUtils.hasText(reason) ? reason.trim() : (automatic ? "Clôture automatique à la date de fin" : "Clôture manuelle"));

        markEndedIfAllTerminal(session.getId());
        return audit;
    }

    /**
     * Clôture automatique paramétrée, session par session et agence par agence (décision q. 4).
     */
    /**
     * Chaque session est clôturée dans sa propre transaction : l'échec d'une agence ne bloque ni n'annule
     * la clôture des autres ; il est journalisé et la session sera reprise au passage suivant.
     */
    public int closeExpiredSessions() {
        if (!settings.isAutoCloseEnabled()) {
            log.info("Clôture automatique tontine désactivée par paramètre TONTINE_AUTO_CLOSE_ENABLED.");
            return 0;
        }
        LocalDate today = LocalDate.now(clock);
        List<TontineSession> activeSessions = sessionRepository.findByStatus(TontineSessionStatus.ACTIVE);
        int closedCount = 0;
        for (TontineSession session : activeSessions) {
            if (!Boolean.TRUE.equals(session.getAutoCloseEnabled())) {
                continue;
            }
            LocalDate effectiveEnd = session.effectiveEndDate();
            if (effectiveEnd != null && effectiveEnd.isBefore(today)) {
                Long sessionId = session.getId();
                String reason = "Clôture automatique après le " + effectiveEnd;
                try {
                    if (perSessionTransaction != null) {
                        perSessionTransaction.executeWithoutResult(status -> closeSession(sessionId, true, reason));
                    } else {
                        closeSession(sessionId, true, reason);
                    }
                    closedCount++;
                } catch (RuntimeException e) {
                    log.error("Clôture automatique de la session tontine {} (agence {}) en échec : {}",
                            sessionId, session.getAgencyId(), e.getMessage(), e);
                }
            }
        }
        return closedCount;
    }

    @Transactional
    public TontineSession extendSession(Long sessionId, LocalDate newEndDate, String reason) {
        if (newEndDate == null) {
            throw new CustomValidationException("Indiquez la nouvelle date de fin de collecte.");
        }
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour prolonger une session.");
        }
        TontineSession session = sessionRepository.lockById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session de tontine introuvable."));
        assertAgencyAccess(session);
        if (session.getStatus() != TontineSessionStatus.ACTIVE) {
            throw new CustomValidationException("Seule une session ouverte peut être prolongée.");
        }
        LocalDate currentEnd = session.effectiveEndDate();
        if (currentEnd != null && !newEndDate.isAfter(currentEnd)) {
            throw new CustomValidationException(
                    "La nouvelle date de fin (" + newEndDate + ") doit être postérieure à la date actuelle (" + currentEnd + ").");
        }
        String actor = currentUsername();
        session.setExtendedUntil(newEndDate);
        session.setEndDate(newEndDate);
        session.setExtensionReason(reason.trim());
        session.setExtendedBy(actor);
        session.setExtendedAt(LocalDateTime.now(clock));
        TontineSession saved = sessionRepository.save(session);

        SessionClosureCheckReport report = computeChecks(saved.getId());
        recordAudit(saved, TontineSessionClosureAction.EXTEND, report, actor,
                "Prolongation jusqu'au " + newEndDate + " : " + reason.trim());
        return saved;
    }

    /**
     * Réouverture motivée réservée ADM (K14). Si une remise a déjà eu lieu, l'administrateur doit
     * explicitement confirmer ({@code confirmAfterDeliveries = true}) avec un motif tracé.
     */
    @Transactional
    public TontineSession reopenSession(Long sessionId, String reason, boolean confirmAfterDeliveries) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour rouvrir une session.");
        }
        TontineSession session = sessionRepository.lockById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session de tontine introuvable."));
        assertAgencyAccess(session);
        if (session.getStatus() == TontineSessionStatus.ACTIVE) {
            return session;
        }
        long delivered = memberRepository.countByTontineSessionIdAndStateAndDeliveryStatus(
                session.getId(), State.ENABLED, TontineMemberDeliveryStatus.DELIVERED);
        long settled = memberRepository.countByTontineSessionIdAndStateAndDeliveryStatus(
                session.getId(), State.ENABLED, TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY);
        if ((delivered > 0 || settled > 0) && !confirmAfterDeliveries) {
            throw new CustomValidationException(
                    "Réouverture impossible : " + (delivered + settled)
                            + " membre(s) ont déjà été livrés ou soldés. Confirmation explicite administrateur requise.");
        }
        session.setStatus(TontineSessionStatus.ACTIVE);
        TontineSession saved = sessionRepository.save(session);
        SessionClosureCheckReport report = computeChecks(saved.getId());
        recordAudit(saved, TontineSessionClosureAction.REOPEN, report, currentUsername(), reason.trim());
        return saved;
    }

    @Transactional
    public boolean markEndedIfAllTerminal(Long sessionId) {
        TontineSession session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null || session.getStatus() != TontineSessionStatus.CLOSED) {
            return false;
        }
        List<TontineMember> enabledMembers = memberRepository.findByTontineSessionIdAndState(sessionId, State.ENABLED);
        if (enabledMembers.isEmpty()) {
            return false;
        }
        boolean allTerminal = enabledMembers.stream()
                .allMatch(m -> m.getDeliveryStatus() != null && m.getDeliveryStatus().isTerminal());
        if (!allTerminal) {
            return false;
        }
        session.setStatus(TontineSessionStatus.ENDED);
        sessionRepository.save(session);
        SessionClosureCheckReport report = computeChecks(sessionId);
        recordAudit(session, TontineSessionClosureAction.ENDED, report, currentUsername(),
                "Tous les membres sont livrés ou soldés sans livraison.");
        return true;
    }

    @Transactional(readOnly = true)
    public List<TontineSessionClosure> history(Long sessionId) {
        TontineSession session = requireSessionScoped(sessionId);
        return closureRepository.findByTontineSessionIdOrderByPerformedAtDesc(session.getId());
    }

    @Transactional(readOnly = true)
    public byte[] generateClosureSheetPdf(Long sessionId) {
        SessionClosureCheckReport report = computeChecks(sessionId);
        List<TontineSessionClosure> history = closureRepository.findByTontineSessionIdOrderByPerformedAtDesc(sessionId);
        if (templateEngine == null || pdfHtmlRenderer == null) {
            throw new IllegalStateException("Moteur PDF indisponible.");
        }
        Context context = new Context();
        String title = "Fiche de clôture — " + report.sessionName();
        PdfDocumentIdentity.applyTo(context, title);
        context.setVariable("report", report);
        context.setVariable("history", history);
        context.setVariable("generatedAt", FR_DATE_TIME.format(LocalDateTime.now(clock)));
        context.setVariable("startDateLabel", report.startDate() != null ? FR_DATE.format(report.startDate()) : "—");
        context.setVariable("endDateLabel", report.effectiveEndDate() != null ? FR_DATE.format(report.effectiveEndDate()) : "—");
        context.setVariable("totalSavingsFormatted", TontineMoney.formatFcfa(report.totalSavings()) + " FCFA");
        context.setVariable("totalSocietyShareFormatted", TontineMoney.formatFcfa(report.totalSocietyShare()) + " FCFA");
        context.setVariable("totalAvailableFormatted", TontineMoney.formatFcfa(report.totalAvailable()) + " FCFA");
        String html = templateEngine.process("tontine-session-closure-sheet", context);
        return pdfHtmlRenderer.htmlToPdf(html, PdfDocumentIdentity.footerLabel(title));
    }

    private void transitionInProgressMembersToPending(Long sessionId) {
        Pageable pageable = PageRequest.of(0, 100);
        Page<TontineMember> page;
        do {
            page = memberRepository.findByTontineSessionIdAndState(sessionId, State.ENABLED, pageable);
            List<TontineMember> updated = new ArrayList<>();
            for (TontineMember member : page.getContent()) {
                if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.SESSION_INPROGRESS) {
                    member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
                    updated.add(member);
                }
            }
            if (!updated.isEmpty()) {
                memberRepository.saveAll(updated);
            }
            pageable = page.nextPageable();
        } while (page.hasNext());
    }

    private TontineSessionClosure recordAudit(
            TontineSession session,
            TontineSessionClosureAction action,
            SessionClosureCheckReport report,
            String performedBy,
            String reason) {
        TontineSessionClosure closure = new TontineSessionClosure();
        closure.setTontineSessionId(session.getId());
        closure.setAgencyId(session.getAgencyId());
        closure.setActionType(action);
        closure.setChecksJson(serializeChecks(report.checks()));
        closure.setBlockingCount(report.blockingCount());
        closure.setWarningCount(report.warningCount());
        closure.setResultStatus(session.getStatus().name());
        closure.setPerformedBy(performedBy);
        closure.setPerformedAt(LocalDateTime.now(clock));
        closure.setReason(reason);
        closure.setTotalMembers(report.totalMembers());
        closure.setTotalSavings(report.totalSavings());
        closure.setTotalSocietyShare(report.totalSocietyShare());
        closure.setTotalAvailable(report.totalAvailable());
        return closureRepository.save(closure);
    }

    private String serializeChecks(List<ClosureCheckItem> checks) {
        if (objectMapper == null) {
            return String.valueOf(checks);
        }
        try {
            return objectMapper.writeValueAsString(checks);
        } catch (Exception ignored) {
            return String.valueOf(checks);
        }
    }

    private TontineSession requireSessionScoped(Long sessionId) {
        TontineSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session de tontine introuvable."));
        assertAgencyAccess(session);
        return session;
    }

    private void assertAgencyAccess(TontineSession session) {
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (currentAgency != null && session.getAgencyId() != null && !currentAgency.equals(session.getAgencyId())) {
            throw new CustomValidationException("Cette session n'appartient pas à votre agence.");
        }
    }

    private String currentUsername() {
        try {
            User user = userService != null ? userService.getCurrentUser() : null;
            return user != null && StringUtils.hasText(user.getUsername()) ? user.getUsername() : "system";
        } catch (RuntimeException noSecurityContext) {
            // Job de nuit : pas d'utilisateur authentifié.
            return "system";
        }
    }

    public record ClosureCheckItem(
            String code,
            String label,
            String severity,
            boolean blocking,
            String detail,
            String actionRoute) {
    }

    public record SessionClosureCheckReport(
            Long sessionId,
            String sessionName,
            String sessionCode,
            Long agencyId,
            String status,
            LocalDate startDate,
            LocalDate effectiveEndDate,
            boolean autoCloseEnabled,
            String closureRule,
            int totalMembers,
            long deliveredCount,
            long settledCount,
            BigDecimal totalSavings,
            BigDecimal totalSocietyShare,
            BigDecimal totalAvailable,
            int blockingCount,
            int warningCount,
            List<ClosureCheckItem> checks) {
    }
}
