package com.optimize.elykia.tontine.domain;

import com.optimize.elykia.shared.fiscal.FiscalDated;
import com.optimize.elykia.shared.fiscal.FiscalDatedListener;
import com.optimize.common.entities.entity.Auditable;
import com.optimize.elykia.sale.domain.StockReturnStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/**
 * @deprecated Remplacé par {@code com.optimize.elykia.commercialstock.domain.CommercialStockReturn} (activité {@code TONTINE}).
 */
@Deprecated(since = "2.16.0", forRemoval = true)
@Entity
@Getter
@Setter
@NoArgsConstructor
@EntityListeners(FiscalDatedListener.class)
public class StockTontineReturn extends Auditable<String> implements FiscalDated {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Multi-agency scope (FK agency.id). */
    @Column(name = "agency_id")
    private Long agencyId;

    /** @deprecated Utiliser {@link #commercialUsername}. */
    @Deprecated(since = "2.14.0", forRemoval = true)
    private String collector;

    @Column(name = "commercial_username")
    private String commercialUsername;

    public void setCommercialUsername(String commercialUsername) {
        this.commercialUsername = commercialUsername;
        this.collector = commercialUsername;
    }

    @Deprecated(since = "2.14.0", forRemoval = true)
    public void setCollector(String collector) {
        this.collector = collector;
        this.commercialUsername = collector;
    }

    public String getCommercialUsername() {
        return commercialUsername != null ? commercialUsername : collector;
    }

    private LocalDate returnDate;
    private LocalDate receivedDate;
    private String receivedBy;
    private LocalDate canceledDate;
    private String canceledBy;

    private String comment;

    @Enumerated(EnumType.STRING)
    private StockReturnStatus status = StockReturnStatus.CREATED;

    @OneToMany(mappedBy = "stockTontineReturn", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<StockTontineReturnItem> items = new HashSet<>();

    public void addItem(StockTontineReturnItem item) {
        items.add(item);
        item.setStockTontineReturn(this);
    }

    @Override
    public java.time.LocalDate fiscalDate() {
        return returnDate;
    }

    @Override
    public Long fiscalAgencyId() {
        return agencyId;
    }
}
