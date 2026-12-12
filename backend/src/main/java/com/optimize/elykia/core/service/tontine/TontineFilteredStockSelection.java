package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Commandes du filtre encore sans demande de stock active. */
public final class TontineFilteredStockSelection {

    public static final int MAX_ORDERS = 2000;

    private TontineFilteredStockSelection() {
    }

    public static List<Long> eligible(List<Long> matchedIds, Collection<Long> alreadyLinked) {
        Set<Long> linked = alreadyLinked == null ? Set.of() : new HashSet<>(alreadyLinked);
        List<Long> eligible = new ArrayList<>();
        if (matchedIds != null) {
            for (Long id : matchedIds) {
                if (id != null && !linked.contains(id)) {
                    eligible.add(id);
                }
            }
        }
        if (eligible.size() > MAX_ORDERS) {
            throw new CustomValidationException(
                    "Trop de commandes pour une seule demande. Affinez le commercial ou la date.");
        }
        return List.copyOf(eligible);
    }
}
