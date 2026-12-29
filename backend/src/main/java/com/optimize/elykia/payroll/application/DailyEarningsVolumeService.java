package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.elykia.organization.domain.CommercialAccountAssignment;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.CommercialAccountAssignmentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollEarningStatus;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.sale.api.PayrollSaleVolumeApi;
import com.optimize.elykia.tontine.api.PayrollTontineVolumeApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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

    @Transactional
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
        return Optional.of(recompute(staff.get(), businessDate, commercialUsername.trim()));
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

    private PayrollDailyEarning recompute(StaffMember member, LocalDate businessDate, String commercialUsername) {
        Optional<PayrollDailyEarning> existing = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDate(member.getId(), businessDate);
        if (existing.isPresent() && existing.get().getStatus() == PayrollEarningStatus.FROZEN) {
            log.error("Gain du {} déjà figé pour le collaborateur {} : le recalcul automatique ne le modifie pas.",
                    businessDate, member.getId());
            return existing.get();
        }

        Set<String> usernames = usernamesOf(member, businessDate);
        if (StringUtils.hasText(commercialUsername)) {
            usernames.add(commercialUsername.trim());
        }

        PayrollSaleVolumeApi.Volume creditSales = saleVolumes.creditSales(usernames, businessDate);
        PayrollSaleVolumeApi.Volume cashSales = saleVolumes.cashSales(usernames, businessDate);
        PayrollSaleVolumeApi.Volume recoveries = saleVolumes.creditRecoveries(usernames, businessDate);
        PayrollTontineVolumeApi.Volume stakes = tontineVolumes.collections(usernames, businessDate);

        boolean anyVolume = positive(creditSales.amount()) || positive(cashSales.amount())
                || positive(recoveries.amount()) || positive(stakes.amount());
        if (!anyVolume && existing.isEmpty()) {
            return null;
        }

        Map<PayrollActivityType, BigDecimal> volumes = new EnumMap<>(PayrollActivityType.class);
        Map<PayrollActivityType, Integer> counts = new EnumMap<>(PayrollActivityType.class);
        put(volumes, counts, PayrollActivityType.CREDIT_SALE, creditSales.amount(), creditSales.operationCount());
        put(volumes, counts, PayrollActivityType.CASH_SALE, cashSales.amount(), cashSales.operationCount());
        put(volumes, counts, PayrollActivityType.CREDIT_RECOVERY, recoveries.amount(), recoveries.operationCount());
        put(volumes, counts, PayrollActivityType.TONTINE_COLLECTION, stakes.amount(), stakes.operationCount());

        return calculator.computeForDay(new DailyEarningsCalculator.ComputeDailyEarningCommand(
                member.getId(),
                businessDate,
                commercialUsername,
                "SOURCES-" + businessDate,
                volumes,
                counts));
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
