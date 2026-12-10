package com.optimize.elykia.core.service.store;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import org.hibernate.query.sqm.PathElementException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Reproduit le 500 de production : {@code sort=commercialName} sur {@code Articles}.
 * Le getter existe, la colonne non. Hibernate lève
 * « Could not resolve attribute 'commercialName' ». Le service et l'endpoint
 * doivent trier sur type, marque, modèle, et refuser un nom inconnu en 400.
 */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@Transactional
class ArticlesCommercialNameSortIntegrationTest extends IntegrationTestSupport {

    private static final String HUILE_AICHA = "ZXQSORT-HUILE-AICHA";
    private static final String HUILE_ZETA = "ZXQSORT-HUILE-ZETA";
    private static final String RIZ = "ZXQSORT-RIZ";

    @Autowired
    private ArticlesRepository articlesRepository;

    @Autowired
    private ArticlesService articlesService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void repositorySortOnCommercialNameIsTheProductionError() {
        InvalidDataAccessApiUsageException ex = assertThrows(InvalidDataAccessApiUsageException.class, () ->
                articlesRepository.findByState(
                        State.ENABLED,
                        PageRequest.of(0, 10, Sort.by("commercialName"))));

        assertInstanceOf(PathElementException.class, ex.getCause());
        assertEquals(
                "Could not resolve attribute 'commercialName' of 'com.optimize.elykia.core.entity.article.Articles'",
                ex.getMostSpecificCause().getMessage());
    }

    @Test
    void enabledCatalogueSortsCommercialNameAsTypeMarqueModel() throws Exception {
        persist("000ZxqR", "Bonita", "1Kg", "Sac", RIZ);
        persist("000ZxqH", "Zeta", "1L", "Bouteille", HUILE_ZETA);
        persist("000ZxqH", "Aicha", "5L", "Bidon", HUILE_AICHA);

        List<String> ascending = codes(articlesService.getAllEnabled(
                PageRequest.of(0, 50, Sort.by(Sort.Direction.ASC, "commercialName"))));
        assertEquals(List.of(HUILE_AICHA, HUILE_ZETA, RIZ), ascending);

        List<String> descending = codes(articlesService.getAllEnabled(
                PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "commercialName"))));
        assertEquals(List.of(RIZ, HUILE_ZETA, HUILE_AICHA), descending);

        List<String> searched = codes(articlesService.elasticSearchEnabled(
                "000zxq",
                PageRequest.of(0, 20, Sort.by("commercialName"))));
        assertEquals(List.of(HUILE_AICHA, HUILE_ZETA, RIZ), searched);

        mockMvc.perform(get("/api/v1/articles/enabled")
                        .param("page", "0")
                        .param("size", "50")
                        .param("sort", "commercialName,asc"))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String body = result.getResponse().getContentAsString();
                    int huileAicha = body.indexOf(HUILE_AICHA);
                    int huileZeta = body.indexOf(HUILE_ZETA);
                    int riz = body.indexOf(RIZ);
                    assertTrue(huileAicha >= 0 && huileZeta > huileAicha && riz > huileZeta, body);
                });
    }

    @Test
    void unknownArticleSortIsRejectedWith400() throws Exception {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                articlesService.getAllEnabled(PageRequest.of(0, 10, Sort.by("notAColumn"))));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());

        mockMvc.perform(get("/api/v1/articles/enabled")
                        .param("page", "0")
                        .param("size", "10")
                        .param("sort", "notAColumn,asc"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/articles")
                        .param("sort", "photoUrl,asc"))
                .andExpect(status().isBadRequest());
    }

    private Articles persist(String type, String marque, String model, String name, String code) {
        Articles article = new Articles();
        article.setType(type);
        article.setMarque(marque);
        article.setModel(model);
        article.setName(name);
        article.setCode(code);
        article.setCreatedBy("test");
        article.setStockQuantity(5);
        article.setPurchasePrice(100);
        article.setSellingPrice(150);
        article.setCreditSalePrice(180);
        article.setState(State.ENABLED);
        return articlesRepository.saveAndFlush(article);
    }

    private static List<String> codes(org.springframework.data.domain.Page<Articles> page) {
        return page.getContent().stream()
                .map(Articles::getCode)
                .filter(code -> code != null && code.startsWith("ZXQSORT-"))
                .toList();
    }
}
