package com.optimize.elykia.finance.domain;


import com.optimize.elykia.organization.domain.Agency;
import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Getter
@Setter
@Deprecated(since = "2.29.0", forRemoval = true)
public class AgencyDailyReport extends BaseEntity<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne
    private Agency agency;
    private Double collection = 0D;
    private Double spending = 0D;
    private Double balance = 0D;
    private String day;
    private LocalDate recoveryDate = LocalDate.now();
    @ManyToOne
    private AgencyWeeklyReport agencyWeeklyReport;


}
