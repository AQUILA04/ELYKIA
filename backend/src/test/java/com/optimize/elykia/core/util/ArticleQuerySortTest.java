package com.optimize.elykia.core.util;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArticleQuerySortTest {

    @Test
    void mapsCommercialNameToTypeMarqueModelAndId() {
        Pageable translated = ArticleQuerySort.toEntityPageable(
                PageRequest.of(1, 20, Sort.by(Sort.Direction.ASC, "commercialName")));

        assertEquals(1, translated.getPageNumber());
        assertEquals(20, translated.getPageSize());
        assertEquals(List.of("type", "marque", "model", "id"),
                translated.getSort().stream().map(Sort.Order::getProperty).toList());
        assertTrue(translated.getSort().stream().allMatch(order -> order.getDirection() == Sort.Direction.ASC));
    }

    @Test
    void mapsStatusAliasToStateAndKeepsARealColumn() {
        Sort translated = ArticleQuerySort.translate(
                Sort.by(Sort.Order.desc("status"), Sort.Order.asc("name")));

        List<Sort.Order> orders = translated.stream().toList();
        assertEquals("state", orders.get(0).getProperty());
        assertEquals(Sort.Direction.DESC, orders.get(0).getDirection());
        assertEquals("name", orders.get(1).getProperty());
        assertEquals(Sort.Direction.ASC, orders.get(1).getDirection());
    }

    @Test
    void rejectsASortPropertyThatIsNotAColumn() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> ArticleQuerySort.translate(Sort.by("photoUrl")));

        assertEquals(400, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("photoUrl"));
    }

    @Test
    void leavesAnUnsortedPageUntouched() {
        Pageable original = PageRequest.of(0, 10);
        assertEquals(original, ArticleQuerySort.toEntityPageable(original));
    }
}
