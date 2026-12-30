package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.elykia.finance.api.CashDepositCoveragePort;
import com.optimize.elykia.organization.domain.CommercialAccountAssignment;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.CommercialAccountAssignmentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDailyEarningLine;
import com.optimize.elykia.payroll.domain.PayrollEarningStatus;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.sale.api.PayrollSaleVolumeApi;
import com.optimize.elykia.tontine.api.PayrollTontineVolumeApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Recalcule le gain d'une journée à partir des ventes et des mises enregistrées.
 * Les volumes saisis à la main ne sont plus une source.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DailyEarningsVolumeService {

    private final StaffMemberRepository staffMemberRepository;
    private final CommercialAccountAssignmentRepository assignmentRepository;
    private final UserRepository userRepository;
    private final PayrollSaleVolumeApi saleVolumes;
    private final PayrollTontineVolumeApi tontineVolumes;
    private final DailyEarningsCalculator calculator;
    private final PayrollDailyEarningRepository dailyEarningRepository;
    private final CashDepositCoveragePort depositCoverage;

    /** Appelé après commit de l'opération source : il lui faut sa propre transaction pour écrire. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<PayrollDailyEarning> recomputeForCollector(String commercialUsername, LocalDate businessDate) {
        if (!StringUtils.hasText(commercialUsername) || businessDate == null) {
            log.error("Gain du jour non recalculé : commercial ou date métier manquant (commercial={}, date={}).",
                    commercialUsername, businessDate);
            return Optional.empty();
        }
        Optional<StaffMember> staff = resolveStaff(commercialUsername.trim(), businessDate);
        if (staff.isEmpty()) {
            log.error("Gain du jour non recalculé : aucune fiche personnel pour le commercial {} au {}.",
                    commercialUsername, businessDate);
            return Optional.empty();
        }
        return Optional.ofNullable(recompute(staff.get(), businessDate, commercialUsername.trim()));
    }

    /**
     * Après un versement ou son annulation : remet à jour la part en attente des gains du commercial,
     * y compris sur les journées figées. Les montants gagnés ne changent pas.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void refreshPending(String commercialUsername, LocalDate from) {
        Optional<StaffMember> staff = resolveStaff(commercialUsername, from);
        if (staff.isEmpty()) {
            return;
        }
        // Une journée d'encaissement peut être en avance sur la date de caisse : marge d'un mois.
        for (PayrollDailyEarning earning : dailyEarningRepository
                .findForPendingRefresh(staff.get().getId(), from.minusDays(31))) {
            Set<String> usernames = usernamesOf(staff.get(), earning.getBusinessDate());
            usernames.add(commercialUsername);
            LocalDate day = earning.getBusinessDate();
            applyPending(earning,
                    sum(saleVolumes.creditRecoveries(usernames, day),
                            saleVolumes.recoveryManagerCollections(usernames, day, false)),
                    saleVolumes.recoveryManagerCollections(usernames, day, true),
                    tontineVolumes.collections(usernames, day));
        }
    }

    @Transactional
    public PayrollDailyEarning recompute(Long staffMemberId, LocalDate businessDate) {
        StaffMember member = staffMemberRepository.findById(staffMemberId)
                .filter(m -> m.getState() != State.DELETED)
                .orElseThrow(() -> new com.optimize.common.entities.exception.ResourceNotFoundException(
                        "Collaborateur introuvable."));
        String username = primaryUsername(member, businessDate);
        return recompute(member, businessDate, username);
    }

    /** Volume et nombre d'opérations d'une activité, y compris sous le seuil du barème. */
    public record ActivityVolume(PayrollActivityType activityType, BigDecimal amount, int operationCount) {}

    /** Volumes du jour connus du serveur : base de l'estimation hors ligne du téléphone. */
    @Transactional(readOnly = true)
    public List<ActivityVolume> volumesForDay(StaffMember member, LocalDate businessDate) {
        Set<String> usernames = usernamesOf(member, businessDate);
        String primary = primaryUsername(member, businessDate);
        if (StringUtils.hasText(primary)) {
            usernames.add(primary);
        }
        PayrollSaleVolumeApi.Volume creditSales = saleVolumes.creditSales(usernames, businessDate);
        PayrollSaleVolumeApi.Volume cashSales = saleVolumes.cashSales(usernames, businessDate);
        PayrollSaleVolumeApi.Volume recoveries = saleVolumes.creditRecoveries(usernames, businessDate);
        PayrollTontineVolumeApi.Volume stakes = tontineVolumes.collections(usernames, businessDate);
        return List.of(
                new ActivityVolume(PayrollActivityType.CREDIT_SALE, creditSales.amount(), creditSales.operationCount()),
                new ActivityVolume(PayrollActivityType.CASH_SALE, cashSales.amount(), cashSales.operationCount()),
                new ActivityVolume(PayrollActivityType.CREDIT_RECOVERY, recoveries.amount(), recoveries.operationCount()),
                new ActivityVolume(PayrollActivityType.TONTINE_COLLECTION, stakes.amount(), stakes.operationCount()));
    }

    private PayrollDailyEarning recompute(StaffMember member, LocalDate businessDate, String commercialUsername) {
        Optional<PayrollDailyEarning> existing = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDate(member.getId(), businessDate);
        Set<String> usernames = usernamesOf(member, businessDate);
        if (StringUtils.hasText(commercialUsername)) {
            usernames.add(commercialUsername.trim());
        }

        PayrollSaleVolumeApi.Volume creditSales = saleVolumes.creditSales(usernames, businessDate);
        PayrollSaleVolumeApi.Volume cashSales = saleVolumes.cashSales(usernames, businessDate);
        PayrollSaleVolumeApi.Volume recoveries = saleVolumes.creditRecoveries(usernames, businessDate);
        PayrollTontineVolumeApi.Volume stakes = tontineVolumes.collections(usernames, businessDate);
        PayrollSaleVolumeApi.Volume managed = saleVolumes.recoveryManagerCollections(usernames, businessDate, false);
        PayrollSaleVolumeApi.Volume managedLate = saleVolumes.recoveryManagerCollections(usernames, businessDate, true);
        PayrollSaleVolumeApi.Volume allRecoveries = sum(recoveries, managed);

        boolean anyVolume = positive(creditSales.amount()) || positive(cashSales.amount())
                || positive(allRecoveries.amount()) || positive(managedLate.amount()) || positive(stakes.amount());
        if (!anyVolume && existing.isEmpty()) {
            return null;
        }

        Map<PayrollActivityType, BigDecimal> volumes = new EnumMap<>(PayrollActivityType.class);
        Map<PayrollActivityType, Integer> counts = new EnumMap<>(PayrollActivityType.class);
        put(volumes, counts, PayrollActivityType.CREDIT_SALE, creditSales.amount(), creditSales.operationCount());
        put(volumes, counts, PayrollActivityType.CASH_SALE, cashSales.amount(), cashSales.operationCount());
        put(volumes, counts, PayrollActivityType.CREDIT_RECOVERY, allRecoveries.amount(), allRecoveries.operationCount());
        put(volumes, counts, PayrollActivityType.RM_LATE_RECOVERY, managedLate.amount(), managedLate.operationCount());
        put(volumes, counts, PayrollActivityType.TONTINE_COLLECTION, stakes.amount(), stakes.operationCount());

        DailyEarningsCalculator.ComputeDailyEarningCommand command =
                new DailyEarningsCalculator.ComputeDailyEarningCommand(
                        member.getId(),
                        businessDate,
                        commercialUsername,
                        "SOURCES-" + businessDate,
                        volumes,
                        counts);
        PayrollDailyEarning earning = existing.isPresent() && existing.get().getStatus() == PayrollEarningStatus.FROZEN
                ? calculator.correctFrozenDay(existing.get(), command)
                : calculator.computeForDay(command);
        applyPending(earning, allRecoveries, managedLate, stakes);
        return earning;
    }

    /** RG-30 : la commission d'une mise n'est acquise qu'après son versement à la caisse. */
    private void applyPending(PayrollDailyEarning earning,
                              PayrollSaleVolumeApi.Volume recoveries, PayrollSaleVolumeApi.Volume late,
                              PayrollTontineVolumeApi.Volume stakes) {
        if (earning == null || earning.getLines().isEmpty()) {
            return;
        }
        Map<PayrollActivityType, BigDecimal> shares = new EnumMap<>(PayrollActivityType.class);
        // Sans ligne « en retard » au barème, ces encaissements sont comptés avec le recouvrement ordinaire.
        boolean lateLine = earning.getLines().stream()
                .anyMatch(line -> line.getActivityType() == PayrollActivityType.RM_LATE_RECOVERY);
        shares.put(PayrollActivityType.CREDIT_RECOVERY, undepositedShare(byKey(lateLine ? recoveries : sum(recoveries, late))));
        shares.put(PayrollActivityType.RM_LATE_RECOVERY, undepositedShare(byKey(late)));
        shares.put(PayrollActivityType.TONTINE_COLLECTION, undepositedShare(stakes.pieces().stream()
                .collect(Collectors.toMap(PayrollTontineVolumeApi.Piece::ledgerKey,
                        PayrollTontineVolumeApi.Piece::amount, BigDecimal::add))));

        earning.getLines().forEach(line -> line.setPendingAmount(BigDecimal.ZERO));
        shares.forEach((type, share) -> {
            List<PayrollDailyEarningLine> lines = earning.getLines().stream()
                    .filter(line -> line.getActivityType() == type)
                    .toList();
            BigDecimal net = lines.stream().map(PayrollDailyEarningLine::getEarnedAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (net.signum() <= 0 || share.signum() <= 0) {
                return;
            }
            // Le franc inférieur est acquis, le reste attend : on ne paie jamais en avance.
            BigDecimal acquired = net.multiply(BigDecimal.ONE.subtract(share)).setScale(0, RoundingMode.DOWN);
            lines.stream().filter(line -> line.getEarnedAmount().signum() > 0).findFirst()
                    .ifPresent(line -> line.setPendingAmount(net.subtract(acquired)));
        });
        dailyEarningRepository.save(earning);
    }

    private static Map<String, BigDecimal> byKey(PayrollSaleVolumeApi.Volume volume) {
        return volume.pieces().stream().collect(Collectors.toMap(
                PayrollSaleVolumeApi.Piece::ledgerKey, PayrollSaleVolumeApi.Piece::amount, BigDecimal::add));
    }

    private static PayrollSaleVolumeApi.Volume sum(PayrollSaleVolumeApi.Volume a, PayrollSaleVolumeApi.Volume b) {
        return new PayrollSaleVolumeApi.Volume(a.amount().add(b.amount()), a.operationCount() + b.operationCount(),
                java.util.stream.Stream.concat(a.pieces().stream(), b.pieces().stream()).toList());
    }

    private BigDecimal undepositedShare(Map<String, BigDecimal> pieces) {
        BigDecimal total = pieces.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        Map<String, BigDecimal> shares = depositCoverage.undepositedShares(pieces.keySet());
        BigDecimal undeposited = pieces.entrySet().stream()
                .map(piece -> piece.getValue().multiply(shares.getOrDefault(piece.getKey(), BigDecimal.ZERO)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return undeposited.divide(total, 10, RoundingMode.HALF_UP);
    }

    Optional<StaffMember> resolveStaff(String commercialUsername, LocalDate businessDate) {
        Optional<User> user = userRepository.findByUserAccount_usernameIgnoreCase(commercialUsername);
        if (user.isEmpty()) {
            return Optional.empty();
        }
        Long userId = user.get().getId();
        Optional<CommercialAccountAssignment> assignment = assignmentRepository
                .findByUserIdAndState(userId, State.ENABLED).stream()
                .filter(a -> covers(a, businessDate))
                .findFirst();
        if (assignment.isPresent()) {
            Optional<StaffMember> byPromoter = staffMemberRepository.findByPromoterId(assignment.get().getPromoterId())
                    .filter(m -> m.getState() != State.DELETED);
            if (byPromoter.isPresent()) {
                return byPromoter;
            }
        }
        return staffMemberRepository.findByUserId(userId).filter(m -> m.getState() != State.DELETED);
    }

    private Set<String> usernamesOf(StaffMember member, LocalDate businessDate) {
        Set<String> names = new LinkedHashSet<>();
        if (member.getUserId() != null) {
            userRepository.findById(member.getUserId()).map(User::getUsername).ifPresent(names::add);
        }
        if (member.getPromoterId() != null) {
            for (CommercialAccountAssignment assignment : assignmentRepository
                    .findByPromoterIdAndState(member.getPromoterId(), State.ENABLED)) {
                if (covers(assignment, businessDate)) {
                    userRepository.findById(assignment.getUserId()).map(User::getUsername).ifPresent(names::add);
                }
            }
        }
        return names;
    }

    private String primaryUsername(StaffMember member, LocalDate businessDate) {
        return usernamesOf(member, businessDate).stream().findFirst().orElse(null);
    }

    private static boolean covers(CommercialAccountAssignment assignment, LocalDate day) {
        if (assignment.getStartDate() != null && day.isBefore(assignment.getStartDate())) {
            return false;
        }
        return assignment.getEndDate() == null || !day.isAfter(assignment.getEndDate());
    }

    private static boolean positive(BigDecimal amount) {
        return amount != null && amount.signum() > 0;
    }

    private static void put(Map<PayrollActivityType, BigDecimal> volumes,
                            Map<PayrollActivityType, Integer> counts,
                            PayrollActivityType type, BigDecimal amount, int count) {
        if (amount != null && amount.signum() > 0) {
            volumes.put(type, amount);
            counts.put(type, Math.max(count, 1));
        }
    }
}
