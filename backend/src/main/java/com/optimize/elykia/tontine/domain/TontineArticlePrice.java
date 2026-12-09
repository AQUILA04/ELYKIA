package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_article_price")
@Getter
@Setter
@NoArgsConstructor
public class TontineArticlePrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice = TontineMoney.ZERO;

    @Column(name = "pack_mode", length = 32)
    private String packMode;

    @Column(name = "pack_label", length = 120)
    private String packLabel;

    @Column(name = "units_per_pack")
    private Integer unitsPerPack;

    @Column(name = "pack_price", precision = 19, scale = 2)
    private BigDecimal packPrice;

    @Column(name = "active", nullable = false)
    private Boolean active = Boolean.TRUE;

    @Column(name = "updated_by", length = 120)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
