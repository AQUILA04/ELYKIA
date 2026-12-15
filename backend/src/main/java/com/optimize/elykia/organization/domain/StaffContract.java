package com.optimize.elykia.organization.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "staff_contract")
@Getter
@Setter
public class StaffContract extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "contract_number", nullable = false, unique = true, length = 60)
    private String contractNumber;

    @Column(name = "staff_member_id", nullable = false)
    private Long staffMemberId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "contract_type_code", nullable = false, length = 40)
    private String contractTypeCode;

    @Column(name = "job_role_code", nullable = false, length = 40)
    private String jobRoleCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "remuneration_mode", nullable = false, length = 30)
    private StaffRemunerationMode remunerationMode = StaffRemunerationMode.FIXED_PLUS_VARIABLE;

    @Column(name = "base_salary", nullable = false, precision = 15, scale = 2)
    private BigDecimal baseSalary = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 10)
    private String currency = "XOF";

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "probation_end_date")
    private LocalDate probationEndDate;

    @Column(name = "notice_period_days", nullable = false)
    private int noticePeriodDays = 30;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StaffContractStatus status = StaffContractStatus.DRAFT;

    @Column(name = "previous_contract_id")
    private Long previousContractId;

    @Column(name = "validated_by", length = 120)
    private String validatedBy;

    @Column(name = "validated_at")
    private LocalDateTime validatedAt;

    @Column(name = "terminated_at")
    private LocalDate terminatedAt;

    @Column(name = "termination_reason", length = 500)
    private String terminationReason;

    @Column(name = "notes", length = 1000)
    private String notes;
}
