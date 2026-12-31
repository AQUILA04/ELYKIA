package com.optimize.elykia.payroll.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "payroll_role_scale")
@Getter
@Setter
public class PayrollRoleScale extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, unique = true, length = 60)
    private String code;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "job_role_code", nullable = false, length = 40)
    private String jobRoleCode;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "version_number", nullable = false)
    private int versionNumber = 1;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PayrollScaleStatus status = PayrollScaleStatus.DRAFT;

    /**
     * Jours tolérés après l'échéance du crédit. Au-delà, le commercial ne touche rien sur l'encaissement
     * et le chef passe au taux « crédit échu ». Vide : aucune tolérance ni exclusion.
     */
    @Column(name = "late_grace_days")
    private Integer lateGraceDays;

    @Column(name = "notes", length = 500)
    private String notes;

    @OneToMany(mappedBy = "scale", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<PayrollScaleRule> rules = new ArrayList<>();

    public void addRule(PayrollScaleRule rule) {
        rule.setScale(this);
        this.rules.add(rule);
    }
}
