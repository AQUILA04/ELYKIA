package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Arithmétique monétaire exacte ({@link BigDecimal}, échelle 2, {@link RoundingMode#HALF_UP}) pour le module Tontine.
 */
public final class TontineMoney {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, ROUNDING);

    private TontineMoney() {
    }

    public static BigDecimal of(BigDecimal value) {
        if (value == null) {
            return ZERO;
        }
        return value.setScale(SCALE, ROUNDING);
    }

    public static BigDecimal of(Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return ZERO;
        }
        return BigDecimal.valueOf(value).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal of(long value) {
        return BigDecimal.valueOf(value).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal add(BigDecimal a, BigDecimal b) {
        return of(a).add(of(b)).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal subtract(BigDecimal a, BigDecimal b) {
        return of(a).subtract(of(b)).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal maxZero(BigDecimal value) {
        BigDecimal scaled = of(value);
        return scaled.signum() < 0 ? ZERO : scaled;
    }

    public static BigDecimal max(BigDecimal a, BigDecimal b) {
        BigDecimal left = of(a);
        BigDecimal right = of(b);
        return left.compareTo(right) >= 0 ? left : right;
    }

    public static BigDecimal min(BigDecimal a, BigDecimal b) {
        BigDecimal left = of(a);
        BigDecimal right = of(b);
        return left.compareTo(right) <= 0 ? left : right;
    }

    public static BigDecimal multiply(BigDecimal value, int factor) {
        return of(value).multiply(BigDecimal.valueOf(factor)).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal multiply(BigDecimal a, BigDecimal b) {
        return of(a).multiply(of(b)).setScale(SCALE, ROUNDING);
    }

    public static boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    public static boolean exceeds(BigDecimal amount, BigDecimal ceiling) {
        return of(amount).compareTo(of(ceiling)) > 0;
    }

    public static boolean equalsExact(BigDecimal left, BigDecimal right) {
        return of(left).compareTo(of(right)) == 0;
    }

    public static double toDouble(BigDecimal value) {
        return of(value).doubleValue();
    }

    /** Montant d'un DTO encore en {@code Double} : {@code null} vaut 0. */
    public static double toDouble(Double value) {
        return value == null || value.isNaN() || value.isInfinite() ? 0.0 : value;
    }

    /** Conversion vers un DTO {@code Double} en gardant {@code null} (montant absent). */
    public static Double toNullableDouble(BigDecimal value) {
        return value == null ? null : of(value).doubleValue();
    }

    /** Conversion d'un DTO {@code Double} vers l'entité en gardant {@code null}. */
    public static BigDecimal ofNullable(Double value) {
        return value == null ? null : of(value);
    }

    /** Nombre entier de mises contenues dans un montant (division entière, arrondi vers le bas). */
    public static int wholeUnits(BigDecimal amount, BigDecimal unit) {
        if (!isPositive(unit) || amount == null) {
            return 0;
        }
        return of(amount).divide(of(unit), 0, RoundingMode.FLOOR).intValue();
    }

    public static BigDecimal sum(java.util.Collection<BigDecimal> values) {
        BigDecimal total = ZERO;
        if (values != null) {
            for (BigDecimal value : values) {
                total = add(total, value);
            }
        }
        return total;
    }

    public static String formatFcfa(BigDecimal value) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMaximumFractionDigits(0);
        format.setMinimumFractionDigits(0);
        return format.format(of(value).setScale(0, ROUNDING)).replace('\u202f', ' ').replace('\u00a0', ' ');
    }
}
