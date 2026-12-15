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
@Table(name = "staff_contract_amendment")
@Getter
@Setter
public class StaffContractAmendment extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "staff_contract_id", nullable = false)
    private Long staffContractId;

    @Column(name = "amendment_number", nullable = false)
    private int amendmentNumber;

    @Column(name = "effective_date", nullable = false)
    private LocalDate effectiveDate;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "new_base_salary", precision = 15, scale = 2)
    private BigDecimal newBaseSalary;

    @Column(name = "new_job_role_code", length = 40)
    private String newJobRoleCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_remuneration_mode", length = 30)
    private StaffRemunerationMode newRemunerationMode;

    @Column(name = "new_end_date")
    private LocalDate newEndDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StaffAmendmentStatus status = StaffAmendmentStatus.PENDING_VALIDATION;

    @Column(name = "requested_by", nullable = false, length = 120)
    private String requestedBy;

    @Column(name = "decided_by", length = 120)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;
}
