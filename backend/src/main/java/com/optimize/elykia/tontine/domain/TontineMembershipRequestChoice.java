package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Choix portés par une demande d'adhésion client jusqu'à son acceptation. */
@Entity
@Table(name = "tontine_membership_request_choice", uniqueConstraints = {
        @UniqueConstraint(name = "uq_tontine_membership_request_choice",
                columnNames = {"request_id", "tontine_pack_item_id"})
})
@Getter
@Setter
public class TontineMembershipRequestChoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "tontine_pack_item_id", nullable = false)
    private Long tontinePackItemId;

    @Column(name = "chosen_article_id", nullable = false)
    private Long chosenArticleId;
}
