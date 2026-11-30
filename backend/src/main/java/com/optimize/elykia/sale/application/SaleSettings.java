package com.optimize.elykia.sale.application;

import com.optimize.common.securities.service.ParameterService;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Paramètres des ventes (table {@code parameter}, amorcés par {@code application.yml}).
 * Une valeur absente ou illisible retombe sur la valeur par défaut documentée.
 */
@Component
public class SaleSettings {

    public static final String DISTRIBUTION_ORDER_ONLY = "SALE_DISTRIBUTION_ORDER_ONLY";
    public static final String ORDER_STOCK_RESERVATION = "ORDER_STOCK_RESERVATION";
    public static final String CASH_SALE_MIXED_PAYMENT = "CASH_SALE_MIXED_PAYMENT";
    public static final String CASH_SALE_PAYMENT_MODES = "CASH_SALE_PAYMENT_MODES";
    public static final String CASH_SALE_DISCOUNT_MAX_PERCENT = "CASH_SALE_DISCOUNT_MAX_PERCENT";
    public static final String CASH_SALE_ALLOW_BELOW_COST = "CASH_SALE_ALLOW_BELOW_COST";
    public static final String CUSTOMER_EXCHANGE = "SALE_CUSTOMER_EXCHANGE";
    public static final String DAY_CLOSE_TIME = "SALE_DAY_CLOSE_TIME";

    /** Réservation de stock à l'acceptation d'une commande. */
    public enum OrderReservation { NONE, WAREHOUSE, COMMERCIAL }

    private static final LocalTime DEFAULT_CLOSE_TIME = LocalTime.of(21, 0);
    private static final double DEFAULT_DISCOUNT_MAX_PERCENT = 10.0;
    private static final Set<String> DEFAULT_PAYMENT_MODES = Set.of("CASH", "FLOOZ", "MIXX_BY_YAS");

    private final ParameterService parameters;

    public SaleSettings(ParameterService parameters) {
        this.parameters = parameters;
    }

    public boolean distributionOrderOnly() {
        return parameters.isEnabled(DISTRIBUTION_ORDER_ONLY);
    }

    public OrderReservation orderReservation() {
        String value = parameters.getValue(ORDER_STOCK_RESERVATION);
        if (value == null || value.isBlank()) {
            return OrderReservation.NONE;
        }
        try {
            return OrderReservation.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return OrderReservation.NONE;
        }
    }

    public boolean mixedPaymentAllowed() {
        String value = parameters.getValue(CASH_SALE_MIXED_PAYMENT);
        return value == null || Boolean.parseBoolean(value.trim());
    }

    public Set<String> paymentModes() {
        String value = parameters.getValue(CASH_SALE_PAYMENT_MODES);
        if (value == null || value.isBlank()) {
            return DEFAULT_PAYMENT_MODES;
        }
        Set<String> modes = Arrays.stream(value.split(","))
                .map(mode -> mode.trim().toUpperCase(Locale.ROOT))
                .filter(mode -> !mode.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return modes.isEmpty() ? DEFAULT_PAYMENT_MODES : modes;
    }

    public double discountMaxPercent() {
        String value = parameters.getValue(CASH_SALE_DISCOUNT_MAX_PERCENT);
        if (value == null || value.isBlank()) {
            return DEFAULT_DISCOUNT_MAX_PERCENT;
        }
        try {
            return Math.max(0.0, Math.min(100.0, Double.parseDouble(value.trim().replace(',', '.'))));
        } catch (NumberFormatException ex) {
            return DEFAULT_DISCOUNT_MAX_PERCENT;
        }
    }

    public boolean allowBelowCost() {
        return parameters.isEnabled(CASH_SALE_ALLOW_BELOW_COST);
    }

    public boolean customerExchangeEnabled() {
        return parameters.isEnabled(CUSTOMER_EXCHANGE);
    }

    public LocalTime dayCloseTime() {
        String value = parameters.getValue(DAY_CLOSE_TIME);
        if (value == null || value.isBlank()) {
            return DEFAULT_CLOSE_TIME;
        }
        try {
            return LocalTime.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return DEFAULT_CLOSE_TIME;
        }
    }
}
