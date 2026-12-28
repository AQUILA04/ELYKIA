package com.optimize.elykia.inventory.domain;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * {@code commercialName} est un libellé dérivé, pas une colonne. Un tri HTTP sur ce nom
 * est traduit vers type, marque, modèle, puis id, pour que la pagination reste stable.
 */
public final class ArticlePageSort {

    private ArticlePageSort() {
    }

    public static Pageable rewrite(Pageable pageable) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return pageable;
        }
        Sort rewritten = Sort.unsorted();
        boolean changed = false;
        for (Sort.Order order : pageable.getSort()) {
            if ("commercialName".equals(order.getProperty())) {
                rewritten = rewritten.and(Sort.by(order.getDirection(), "type", "marque", "model", "id"));
                changed = true;
            } else {
                rewritten = rewritten.and(Sort.by(order));
            }
        }
        if (!changed) {
            return pageable;
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), rewritten);
    }
}
