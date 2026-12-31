package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Article retenu pour un poste d'un pack suivi. Une ligne par poste, écrite au rattachement du pack. */
@Entity
@Table(name = "tontine_member_pack_choice", uniqueConstraints = {
        @UniqueConstraint(name = "uq_tontine_member_pack_choice",
                columnNames = {"tontine_member_pack_id", "tontine_pack_item_id"})
})
@Getter
@Setter
public class TontineMemberPackChoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tontine_member_pack_id", nullable = false)
    private Long tontineMemberPackId;

    @Column(name = "tontine_pack_item_id", nullable = false)
    private Long tontinePackItemId;

    @Column(name = "chosen_article_id", nullable = false)
    private Long chosenArticleId;

    @Column(name = "chosen_article_name", nullable = false, length = 255)
    private String chosenArticleName;

    /** Vrai si l'utilisateur a choisi ou confirmé l'article, ou s'il diffère du défaut. */
    @Column(name = "customized", nullable = false)
    private boolean customized;

    @Column(name = "chosen_at", nullable = false)
    private LocalDateTime chosenAt;

    @Column(name = "chosen_by", nullable = false, length = 120)
    private String chosenBy;
}
