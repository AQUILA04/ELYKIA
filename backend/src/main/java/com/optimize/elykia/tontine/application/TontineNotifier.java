package com.optimize.elykia.tontine.application;

import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.elykia.notification.api.AppNotificationType;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontinePack;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Notifications internes des packs et de la prise en charge (RG-81). */
@Component
@RequiredArgsConstructor
public class TontineNotifier {

    private static final String ENROLMENTS = "/tontine/packs/control";
    private static final String PACKS = "/tontine/packs";
    private static final String APPROVALS = "/tontine/packs/approvals";

    private final AppNotificationFacade notifications;

    public void awaitingTakeCharge(TontineMember member) {
        enrolment(member, "AWAITING", "Inscription à prendre en charge", clientName(member));
    }

    public void autoAcknowledged(TontineMember member) {
        enrolment(member, "AUTO", "Inscription prise en charge automatiquement", clientName(member));
    }

    public void lateEnrolment(TontineMember member) {
        enrolment(member, "LATE", "Inscription après clôture", clientName(member));
    }

    public void refused(TontineMember member, String reason) {
        enrolment(member, "REJECTED", "Inscription refusée par le commercial", clientName(member) + " · " + reason);
    }

    public void overdue(TontineMember member, int delayDays) {
        enrolment(member, "OVERDUE", "Prise en charge en retard",
                clientName(member) + " · en attente depuis plus de " + delayDays + " jour(s)");
    }

    public void enrolmentSettled(Long memberId) {
        notifications.cancelUnresolvedByTypeAndEntityIds(AppNotificationType.TONTINE_ENROLMENT, List.of(memberId));
    }

    public void offerPublished(TontinePack pack) {
        pack(pack.getId(), "PUBLISHED", "Offre de pack publiée", pack.getName(), PACKS);
    }

    public void quotaLevel(TontinePack pack) {
        Integer quota = pack.getQuota();
        if (quota == null || quota <= 0) {
            return;
        }
        int percent = pack.getEnrolledCount() * 100 / quota;
        if (percent >= 90) {
            boolean full = percent >= 100;
            pack(pack.getId(), full ? "QUOTA_100" : "QUOTA_90", full ? "Quota de pack atteint" : "Quota de pack à 90 %",
                    pack.getName() + " · " + pack.getEnrolledCount() + "/" + quota, PACKS);
        }
    }

    public void adhesionRequestWithPack(Long requestId, String clientName) {
        pack(requestId, "ADHESION", "Demande d'adhésion avec pack", clientName, "/tontine/inbox");
    }

    public void adhesionRequestDecided(Long requestId) {
        notifications.resolveTontine(AppNotificationType.TONTINE_PACK, requestId, "ADHESION");
    }

    public void packChangeToDecide(Long historyId) {
        pack(historyId, "CHANGE", "Changement de pack à valider", "Une demande de changement attend votre décision.",
                APPROVALS);
    }

    public void substitutionRequested(Long substitutionId) {
        pack(substitutionId, "SUBSTITUTION", "Substitution d'article à valider",
                "Une substitution attend votre décision.", APPROVALS);
    }

    public void weeklyDigest(Long sessionId, String week, long behind, long uncoveredArticles) {
        pack(sessionId, "DIGEST-" + week, "Synthèse hebdomadaire des packs",
                behind + " membre(s) en retard · " + uncoveredArticles + " article(s) à acheter",
                "/tontine/packs/dashboard");
    }

    private void pack(Long entityId, String key, String title, String message, String link) {
        notifications.notifyTontine(AppNotificationType.TONTINE_PACK, entityId, key, title, message, link, null);
    }

    private void enrolment(TontineMember member, String key, String title, String message) {
        notifications.notifyTontine(AppNotificationType.TONTINE_ENROLMENT, member.getId(), key, title, message,
                ENROLMENTS, member.getClient() != null ? member.getClient().getTontineCollector() : null);
    }

    private static String clientName(TontineMember member) {
        return member.getClient() != null ? member.getClient().getFullName() : "Client";
    }
}
