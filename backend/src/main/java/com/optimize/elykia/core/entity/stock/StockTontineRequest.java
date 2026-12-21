package com.optimize.elykia.core.entity.stock;

import com.optimize.common.entities.entity.Auditable;
import com.optimize.elykia.core.dto.stock.LinkedTontineOrderDto;
import com.optimize.elykia.core.dto.stock.TontineRequestCoverageDto;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class StockTontineRequest extends Auditable<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String reference;

    /**
     * Clé d'idempotence fournie par le client à la création manuelle.
     * Unique lorsqu'elle est renseignée ; les anciens clients peuvent l'omettre.
     */
    @Column(name = "client_request_id", length = 64, unique = true)
    private String clientRequestId;

    private String collector; // Le commercial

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

    /** Rempli à la lecture du détail. Absent de la table. */
    @Transient
    private List<String> linkedOrderReferences = new ArrayList<>();

    /** Rempli à la lecture du détail. Absent de la table. */
    @Transient
    private List<LinkedTontineOrderDto> linkedOrders = new ArrayList<>();

    /** Écart entre les commandes liées et cette demande. Absent de la table. */
    @Transient
    private List<TontineRequestCoverageDto> coverage = new ArrayList<>();

    public void addItem(StockTontineRequestItem item) {
        items.add(item);
        item.setStockTontineRequest(this);
    }

    public void removeItem(StockTontineRequestItem item) {
        items.remove(item);
        item.setStockTontineRequest(null);
    }
}
