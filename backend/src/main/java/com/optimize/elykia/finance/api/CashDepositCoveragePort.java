package com.optimize.elykia.finance.api;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/** Lecture seule : quelle part d'un encaissement terrain n'est pas encore versée à la caisse. */
public interface CashDepositCoveragePort {

    /**
     * @param ledgerKeys clés d'idempotence du registre « à verser »
     * @return part non versée, entre 0 et 1, de la journée et de la catégorie de chaque clé connue ;
     *         une clé absente du registre n'a rien à verser
     */
    Map<String, BigDecimal> undepositedShares(Collection<String> ledgerKeys);
}
