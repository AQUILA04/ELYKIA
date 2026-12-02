package com.optimize.elykia.finance.api;

/** Point de contrôle affiché avec la clôture des ventes. */
public record AgencyDayCheck(String code, String label, boolean blocking, boolean ok, String detail) {
}
