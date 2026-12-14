package com.optimize.elykia.core.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;

/**
 * Garantit un ordre total pour la pagination OFFSET/LIMIT.
 *
 * <p>Sans ORDER BY unique, PostgreSQL ne garantit pas le même ordre d'une requête à l'autre :
 * en lisant plusieurs petites pages, le mobile reçoit des lignes en double et en perd d'autres
 * (constat : stock tontine local 20 / serveur 75, membres incomplets). On ajoute donc {@code id}
 * comme dernier critère de tri s'il n'y figure pas déjà ; le tri principal reste inchangé.</p>
 */
public final class StablePageable {

    private static final String ID = "id";

    private StablePageable() {
    }

    public static Pageable withIdTieBreaker(Pageable pageable) {
        return withIdTieBreaker(pageable, Sort.Direction.ASC);
    }

    public static Pageable withIdTieBreaker(Pageable pageable, Sort.Direction direction) {
        if (pageable == null || pageable.isUnpaged()) {
            return pageable;
        }
        Sort sort = pageable.getSort();
        for (Sort.Order order : sort) {
            if (ID.equals(order.getProperty())) {
                return pageable;
            }
        }
        List<Sort.Order> orders = new ArrayList<>();
        sort.forEach(orders::add);
        orders.add(new Sort.Order(direction, ID));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
    }
}
