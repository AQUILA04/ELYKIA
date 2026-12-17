package com.optimize.elykia.inventory.domain;

import com.optimize.elykia.shared.fiscal.FiscalDated;
import com.optimize.elykia.shared.fiscal.FiscalDatedListener;
import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * @deprecated Remplacé par {@link WarehouseStockLedgerEntry} (Grand livre magasin unifié par agence).
 * @see WarehouseStockLedgerEntry
 */
@Deprecated(since = "2.16.0", forRemoval = true)
@Entity
@Getter
@Setter
@ToString
@NoArgsConstructor
@Table(name = "stock_movement")
@EntityListeners(FiscalDatedListener.class)
public class StockMovement extends BaseEntity<String> implements FiscalDated {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(cascade = CascadeType.MERGE)
    @JoinColumn(name = "article_id")
    private Articles article;
    
    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type")
    private MovementType type; // ENTRY, RELEASE, RETURN, ADJUSTMENT, LOSS
    
    @Column(name = "quantity")
    private Integer quantity;
    
    @Column(name = "stock_before")
    private Integer stockBefore;
    
    @Column(name = "stock_after")
    private Integer stockAfter;
    
    @Column(name = "movement_date")
    private LocalDateTime movementDate;
    
    @Column(name = "reason")
    private String reason;
    
    @Column(name = "performed_by")
    private String performedBy;
    
    @Column(name = "related_credit_id")
    private Long relatedCreditId; // Si lié à une vente
    
    @Column(name = "unit_cost")
    private Double unitCost; // Coût unitaire au moment du mouvement

    @Override
    public java.time.LocalDate fiscalDate() {
        return movementDate == null ? null : movementDate.toLocalDate();
    }

    @Override
    public boolean fiscalCancelled() {
        return com.optimize.common.entities.enums.State.DELETED.equals(getState());
    }
}
