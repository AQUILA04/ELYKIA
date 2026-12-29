package com.optimize.elykia.client.repository.spec;

import com.optimize.elykia.client.entity.Client;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Matching d'un commercial sur tous les rôles collector du client
 * (crédit, tontine, agence, recouvrement).
 */
public final class ClientCommercialPredicates {

    public static final String[] COLLECTOR_FIELDS = {
            "creditCommercialUsername", "tontineCommercialUsername",
            "agencyCommercialUsername", "recoveryCommercialUsername"
    };

    public static final String ANY_EQUALS_C_USERNAME =
            "(c.creditCommercialUsername = :username OR c.tontineCommercialUsername = :username"
                    + " OR c.agencyCommercialUsername = :username OR c.recoveryCommercialUsername = :username)";

    public static final String ANY_EQUALS_C_COLLECTOR =
            "(c.creditCommercialUsername = :collector OR c.tontineCommercialUsername = :collector"
                    + " OR c.agencyCommercialUsername = :collector OR c.recoveryCommercialUsername = :collector)";

    public static final String ANY_EQUALS_C_COMMERCIAL =
            "(c.creditCommercialUsername = :commercial OR c.tontineCommercialUsername = :commercial"
                    + " OR c.agencyCommercialUsername = :commercial OR c.recoveryCommercialUsername = :commercial)";

    private ClientCommercialPredicates() {
    }

    public static boolean matches(String username, String collector, String tontineCollector,
            String agencyCollector, String recoveryCollector) {
        return matches(username, collector, tontineCollector, agencyCollector, recoveryCollector, null);
    }

    public static boolean matches(String username, String collector, String tontineCollector,
            String agencyCollector, String recoveryCollector, String collectorType) {
        if (username == null || username.isBlank()) {
            return true;
        }
        if ("CREDIT".equalsIgnoreCase(collectorType)) {
            return username.equals(collector);
        }
        if ("TONTINE".equalsIgnoreCase(collectorType)) {
            return username.equals(tontineCollector);
        }
        return username.equals(collector)
                || username.equals(tontineCollector)
                || username.equals(agencyCollector)
                || username.equals(recoveryCollector);
    }

    public static Predicate collectorEquals(Root<Client> root, CriteriaBuilder cb, String username, String collectorType) {
        if ("CREDIT".equalsIgnoreCase(collectorType)) {
            return cb.equal(root.get("creditCommercialUsername"), username);
        }
        if ("TONTINE".equalsIgnoreCase(collectorType)) {
            return cb.equal(root.get("tontineCommercialUsername"), username);
        }
        return anyCollectorEquals(root, cb, username);
    }

    public static Predicate anyCollectorEquals(Root<Client> root, CriteriaBuilder cb, String username) {
        return cb.or(
                cb.equal(root.get("creditCommercialUsername"), username),
                cb.equal(root.get("tontineCommercialUsername"), username),
                cb.equal(root.get("agencyCommercialUsername"), username),
                cb.equal(root.get("recoveryCommercialUsername"), username));
    }

    public static Predicate anyCollectorLikeIgnoreCase(Root<Client> root, CriteriaBuilder cb, String value) {
        String pattern = "%" + value.trim().toLowerCase() + "%";
        return cb.or(
                cb.like(cb.lower(root.get("creditCommercialUsername")), pattern),
                cb.like(cb.lower(root.get("tontineCommercialUsername")), pattern),
                cb.like(cb.lower(root.get("agencyCommercialUsername")), pattern),
                cb.like(cb.lower(root.get("recoveryCommercialUsername")), pattern));
    }
}
