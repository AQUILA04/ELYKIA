package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockPositionView;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Lot 6 (§7) : tableau de bord de pilotage Tontine par agence et par session.
 * Calcule l'engagement envers les clients (épargne détenue), la part société acquise,
 * la couverture marchandise et stock, le taux de collecte, les membres dormants,
 * les rejets de synchro, les annulations en attente, les carnets, le pipeline commandes/remises
 * et le chiffre d'affaires marchandises tontine.
 */
@Service
public class TontineDashboardV2Service {

    private final TontineSessionRepository sessionRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineCollectionRepository collectionRepository;
    private final TontineDeliveryRepository deliveryRepository;
    private final TontineSyncRejectionRepository syncRejectionRepository;
    private final TontineCollectionCancelRequestRepository cancelRequestRepository;
    private final TontineMembershipRequestRepository membershipRequestRepository;
    private final TontineMemberSettlementRepository settlementRepository;
    private final TontineSettings settings;
    private CommercialStockFacade commercialStockFacade;
    private Clock clock = Clock.systemDefaultZone();

    @Autowired
    public TontineDashboardV2Service(
            TontineSessionRepository sessionRepository,
            TontineMemberRepository memberRepository,
            TontineCollectionRepository collectionRepository,
            TontineDeliveryRepository deliveryRepository,
            TontineSyncRejectionRepository syncRejectionRepository,
            TontineCollectionCancelRequestRepository cancelRequestRepository,
            TontineMembershipRequestRepository membershipRequestRepository,
            TontineMemberSettlementRepository settlementRepository,
            TontineSettings settings) {
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.collectionRepository = collectionRepository;
        this.deliveryRepository = deliveryRepository;
        this.syncRejectionRepository = syncRejectionRepository;
        this.cancelRequestRepository = cancelRequestRepository;
        this.membershipRequestRepository = membershipRequestRepository;
        this.settlementRepository = settlementRepository;
        this.settings = settings;
    }

