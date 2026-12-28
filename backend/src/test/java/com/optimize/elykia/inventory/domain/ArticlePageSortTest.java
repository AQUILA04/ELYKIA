package com.optimize.elykia.inventory.domain;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArticlePageSortTest {

    @Test
    void commercialNameSortBecomesCatalogColumnsThenId() {
        var rewritten = ArticlePageSort.rewrite(PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "commercialName")));
        assertEquals("type:ASC,marque:ASC,model:ASC,id:ASC", rewritten.getSort().toString().replace(" ", ""));
    }

    @Test
    void otherSortsStayUnchanged() {
        var original = PageRequest.of(1, 10, Sort.by("name"));
        assertTrue(ArticlePageSort.rewrite(original) == original);
    }
}
