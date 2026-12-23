package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.ArticleSubstitute;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ArticleSubstituteRepository extends JpaRepository<ArticleSubstitute, Long> {

    @Query("""
            SELECT s FROM ArticleSubstitute s
            JOIN FETCH s.substituteArticle sub
            WHERE s.article.id = :articleId
            ORDER BY s.sortOrder ASC, s.id ASC
            """)
    List<ArticleSubstitute> findByArticleIdOrdered(@Param("articleId") Long articleId);

    boolean existsByArticle_IdOrSubstituteArticle_Id(Long articleId, Long substituteArticleId);

    @Modifying
    @Query("DELETE FROM ArticleSubstitute s WHERE s.article.id = :articleId")
    void deleteByArticleId(@Param("articleId") Long articleId);
}
