package com.optimize.elykia.payroll.application;

import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDisputeStatus;
import com.optimize.elykia.payroll.domain.PayrollEarningAdjustment;
import com.optimize.elykia.payroll.domain.PayrollEarningDispute;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningAdjustmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningDisputeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Lecture des contestations de gain (RG-31), avec le collaborateur, la journée et la suite donnée. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PayrollDisputeQueryService {

    private final PayrollEarningDisputeRepository disputeRepository;
    private final PayrollDailyEarningRepository dailyEarningRepository;
    private final PayrollEarningAdjustmentRepository adjustmentRepository;
    private final StaffMemberRepository staffMemberRepository;
    private final StaffDirectoryService staffDirectoryService;

    /** File de décision, limitée à l'agence de travail. */
    public List<DisputeView> list(PayrollDisputeStatus status) {
        List<PayrollEarningDispute> disputes = status != null
                ? disputeRepository.findByStatusOrderByCreatedAtDesc(status)
                : disputeRepository.findAll();
        Long agency = staffDirectoryService.resolveAgencyScope(null);
        Map<Long, StaffMember> members = members(disputes);
        return views(disputes.stream()
                .filter(d -> {
                    StaffMember member = members.get(d.getStaffMemberId());
                    return agency == null || (member != null && agency.equals(member.getAgencyId()));
                })
                .sorted(Comparator.comparing(PayrollEarningDispute::getCreatedAt).reversed())
                .toList(), members);
    }

    public List<DisputeView> listMine() {
        StaffMember me = staffDirectoryService.getMyProfile();
        List<PayrollEarningDispute> disputes = disputeRepository.findByStaffMemberIdOrderByCreatedAtDesc(me.getId());
        return views(disputes, Map.of(me.getId(), me));
    }

    public DisputeView view(PayrollEarningDispute dispute) {
        return views(List.of(dispute), members(List.of(dispute))).get(0);
    }

    private Map<Long, StaffMember> members(List<PayrollEarningDispute> disputes) {
        return staffMemberRepository
                .findAllById(disputes.stream().map(PayrollEarningDispute::getStaffMemberId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(StaffMember::getId, Function.identity()));
    }

    private List<DisputeView> views(List<PayrollEarningDispute> disputes, Map<Long, StaffMember> members) {
        if (disputes.isEmpty()) {
            return List.of();
        }
        Map<Long, PayrollDailyEarning> earnings = dailyEarningRepository
                .findAllById(disputes.stream().map(PayrollEarningDispute::getDailyEarningId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(PayrollDailyEarning::getId, Function.identity()));
        Map<String, BigDecimal> adjustments = adjustmentRepository
                .findBySourceReferenceIn(disputes.stream().map(d -> "DISPUTE-" + d.getId()).toList())
                .stream()
                .collect(Collectors.toMap(PayrollEarningAdjustment::getSourceReference,
                        PayrollEarningAdjustment::getAmount, BigDecimal::add));
        return disputes.stream().map(d -> {
            StaffMember member = members.get(d.getStaffMemberId());
            PayrollDailyEarning earning = earnings.get(d.getDailyEarningId());
            return new DisputeView(d.getId(), d.getDailyEarningId(), d.getStaffMemberId(),
                    member != null ? member.getMatricule() : null,
                    member != null ? member.getFullName() : null,
                    earning != null ? earning.getBusinessDate() : null,
                    earning != null ? earning.getNetVariable() : null,
                    d.getReason(), d.getExpectedAmount(), d.getStatus(), d.getResolutionNote(),
                    adjustments.get("DISPUTE-" + d.getId()), d.getResolvedBy(), d.getResolvedAt(), d.getCreatedAt());
        }).toList();
    }

    public record DisputeView(
            Long id, Long dailyEarningId, Long staffMemberId, String matricule, String staffFullName,
            LocalDate businessDate, BigDecimal netVariable, String reason, BigDecimal expectedAmount,
            PayrollDisputeStatus status, String resolutionNote, BigDecimal adjustmentAmount,
            String resolvedBy, LocalDateTime resolvedAt, LocalDateTime createdAt) {}
}
