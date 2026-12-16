package com.optimize.elykia.core.entity.article;

import com.optimize.common.entities.entity.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "article_warehouse_reservation")
@Getter
@Setter
@NoArgsConstructor
public class ArticleWarehouseReservation extends Auditable<String> {

    public static final String CASH_SALE = "CASH_SALE";
    public static final String UNATTRIBUTED = "UNATTRIBUTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "article_id", nullable = false)
    private Articles article;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "source_type", nullable = false, length = 40)
    private String sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(length = 80)
    private String reference;

    @Column(length = 80)
    private String commercial;

    @Column(name = "client_name", length = 200)
    private String clientName;

    @Column(name = "client_type", length = 40)
    private String clientType;

    @Column(name = "reserved_at", nullable = false)
    private LocalDateTime reservedAt = LocalDateTime.now();
}
