package com.optimize.elykia.tontine.application;

import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictOutcome;
import com.optimize.elykia.tontine.domain.TontineRequestStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionCancelRequestRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryConflictRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMembershipRequestRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSyncRejectionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Points d'attention et compteurs du module Tontine pour la navigation 3 colonnes.
 */
@Component
public class TontineNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    private static final String[] CONFLICT_PERMISSIONS = {"ROLE_ADMIN", "ROLE_DEL_TONTINE"};
    private static final String[] INBOX_PERMISSIONS = {
            "ROLE_ADMIN", "ROLE_CONSULT_TONTINE", "ROLE_EDIT_TONTINE", "ROLE_TONTINE_COLLECTION_CANCEL"
    };

    private final TontineDeliveryConflictRepository conflictRepository;
    private TontineCollectionCancelRequestRepository cancelRequestRepository;
    private TontineMembershipRequestRepository membershipRequestRepository;
    private TontineSyncRejectionRepository syncRejectionRepository;

    @Autowired
    public TontineNavigationProvider(TontineDeliveryConflictRepository conflictRepository) {
        this.conflictRepository = conflictRepository;
    }

    @Autowired(required = false)
    public void setCancelRequestRepository(TontineCollectionCancelRequestRepository cancelRequestRepository) {
        this.cancelRequestRepository = cancelRequestRepository;
    }

    @Autowired(required = false)
    public void setMembershipRequestRepository(TontineMembershipRequestRepository membershipRequestRepository) {
        this.membershipRequestRepository = membershipRequestRepository;
    }

    @Autowired(required = false)
    public void setSyncRejectionRepository(TontineSyncRejectionRepository syncRejectionRepository) {
        this.syncRejectionRepository = syncRejectionRepository;
    }

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (canSeeConflicts(context)) {
            long rejected = conflictRepository.countByOutcomeAndFirstSeenAtGreaterThanEqual(
                    TontineDeliveryConflictOutcome.REJECTED, monthStart());
            if (rejected > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "tontine-conflicts", "tontine", NavigationContracts.AttentionSeverity.LATE.code(),
                        "Livraisons tontine rejetées en doublon",
                        rejected + " livraison(s) rejetée(s) ce mois-ci, à vérifier avec les commerciaux.",
                        rejected, "/tontine/inbox", "Examiner"));
            }
        }
        if (context.hasAnyAuthority(INBOX_PERMISSIONS)) {
            long pendingCancels = countPendingCancels(context);
            if (pendingCancels > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "tontine-cancel-requests", "tontine", NavigationContracts.AttentionSeverity.WARN.code(),
                        "Demandes d'annulation de collecte en attente",
                        pendingCancels + " demande(s) en attente de décision administrateur.",
                        pendingCancels, "/tontine/inbox", "Consulter"));
            }
            long pendingMemberships = countPendingMemberships(context);
            if (pendingMemberships > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "tontine-membership-requests", "tontine", NavigationContracts.AttentionSeverity.INFO.code(),
                        "Demandes d'adhésion espace client",
                        pendingMemberships + " demande(s) d'adhésion à valider.",
                        pendingMemberships, "/tontine/inbox", "Traiter"));
            }
            long unresolvedRejections = countUnresolvedRejections(context);
            if (unresolvedRejections > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "tontine-sync-rejections", "tontine", NavigationContracts.AttentionSeverity.LATE.code(),
                        "Synchronisations tontine rejetées",
                        unresolvedRejections + " pièce(s) rejetée(s) non encore renvoyée(s) par les commerciaux.",
                        unresolvedRejections, "/tontine/inbox", "Voir le journal"));
            }
        }
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (canSeeConflicts(context)) {
            long conflicts = conflictRepository.countByFirstSeenAtGreaterThanEqual(monthStart());
            if (conflicts > 0) {
                badges.put("tontine.doublons", conflicts);
            }
        }
        if (context.hasAnyAuthority(INBOX_PERMISSIONS)) {
            long inboxCount = countPendingCancels(context)
                    + countPendingMemberships(context)
                    + countUnresolvedRejections(context);
            if (inboxCount > 0) {
                badges.put("tontine.inbox", inboxCount);
            }
        }
        return badges;
    }

    private long countPendingCancels(NavigationContracts.NavigationUserContext context) {
        if (cancelRequestRepository == null) {
            return 0;
        }
        return context.agencyId() != null
                ? cancelRequestRepository.countByAgencyIdAndStatus(context.agencyId(), TontineRequestStatus.PENDING)
                : cancelRequestRepository.countByStatus(TontineRequestStatus.PENDING);
    }

    private long countPendingMemberships(NavigationContracts.NavigationUserContext context) {
        if (membershipRequestRepository == null) {
            return 0;
        }
        return context.agencyId() != null
                ? membershipRequestRepository.countByAgencyIdAndStatus(context.agencyId(), TontineRequestStatus.PENDING)
                : membershipRequestRepository.countByStatus(TontineRequestStatus.PENDING);
    }

    private long countUnresolvedRejections(NavigationContracts.NavigationUserContext context) {
        if (syncRejectionRepository == null) {
            return 0;
        }
        return context.agencyId() != null
                ? syncRejectionRepository.countByAgencyIdAndResolvedAtIsNull(context.agencyId())
                : syncRejectionRepository.countByResolvedAtIsNull();
    }

    private static boolean canSeeConflicts(NavigationContracts.NavigationUserContext context) {
        return !context.isAgencyScoped() && context.hasAnyAuthority(CONFLICT_PERMISSIONS);
    }

    private static LocalDateTime monthStart() {
        return DashboardPeriod.MONTH.startDateTime(ModuleDashboardBuilder.today());
    }
}
