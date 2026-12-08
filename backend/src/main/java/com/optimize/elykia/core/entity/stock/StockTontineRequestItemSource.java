package com.optimize.elykia.core.entity.stock;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.optimize.common.entities.entity.Auditable;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Part d'une ligne de commande dans une ligne de demande de stock.
 * Plusieurs commandes du même conditionnement s'additionnent sur la ligne,
 * chacune reste identifiable ici.
 */
@Entity
@Table(name = "stock_tontine_request_item_source")
@Getter
@Setter
@NoArgsConstructor
public class StockTontineRequestItemSource extends Auditable<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "request_item_id", nullable = false)
    @JsonIgnore
    private StockTontineRequestItem requestItem;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "delivery_item_id", nullable = false)
    @JsonIgnore
    private TontineDeliveryItem deliveryItem;

    @Column(nullable = false)
    private Integer quantity;

    private Integer packCount;

    @Column(nullable = false)
    private Double lineAmount;
}
