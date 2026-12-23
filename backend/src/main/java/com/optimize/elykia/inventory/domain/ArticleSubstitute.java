package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "article_substitute",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_article_substitute",
                columnNames = {"article_id", "substitute_article_id"}))
@Getter
@Setter
@NoArgsConstructor
public class ArticleSubstitute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false)
    private Articles article;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "substitute_article_id", nullable = false)
    private Articles substituteArticle;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    public ArticleSubstitute(Articles article, Articles substituteArticle, int sortOrder) {
        this.article = article;
        this.substituteArticle = substituteArticle;
        this.sortOrder = sortOrder;
    }
}
