package com.optimize.elykia.organization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "staff_contract_type_ref")
@Getter
@Setter
public class StaffContractTypeRef {

    @Id
    @Column(name = "code", length = 40)
    private String code;

    @Column(name = "label", nullable = false, length = 120)
    private String label;

    @Column(name = "requires_end_date", nullable = false)
    private boolean requiresEndDate = false;

    @Column(name = "default_notice_days", nullable = false)
    private int defaultNoticeDays = 30;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;
}