    @Autowired(required = false)
    public void setCommercialStockFacade(CommercialStockFacade commercialStockFacade) {
        this.commercialStockFacade = commercialStockFacade;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional(readOnly = true)
    public TontineDashboardView getDashboard(Long sessionId, String periodParam) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        DashboardPeriod period = DashboardPeriod.parse(periodParam);
        LocalDate today = LocalDate.now(clock);
        LocalDateTime periodStart = period.startDateTime(today);
        int dormantThreshold = settings.dormantDays();

        List<TontineSession> agencySessions = agencyId != null
                ? sessionRepository.findAll().stream()
                        .filter(s -> agencyId.equals(s.getAgencyId()))
                        .toList()
                : sessionRepository.findAll();

        TontineSession focusedSession = resolveFocusedSession(agencySessions, sessionId);
        List<TontineMember> members = focusedSession != null
                ? memberRepository.findByTontineSessionIdAndState(focusedSession.getId(), State.ENABLED)
                : List.of();

        BigDecimal heldSavings = TontineMoney.ZERO;
        BigDecimal acquiredSocietyShare = TontineMoney.ZERO;
        BigDecimal totalGrossSavings = TontineMoney.ZERO;
        BigDecimal expectedCollections = TontineMoney.ZERO;
        BigDecimal validatedOrdersAmount = TontineMoney.ZERO;
        BigDecimal deliveredMerchandiseRevenue = TontineMoney.ZERO;
        BigDecimal totalReliquat = TontineMoney.ZERO;

        long activeMembers = 0;
        long carnetVerifiedCount = 0;
        long ordersToPlace = 0;
        long ordersAwaitingValidation = 0;
        long ordersValidated = 0;
        long ordersReady = 0;
        long ordersDelivered = 0;
        long settledNoDelivery = 0;
        long societyShareUnvalidated = 0;

        Map<Long, LocalDate> lastCotisationByMember = new HashMap<>();
        if (focusedSession != null) {
            for (Object[] row : collectionRepository.findLastCotisationDateByMemberForSession(
                    focusedSession.getId(), State.ENABLED)) {
                if (row[0] instanceof Number idNum && row[1] instanceof LocalDate dt) {
                    lastCotisationByMember.put(idNum.longValue(), dt);
                }
            }
        }

        long dormantMembersCount = 0;
        LocalDate dormantCutoff = today.minusDays(dormantThreshold);
        Set<String> commercialsInSession = new HashSet<>();

        for (TontineMember member : members) {
            BigDecimal gross = TontineMoney.of(member.getTotalContribution());
            BigDecimal share = TontineMoney.of(member.getSocietyShare());
            BigDecimal available = TontineMoney.of(member.getAvailableContribution());

            totalGrossSavings = TontineMoney.add(totalGrossSavings, gross);
            acquiredSocietyShare = TontineMoney.add(acquiredSocietyShare, share);

            TontineMemberDeliveryStatus st = member.getDeliveryStatus();
            if (st != null && !st.isTerminal()) {
                heldSavings = TontineMoney.add(heldSavings, available);
                activeMembers++;
            }

            if (Boolean.TRUE.equals(member.getCarnetVerified())) {
                carnetVerifiedCount++;
            }
            if (member.getSocietyShareStatus() == null || member.getSocietyShareStatus() == TontineSocietyShareStatus.AUTO) {
                societyShareUnvalidated++;
            }

            if (member.getClient() != null && member.getClient().getTontineCollector() != null) {
                commercialsInSession.add(member.getClient().getTontineCollector());
            } else if (member.getClient() != null && member.getClient().getCollector() != null) {
                commercialsInSession.add(member.getClient().getCollector());
            }

            // Attendu cumulé (mise × jours écoulés depuis inscription jusqu'à aujourd'hui ou fin de session)
            if (TontineMoney.isPositive(member.getAmount()) && member.getRegistrationDate() != null) {
                LocalDate regDate = member.getRegistrationDate().toLocalDate();
                LocalDate endCap = focusedSession != null && focusedSession.effectiveEndDate() != null
                        && focusedSession.effectiveEndDate().isBefore(today)
                        ? focusedSession.effectiveEndDate()
                        : today;
                if (!regDate.isAfter(endCap)) {
                    long days = ChronoUnit.DAYS.between(regDate, endCap) + 1;
                    expectedCollections = TontineMoney.add(expectedCollections,
                            TontineMoney.multiply(TontineMoney.of(member.getAmount()), (int) Math.min(days, 365)));
                }
            }

            if (st == TontineMemberDeliveryStatus.SESSION_INPROGRESS) {
                LocalDate lastDate = lastCotisationByMember.get(member.getId());
                LocalDate refDate = lastDate != null
                        ? lastDate
                        : (member.getRegistrationDate() != null ? member.getRegistrationDate().toLocalDate() : today);
                if (refDate.isBefore(dormantCutoff)) {
                    dormantMembersCount++;
                }
            }

            TontineDelivery delivery = member.getDelivery();
            if (st == TontineMemberDeliveryStatus.PENDING) {
                ordersToPlace++;
            } else if (st == TontineMemberDeliveryStatus.ORDER_AWAITING) {
                ordersAwaitingValidation++;
            } else if (st == TontineMemberDeliveryStatus.VALIDATED) {
                ordersValidated++;
                if (delivery != null) {
                    validatedOrdersAmount = TontineMoney.add(validatedOrdersAmount, TontineMoney.of(delivery.getTotalAmount()));
                }
            } else if (st == TontineMemberDeliveryStatus.READY) {
                ordersReady++;
                if (delivery != null) {
                    validatedOrdersAmount = TontineMoney.add(validatedOrdersAmount, TontineMoney.of(delivery.getTotalAmount()));
                }
            } else if (st == TontineMemberDeliveryStatus.DELIVERED) {
                ordersDelivered++;
                if (delivery != null) {
                    deliveredMerchandiseRevenue = TontineMoney.add(deliveredMerchandiseRevenue,
                            TontineMoney.of(delivery.getTotalAmount()));
                    totalReliquat = TontineMoney.add(totalReliquat, TontineMoney.of(delivery.getRemainingBalance()));
                }
            } else if (st == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
                settledNoDelivery++;
            }
        }

        // Stock tontine continu disponible (valorisé au prix de vente courant)
        BigDecimal continuousTontineStockValue = TontineMoney.ZERO;
        if (commercialStockFacade != null) {
            for (String commercial : commercialsInSession) {
                List<CommercialStockPositionView> positions = commercialStockFacade.getPositions(
                        commercial, StockActivityType.TONTINE, true);
                for (CommercialStockPositionView pos : positions) {
                    BigDecimal unitSale = pos.currentSaleUnitPrice() != null
                            ? TontineMoney.of(pos.currentSaleUnitPrice())
                            : TontineMoney.of(pos.weightedAvgPurchaseCost());
                    BigDecimal positionVal = TontineMoney.of(unitSale.multiply(BigDecimal.valueOf(pos.quantityOnHand())));
                    continuousTontineStockValue = TontineMoney.add(continuousTontineStockValue, positionVal);
                }
            }
        }

        BigDecimal merchandiseCoverageRate = ratePercent(validatedOrdersAmount, heldSavings);
        BigDecimal stockCoverageRate = ratePercent(continuousTontineStockValue, validatedOrdersAmount);
        BigDecimal collectionRate = ratePercent(totalGrossSavings, expectedCollections);
        BigDecimal carnetCoverageRate = members.isEmpty()
                ? TontineMoney.ZERO
                : BigDecimal.valueOf(carnetVerifiedCount * 100.0 / members.size()).setScale(1, RoundingMode.HALF_UP);

        long unresolvedRejections = agencyId != null
                ? syncRejectionRepository.countByAgencyIdAndResolvedAtIsNull(agencyId)
                : syncRejectionRepository.countByResolvedAtIsNull();
        long pendingCancelRequests = agencyId != null
                ? cancelRequestRepository.countByAgencyIdAndStatus(agencyId, TontineRequestStatus.PENDING)
                : cancelRequestRepository.countByStatus(TontineRequestStatus.PENDING);
        long pendingMembershipRequests = agencyId != null
                ? membershipRequestRepository.countByAgencyIdAndStatus(agencyId, TontineRequestStatus.PENDING)
                : membershipRequestRepository.countByStatus(TontineRequestStatus.PENDING);

        Double periodColRaw = collectionRepository.sumAmountByDateRange(periodStart, today.atTime(23, 59, 59));
        BigDecimal periodCollectionsAmount = TontineMoney.of(periodColRaw);

        List<DashboardAttentionItem> attentions = new ArrayList<>();
        if (focusedSession != null && focusedSession.getStatus() == TontineSessionStatus.ACTIVE
                && focusedSession.effectiveEndDate() != null
                && !focusedSession.effectiveEndDate().isAfter(today.plusDays(7))) {
            boolean overdue = focusedSession.effectiveEndDate().isBefore(today);
            attentions.add(new DashboardAttentionItem(
                    "session-closure",
                    overdue ? "LATE" : "WARN",
                    overdue ? "Date de fin de collecte dépassée" : "Clôture de session dans moins de 7 jours",
                    "Session « " + focusedSession.getName() + " » — fin prévue le " + focusedSession.effectiveEndDate() + ".",
                    1L,
                    "/tontine/closure",
                    "Préparer la clôture"));
        }
        if (pendingCancelRequests > 0) {
            attentions.add(new DashboardAttentionItem(
                    "cancel-requests",
                    "WARN",
                    "Demandes d'annulation de collecte en attente",
                    pendingCancelRequests + " demande(s) en attente de décision administrateur.",
                    pendingCancelRequests,
                    "/tontine/inbox",
                    "Consulter"));
        }
        if (pendingMembershipRequests > 0) {
            attentions.add(new DashboardAttentionItem(
                    "membership-requests",
                    "INFO",
                    "Demandes d'adhésion de l'espace client",
                    pendingMembershipRequests + " demande(s) d'adhésion à valider et attribuer.",
                    pendingMembershipRequests,
                    "/tontine/inbox",
                    "Traiter"));
        }
        if (unresolvedRejections > 0) {
            attentions.add(new DashboardAttentionItem(
                    "sync-rejections",
                    "LATE",
                    "Synchronisations rejetées non corrigées",
                    unresolvedRejections + " pièce(s) rejetée(s) à corriger et renvoyer par les commerciaux.",
                    unresolvedRejections,
                    "/tontine/inbox",
                    "Voir le journal"));
        }
        if (ordersAwaitingValidation > 0) {
            attentions.add(new DashboardAttentionItem(
                    "orders-awaiting",
                    "WARN",
                    "Commandes en attente de validation",
                    ordersAwaitingValidation + " commande(s) tontine à valider.",
                    ordersAwaitingValidation,
                    "/tontine/orders",
                    "Valider"));
        }
        if (dormantMembersCount > 0) {
            attentions.add(new DashboardAttentionItem(
                    "dormant-members",
                    "WARN",
                    "Membres dormants (> " + dormantThreshold + " j sans cotisation)",
                    dormantMembersCount + " membre(s) actif(s) sans cotisation récente.",
                    dormantMembersCount,
                    "/tontine/members?dormant=true",
                    "Relancer"));
        }

        return new TontineDashboardView(
                agencyId,
                period.name(),
                focusedSession != null ? focusedSession.getId() : null,
                focusedSession != null ? focusedSession.getName() : null,
                focusedSession != null ? focusedSession.getStatus().name() : null,
                focusedSession != null ? focusedSession.effectiveEndDate() : null,
                agencySessions.stream().filter(s -> s.getStatus() == TontineSessionStatus.ACTIVE).count(),
                members.size(),
                activeMembers,
                heldSavings,
                acquiredSocietyShare,
                totalGrossSavings,
                validatedOrdersAmount,
                continuousTontineStockValue,
                merchandiseCoverageRate,
                stockCoverageRate,
                periodCollectionsAmount,
                collectionRate,
                dormantMembersCount,
                dormantThreshold,
                unresolvedRejections,
                pendingCancelRequests,
                pendingMembershipRequests,
                carnetVerifiedCount,
                carnetCoverageRate,
                societyShareUnvalidated,
                ordersToPlace,
                ordersAwaitingValidation,
                ordersValidated,
                ordersReady,
                ordersDelivered,
                settledNoDelivery,
                totalReliquat,
                deliveredMerchandiseRevenue,
                attentions);
    }

