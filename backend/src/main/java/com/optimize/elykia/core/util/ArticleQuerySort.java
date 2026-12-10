package com.optimize.elykia.core.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Traduit un {@link Pageable} reçu de l'API vers des attributs persistés de {@code Articles}.
 *
 * <p>{@code commercialName} est le libellé calculé {@code type + ": " + marque + " " + model}
 * ({@code Articles#getCommercialName()}). Ce n'est pas une colonne : Hibernate refuse
 * {@code ORDER BY commercialName} (« Could not resolve attribute »). Le tri demandé est
 * réécrit sur {@code type}, {@code marque}, {@code model}, puis {@code id} pour stabiliser
 * les pages. {@code status} est l'alias de {@code state}. Tout autre nom est rejeté en 400.
 */
public final class ArticleQuerySort {

    static final String COMMERCIAL_NAME = "commercialName";

    private static final Set<String> PERSISTENT_ATTRIBUTES = Set.of(
            "id",
            "purchasePrice",
            "sellingPrice",
            "creditSalePrice",
            "name",
            "marque",
            "model",
            "type",
            "code",
            "photoObjectKey",
            "stockQuantity",
            "reservedQuantity",
            "reorderPoint",
            "optimalStockLevel",
            "averageMonthlySales",
            "stockTurnoverRate",
            "daysOfStockAvailable",
            "lastRestockDate",
            "category",
            "isSeasonal",
            "packagingType",
            "unitsPerPackage",
            "wholesalePurchasePrice",
            "halfWholesalePurchasePrice",
            "unitsPerHalfPackage",
            "wholesaleSalePrice",
            "halfWholesaleSalePrice",
            "createdBy",
            "createdDate",
            "lastModifiedBy",
            "lastModifiedDate",
            "state");

    private ArticleQuerySort() {
    }

    public static Pageable toEntityPageable(Pageable pageable) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return pageable;
        }
        Sort translated = translate(pageable.getSort());
        if (pageable.isUnpaged()) {
            return Pageable.unpaged(translated);
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), translated);
    }

    public static Sort translate(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return Sort.unsorted();
        }
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : sort) {
            String property = order.getProperty();
            if (property == null || property.isBlank()) {
                throw rejected("vide");
            }
            if (COMMERCIAL_NAME.equals(property)) {
                orders.add(order.withProperty("type"));
                orders.add(order.withProperty("marque"));
                orders.add(order.withProperty("model"));
                orders.add(order.withProperty("id"));
                continue;
            }
            if ("status".equals(property)) {
                orders.add(order.withProperty("state"));
                continue;
            }
            if (!PERSISTENT_ATTRIBUTES.contains(property)) {
                throw rejected(property);
            }
            orders.add(order);
        }
        return Sort.by(orders);
    }

    private static ResponseStatusException rejected(String property) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Le tri « " + display(property) + " » n'existe pas pour un article.");
    }

    private static String display(String property) {
        String oneLine = property.replaceAll("\\s+", " ").trim();
        if (oneLine.length() > 80) {
            return oneLine.substring(0, 80);
        }
        return oneLine;
    }
}
