package com.optimize.common.securities.security.agency;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Dit quelles requêtes d'un profil global exigent une agence de travail choisie.
 * Toute écriture l'exige, sauf la gestion des comptes et des agences (sinon on ne
 * pourrait plus créer la première agence) et les consultations envoyées en POST.
 */
final class AgencyWriteRoutes {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private static final List<String> WITHOUT_AGENCY = List.of(
            "/api/v1/users",
            "/api/v1/profils",
            "/api/v1/permissions",
            "/api/v1/agencies",
            "/api/v1/ai",
            "/api/v1/app-notifications",
            "/api/v1/admin/company",
            "/api/v2/mobile/activity-logs");

    private static final Pattern CONSULTATION = Pattern.compile(
            "/(elasticsearch(/enabled)?|search|export|list-summary|download-selected|simulate"
                    + "|check-missing-photos|([a-z]+-)?preview|read|read-all)/?$");

    private AgencyWriteRoutes() {
    }

    static boolean requiresChosenAgency(String method, String path) {
        if (method == null || READ_METHODS.contains(method)) {
            return false;
        }
        boolean exempt = WITHOUT_AGENCY.stream()
                .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + "/"));
        return !exempt && !CONSULTATION.matcher(path).find();
    }
}
