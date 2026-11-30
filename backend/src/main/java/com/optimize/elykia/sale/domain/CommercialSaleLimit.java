package com.optimize.elykia.sale.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Plafond d'encours d'un commercial : reste dû cumulé de ses ventes à crédit en cours.
 * Aucune ligne = pas de plafond. Le stock du commercial n'a pas de seuil (le gestionnaire autorise ses demandes).
 */
@Entity
@Table(name = "commercial_sale_limit")
@Getter
@Setter
public class CommercialSaleLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "commercial_username", nullable = false, unique = true, length = 120)
    private String commercialUsername;

    @Column(name = "max_outstanding", nullable = false)
    private Double maxOutstanding;

    @Column(name = "note", length = 300)
    private String note;

    @Column(name = "updated_by", length = 120)
    private String updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
