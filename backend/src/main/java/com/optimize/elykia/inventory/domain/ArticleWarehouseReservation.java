package com.optimize.elykia.inventory.domain;

import com.optimize.common.entities.entity.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Origine d'une part de {@code articles.reserved_quantity}. Table alimentée par le moteur de stock magasin
 * ({@code ArticleWarehouseReservationBook}) ; le compteur reste la quantité réservée.
 */
@Entity
@Table(name = "article_warehouse_reservation")
@Getter
@Setter
@NoArgsConstructor
public class ArticleWarehouseReservation extends Auditable<String> {

    /** Quantité réservée sans opération ouverte connue. */
    public static final String UNATTRIBUTED = "UNATTRIBUTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(nullable = false)
    private int quantity;

    /** Nom d'un {@link WarehouseReservationType}, ou {@link #UNATTRIBUTED}. */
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
    private LocalDateTime reservedAt = LocalDateTime.now(ZoneOffset.UTC);
}
