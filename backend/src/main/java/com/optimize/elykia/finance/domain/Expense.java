package com.optimize.elykia.finance.domain;

import com.optimize.common.entities.entity.Auditable;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

@Entity
@Getter
@Setter
@ToString
@NoArgsConstructor
public class Expense extends Auditable<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Multi-agency scope (FK agency.id). */
    @Column(name = "agency_id")
    private Long agencyId;

    @jakarta.persistence.Column(name = "document_number", length = 80)
    private String documentNumber;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "expense_type_id", nullable = false)
    @ToString.Exclude
    private ExpenseType expenseType;

    @NotNull
    @Column(nullable = false)
    private BigDecimal amount;

    @NotNull
    @Column(nullable = false)
    private LocalDate expenseDate;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String reference;

    @Column(length = 160)
    private String beneficiary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExpensePaymentStatus status = ExpensePaymentStatus.PAID;

    @Column(name = "paid_by", length = 120)
    private String paidBy;

    @Column(name = "paid_from_account_id")
    private Long paidFromAccountId;

    @Column(name = "paid_from_kind", length = 20)
    private String paidFromKind;

    @Column(name = "receipt_reference", length = 160)
    private String receiptReference;

    @Column(name = "receipt_file_name", length = 255)
    private String receiptFileName;

    @Column(name = "receipt_content_type", length = 80)
    private String receiptContentType;

    @Column(name = "receipt_object_key", length = 255)
    private String receiptObjectKey;

    @Column(name = "remittance_id")
    private Long remittanceId;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(name = "movement_id")
    private Long movementId;

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (o == null) return false;
        Class<?> oEffectiveClass = o instanceof HibernateProxy ? ((HibernateProxy) o).getHibernateLazyInitializer().getPersistentClass() : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy ? ((HibernateProxy) this).getHibernateLazyInitializer().getPersistentClass() : this.getClass();
        if (thisEffectiveClass != oEffectiveClass) return false;
        Expense that = (Expense) o;
        return getId() != null && Objects.equals(getId(), that.getId());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy ? ((HibernateProxy) this).getHibernateLazyInitializer().getPersistentClass().hashCode() : getClass().hashCode();
    }
}
