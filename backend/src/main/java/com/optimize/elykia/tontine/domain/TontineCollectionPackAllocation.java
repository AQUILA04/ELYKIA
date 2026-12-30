package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Part d'une cotisation affectée à un pack du membre. */
@Entity
@Table(name = "tontine_collection_pack_allocation")
@Getter
@Setter
public class TontineCollectionPackAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "collection_id", nullable = false)
    private Long collectionId;

    @Column(name = "member_pack_id", nullable = false)
    private Long memberPackId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
}
