package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.elykia.customer.api.PayrollBookletVolumeApi;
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
import java.util.Arrays;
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
    private final PayrollBookletVolumeApi bookletVolumes;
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
            applyPending(earning, dayVolumes(staff.get(), usernames, earning.getBusinessDate()));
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
        DailyEarningsCalculator.ComputeDailyEarningCommand command = calculator.withEffectiveActivities(member,
                command(member, businessDate, primary, dayVolumes(member, usernames, businessDate)));
        return Arrays.stream(PayrollActivityType.values())
                .filter(type -> type != PayrollActivityType.FIXED_BONUS)
                .map(type -> new ActivityVolume(type,
                        command.activityVolumes().getOrDefault(type, BigDecimal.ZERO),
                        command.operationCounts().getOrDefault(type, 0)))
                .toList();
    }

    private PayrollDailyEarning recompute(StaffMember member, LocalDate businessDate, String commercialUsername) {
        Optional<PayrollDailyEarning> existing = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDate(member.getId(), businessDate);
        Set<String> usernames = usernamesOf(member, businessDate);
        if (StringUtils.hasText(commercialUsername)) {
            usernames.add(commercialUsername.trim());
        }

        Map<PayrollActivityType, PayrollSaleVolumeApi.Volume> found = dayVolumes(member, usernames, businessDate);
        if (found.values().stream().noneMatch(volume -> positive(volume.amount())) && existing.isEmpty()) {
            return null;
        }

        DailyEarningsCalculator.ComputeDailyEarningCommand command =
                command(member, businessDate, commercialUsername, found);
        PayrollDailyEarning earning = existing.isPresent() && existing.get().getStatus() == PayrollEarningStatus.FROZEN
                ? calculator.correctFrozenDay(existing.get(), command)
                : calculator.computeForDay(command);
        applyPending(earning, found);
        return earning;
    }

    /** Pièces du jour par activité, avant repli sur l'activité ordinaire quand le barème n'a pas de taux propre. */
    private Map<PayrollActivityType, PayrollSaleVolumeApi.Volume> dayVolumes(
            StaffMember member, Set<String> usernames, LocalDate day) {
        Optional<Integer> grace = calculator.lateGraceDays(member, day);
        int graceDays = grace.orElse(0);
        PayrollTontineVolumeApi.Volume allStakes = tontineVolumes.collections(usernames, day);
        PayrollTontineVolumeApi.Volume online = tontineVolumes.onlineCollections(usernames, day);
        Set<String> onlineKeys = online.pieces().stream()
                .map(PayrollTontineVolumeApi.Piece::ledgerKey)
                .collect(Collectors.toSet());

        Map<PayrollActivityType, PayrollSaleVolumeApi.Volume> found = new EnumMap<>(PayrollActivityType.class);
        found.put(PayrollActivityType.CREDIT_SALE, saleVolumes.creditSales(usernames, day));
        found.put(PayrollActivityType.CASH_SALE, saleVolumes.cashSales(usernames, day));
        found.put(PayrollActivityType.CREDIT_RECOVERY, sum(
                saleVolumes.creditRecoveries(usernames, day, grace.orElse(null)),
                saleVolumes.recoveryManagerCollections(usernames, day, false, graceDays)));
        found.put(PayrollActivityType.RM_LATE_RECOVERY,
                saleVolumes.recoveryManagerCollections(usernames, day, true, graceDays));
        found.put(PayrollActivityType.RM_SHARED_RECOVERY,
                saleVolumes.sharedRecoveries(usernames, day, graceDays));
        found.put(PayrollActivityType.TONTINE_COLLECTION, asVolume(allStakes.pieces().stream()
                .filter(piece -> !onlineKeys.contains(piece.ledgerKey())).toList(),
                allStakes.amount().subtract(online.amount()), allStakes.operationCount() - online.operationCount()));
        found.put(PayrollActivityType.TONTINE_ONLINE,
                asVolume(online.pieces(), online.amount(), online.operationCount()));
        PayrollTontineVolumeApi.Volume fees = tontineVolumes.membershipFees(usernames, day);
        // Un carnet, qu'il ouvre une adhésion tontine ou une adhésion crédit.
        List<PayrollSaleVolumeApi.Piece> booklets = bookletVolumes.booklets(usernames, day).stream()
                .map(piece -> new PayrollSaleVolumeApi.Piece(piece.ledgerKey(), piece.amount()))
                .toList();
        found.put(PayrollActivityType.MEMBERSHIP_FEE, sum(
                asVolume(fees.pieces(), fees.amount(), fees.operationCount()),
                new PayrollSaleVolumeApi.Volume(
                        booklets.stream().map(PayrollSaleVolumeApi.Piece::amount)
                                .reduce(BigDecimal.ZERO, BigDecimal::add),
                        booklets.size(), booklets)));
        return found;
    }

    private static DailyEarningsCalculator.ComputeDailyEarningCommand command(
            StaffMember member, LocalDate businessDate, String username,
            Map<PayrollActivityType, PayrollSaleVolumeApi.Volume> found) {
        Map<PayrollActivityType, BigDecimal> volumes = new EnumMap<>(PayrollActivityType.class);
        Map<PayrollActivityType, Integer> counts = new EnumMap<>(PayrollActivityType.class);
        found.forEach((type, volume) -> put(volumes, counts, type, volume.amount(), volume.operationCount()));
        return new DailyEarningsCalculator.ComputeDailyEarningCommand(
                member.getId(), businessDate, username, "SOURCES-" + businessDate, volumes, counts);
    }

    private static PayrollSaleVolumeApi.Volume asVolume(
            List<PayrollTontineVolumeApi.Piece> pieces, BigDecimal amount, int count) {
        return new PayrollSaleVolumeApi.Volume(amount, count, pieces.stream()
                .map(piece -> new PayrollSaleVolumeApi.Piece(piece.ledgerKey(), piece.amount()))
                .toList());
    }

    /** RG-30 : la commission d'une mise n'est acquise qu'après son versement à la caisse. */
    private void applyPending(PayrollDailyEarning earning,
                              Map<PayrollActivityType, PayrollSaleVolumeApi.Volume> found) {
        if (earning == null || earning.getLines().isEmpty()) {
            return;
        }
        Map<PayrollActivityType, PayrollSaleVolumeApi.Volume> pieces = new EnumMap<>(found);
        // Sans ligne propre au barème, ces encaissements sont comptés avec l'activité ordinaire.
        mergeWithoutLine(earning, pieces, PayrollActivityType.RM_LATE_RECOVERY, PayrollActivityType.CREDIT_RECOVERY);
        mergeWithoutLine(earning, pieces, PayrollActivityType.TONTINE_ONLINE, PayrollActivityType.TONTINE_COLLECTION);
        Map<PayrollActivityType, BigDecimal> shares = new EnumMap<>(PayrollActivityType.class);
        // Les ventes sont acquises à la validation : elles n'attendent aucun versement.
        pieces.forEach((type, volume) -> {
            if (type != PayrollActivityType.CREDIT_SALE && type != PayrollActivityType.CASH_SALE) {
                shares.put(type, undepositedShare(byKey(volume)));
            }
        });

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

    private static void mergeWithoutLine(PayrollDailyEarning earning,
                                         Map<PayrollActivityType, PayrollSaleVolumeApi.Volume> pieces,
                                         PayrollActivityType specific, PayrollActivityType ordinary) {
        boolean hasLine = earning.getLines().stream().anyMatch(line -> line.getActivityType() == specific);
        PayrollSaleVolumeApi.Volume moved = pieces.get(specific);
        if (!hasLine && moved != null) {
            pieces.merge(ordinary, moved, DailyEarningsVolumeService::sum);
        }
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
