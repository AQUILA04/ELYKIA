package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.entity.Auditable;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/**
 * @deprecated Remplacé par {@code com.optimize.elykia.commercialstock.domain.CommercialStockRequest} (activité {@code TONTINE}).
 */
@Deprecated(since = "2.16.0", forRemoval = true)
@Entity
@Getter
@Setter
@NoArgsConstructor
public class StockTontineRequest extends Auditable<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Multi-agency scope (FK agency.id). */
    @Column(name = "agency_id")
    private Long agencyId;

    @Column(unique = true)
    private String reference;

    /** Clé d'envoi du client. Unique quand elle est renseignée (V062). */
    @Column(name = "client_request_id", length = 64)
    private String clientRequestId;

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

    private String note;

    private LocalDate requestDate;
    
    private LocalDate validationDate;
    
    private LocalDate deliveryDate;

    private LocalDate accountingDate;

    @Column(columnDefinition = "double precision default 0")
    private Double totalSalePrice; // Prix de vente total (basé sur unitPrice)

    @Column(columnDefinition = "double precision default 0")
    private Double totalPurchasePrice;

    @Enumerated(EnumType.STRING)
    private StockRequestStatus status = StockRequestStatus.CREATED;

    @OneToMany(mappedBy = "stockTontineRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<StockTontineRequestItem> items = new HashSet<>();

    public void addItem(StockTontineRequestItem item) {
        items.add(item);
        item.setStockTontineRequest(this);
    }

    public void removeItem(StockTontineRequestItem item) {
        items.remove(item);
        item.setStockTontineRequest(null);
    }
}