    private TontineSession resolveFocusedSession(List<TontineSession> sessions, Long sessionId) {
        if (sessionId != null) {
            return sessions.stream().filter(s -> sessionId.equals(s.getId())).findFirst().orElse(null);
        }
        return sessions.stream()
                .filter(s -> s.getStatus() == TontineSessionStatus.ACTIVE || s.getStatus() == TontineSessionStatus.CLOSED)
                .sorted(Comparator
                        .comparing((TontineSession s) -> s.getStatus() == TontineSessionStatus.ACTIVE ? 0 : 1)
                        .thenComparing(s -> s.getKind() == TontineSessionKind.ANNUAL ? 0 : 1)
                        .thenComparing(TontineSession::getYear, Comparator.reverseOrder()))
                .findFirst()
                .orElse(sessions.stream()
                        .max(Comparator.comparing(TontineSession::getYear))
                        .orElse(null));
    }

    private static BigDecimal ratePercent(BigDecimal numerator, BigDecimal denominator) {
        if (!TontineMoney.isPositive(denominator)) {
            return TontineMoney.ZERO;
        }
        return numerator.multiply(BigDecimal.valueOf(100))
                .divide(denominator, 1, RoundingMode.HALF_UP);
    }

    public record DashboardAttentionItem(
            String id,
            String severity,
            String title,
            String detail,
            long count,
            String route,
            String actionLabel) {
    }

