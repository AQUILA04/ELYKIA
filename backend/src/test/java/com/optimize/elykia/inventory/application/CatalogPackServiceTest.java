package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.api.CatalogPackOfferUsage;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackVersionRepository;
import com.optimize.elykia.inventory.web.dto.CatalogPackDtos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogPackServiceTest {

    @Mock private CatalogPackRepository packRepository;
    @Mock private CatalogPackVersionRepository versionRepository;
    @Mock private CatalogPackHistoryRepository historyRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private ObjectProvider<CatalogPackOfferUsage> offerUsage;

    private CatalogPackService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T09:00:00Z"), ZoneOffset.UTC);
        service = new CatalogPackService(
                packRepository, versionRepository, historyRepository, articlesRepository, offerUsage, clock);
    }

    @Test
    void createDraft_rejectsLessThanTwoArticles() {
        var req = new CatalogPackDtos.SaveRequest(
                "PACK-1", "Solo", null, null, null, Set.of(CatalogPackUsage.TONTINE),
                List.of(new CatalogPackDtos.ItemRequest(1L, "UNIT", null, 1, 1)));
        assertThrows(CustomValidationException.class, () -> service.createDraft(req));
    }

    @Test
    void activate_rejectsDisabledArticle() {
        CatalogPack pack = new CatalogPack();
        pack.setId(4L);
        pack.setCode("PACK-OR");
        pack.setName("Pack Or");
        pack.setStatus(CatalogPackStatus.DRAFT);
        pack.setCurrentVersionId(8L);
        pack.getUsages().add(CatalogPackUsage.TONTINE);
        when(packRepository.findById(4L)).thenReturn(Optional.of(pack));

        CatalogPackVersion version = new CatalogPackVersion();
        version.setId(8L);
        version.setCatalogPackId(4L);
        version.setVersionNumber(1);
        CatalogPackItem a = item(10L, "Riz");
        CatalogPackItem b = item(11L, "Huile");
        version.getItems().add(a);
        version.getItems().add(b);
        when(versionRepository.findById(8L)).thenReturn(Optional.of(version));

        Articles rice = article(10L, "Riz", State.ENABLED);
        Articles oil = article(11L, "Huile", State.DISABLED);
        when(articlesRepository.findById(10L)).thenReturn(Optional.of(rice));
        when(articlesRepository.findById(11L)).thenReturn(Optional.of(oil));

        assertThrows(CustomValidationException.class, () -> service.activate(4L));
    }

    private static CatalogPackItem item(Long articleId, String name) {
        CatalogPackItem item = new CatalogPackItem();
        item.setArticleId(articleId);
        item.setArticleName(name);
        item.setQuantity(1);
        return item;
    }

    private static Articles article(Long id, String name, State state) {
        Articles article = new Articles();
        article.setId(id);
        article.setName(name);
        article.setState(state);
        return article;
    }
}
