package com.optimize.elykia.finance.domain;

import com.optimize.common.entities.entity.Auditable;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;

import java.util.Objects;

@Entity
@Getter
@Setter
@ToString
@NoArgsConstructor
public class ExpenseType extends Auditable<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @jakarta.persistence.Column(nullable = false, unique = true)
    private String name;

    @jakarta.persistence.Column(nullable = false, unique = true)
    private String code;
    
    private String description;

    @jakarta.persistence.Column(length = 40, nullable = false)
    private String category = "FONCTIONNEMENT";

    @jakarta.persistence.Column(name = "monthly_budget", precision = 19, scale = 2)
    private java.math.BigDecimal monthlyBudget;

    @jakarta.persistence.Column(name = "attachment_required_above", precision = 19, scale = 2)
    private java.math.BigDecimal attachmentRequiredAbove;

    @jakarta.persistence.Column(name = "counts_as_agency_charge", nullable = false)
    private boolean countsAsAgencyCharge = true;

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (o == null) return false;
        Class<?> oEffectiveClass = o instanceof HibernateProxy ? ((HibernateProxy) o).getHibernateLazyInitializer().getPersistentClass() : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy ? ((HibernateProxy) this).getHibernateLazyInitializer().getPersistentClass() : this.getClass();
        if (thisEffectiveClass != oEffectiveClass) return false;
        ExpenseType that = (ExpenseType) o;
        return getId() != null && Objects.equals(getId(), that.getId());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy ? ((HibernateProxy) this).getHibernateLazyInitializer().getPersistentClass().hashCode() : getClass().hashCode();
    }
}