    public record TontineDashboardView(
            Long agencyId,
            String period,
            Long sessionId,
            String sessionName,
            String sessionStatus,
            LocalDate sessionEndDate,
            long activeSessionsCount,
            long totalMembersCount,
            long activeMembersCount,
            BigDecimal heldSavings,
            BigDecimal acquiredSocietyShare,
            BigDecimal totalGrossSavings,
            BigDecimal validatedOrdersAmount,
            BigDecimal continuousTontineStockValue,
            BigDecimal merchandiseCoverageRate,
            BigDecimal stockCoverageRate,
            BigDecimal periodCollectionsAmount,
            BigDecimal collectionRate,
            long dormantMembersCount,
            int dormantThresholdDays,
            long unresolvedRejectionsCount,
            long pendingCancelRequestsCount,
            long pendingMembershipRequestsCount,
            long carnetVerifiedCount,
            BigDecimal carnetCoverageRate,
            long societyShareUnvalidatedCount,
            long ordersToPlaceCount,
            long ordersAwaitingValidationCount,
            long ordersValidatedCount,
            long ordersReadyCount,
            long ordersDeliveredCount,
            long settledNoDeliveryCount,
            BigDecimal totalReliquat,
            BigDecimal tontineMerchandiseRevenue,
            List<DashboardAttentionItem> attentions) {
    }
}
