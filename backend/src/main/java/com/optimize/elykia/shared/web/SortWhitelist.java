package com.optimize.elykia.shared.web;

import com.optimize.common.entities.exception.CustomValidationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Garde-fou de tri sur liste blanche pour les endpoints paginés (§10.6).
 * Toute propriété inconnue lève une {@link CustomValidationException} (HTTP 400).
 * Supporte également le renommage vers la colonne/propriété JPA ou SQL réelle.
 */
public final class SortWhitelist {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private final Map<String, String> allowedMappings;

    private SortWhitelist(Map<String, String> allowedMappings) {
        this.allowedMappings = Map.copyOf(allowedMappings);
    }

    public static SortWhitelist of(String... properties) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String prop : properties) {
            map.put(prop, prop);
        }
        return new SortWhitelist(map);
    }

    public static SortWhitelist mapped(Map<String, String> apiToTarget) {
        return new SortWhitelist(apiToTarget);
    }

    public Pageable apply(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(0, DEFAULT_PAGE_SIZE);
        }
        int page = Math.max(0, pageable.getPageNumber());
        int size = pageable.getPageSize();
        if (size <= 0) {
            size = DEFAULT_PAGE_SIZE;
        } else if (size > MAX_PAGE_SIZE) {
            size = MAX_PAGE_SIZE;
        }
        Sort sort = pageable.getSort();
        if (sort.isUnsorted()) {
            return PageRequest.of(page, size);
        }
        List<Sort.Order> mappedOrders = new ArrayList<>();
        for (Sort.Order order : sort) {
            String property = order.getProperty();
            String target = allowedMappings.get(property);
            if (target == null) {
                throw new CustomValidationException(
                        "Critère de tri non autorisé : '" + property + "'. Valeurs autorisées : "
                                + String.join(", ", allowedMappings.keySet()));
            }
            mappedOrders.add(new Sort.Order(order.getDirection(), target, order.getNullHandling()));
        }
        return PageRequest.of(page, size, Sort.by(mappedOrders));
    }

    public static SortWhitelist merge(SortWhitelist base, String... extra) {
        Map<String, String> combined = new LinkedHashMap<>(base.allowedMappings);
        Arrays.stream(extra).forEach(p -> combined.put(p, p));
        return new SortWhitelist(combined);
    }
}
