package com.optimize.elykia.sale.domain;

import com.optimize.common.entities.entity.Auditable;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "stock_request_order")
@Getter
@Setter
@NoArgsConstructor
public class StockRequestOrderLink extends Auditable<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_request_id", nullable = true)
    private StockRequest stockRequest;

    @Column(name = "commercial_stock_request_id")
    private Long commercialStockRequestId;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;
}
