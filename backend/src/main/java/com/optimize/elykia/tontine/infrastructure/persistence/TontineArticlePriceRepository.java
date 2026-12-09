package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineArticlePrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TontineArticlePriceRepository extends JpaRepository<TontineArticlePrice, Long> {
    Optional<TontineArticlePrice> findFirstByArticleIdAndAgencyIdAndActiveTrueOrderByUpdatedAtDesc(
            Long articleId, Long agencyId);

    Optional<TontineArticlePrice> findFirstByArticleIdAndAgencyIdIsNullAndActiveTrueOrderByUpdatedAtDesc(
            Long articleId);

    List<TontineArticlePrice> findByActiveTrueOrderByArticleIdAsc();
}
