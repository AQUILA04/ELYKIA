package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.sale.domain.Credit;

/**
 * Règles financières d'une vente à crédit d'un commercial.
 * <ul>
 *   <li>Une vente à crédit se recouvre en 30 jours au plus : la mise journalière est au moins
 *       ⌈(total − acompte) ÷ 30⌉. Une mise plus forte (durée plus courte) est permise.</li>
 *   <li>Le prix vient du stock du commercial (couche FIFO ou catalogue selon {@code CREDIT_SALE_PRICE_SOURCE}) ;
 *       un total imprimé par le téléphone qui diffère du total serveur est refusé (stock à resynchroniser).</li>
 * </ul>
 */
public final class DistributionTerms {

    public static final int MAX_RECOVERY_DAYS = 30;
    private static final double MONEY_EPSILON = 1.0;

    private DistributionTerms() {
    }

    /** Mise journalière minimale pour solder la vente en 30 jours. */
    public static double minimumDailyStake(double totalAmount, double advance) {
        double remaining = Math.max(0.0, totalAmount - Math.max(0.0, advance));
        return Math.ceil(remaining / MAX_RECOVERY_DAYS);
    }

    public static void assertConsistent(Credit credit) {
        double total = credit.getTotalAmount() != null ? credit.getTotalAmount() : 0.0;
        if (credit.isMobileFinancialTermsLocked()) {
            Double serverTotal = credit.getTotalAmountByCalcul();
            if (serverTotal != null && Math.abs(serverTotal - total) > MONEY_EPSILON) {
                throw new CustomValidationException(String.format(
                        "Le total de la vente (%,.0f F) ne correspond pas au prix du stock (%,.0f F). "
                                + "Synchronisez le stock du téléphone puis refaites la vente.", total, serverTotal));
            }
        }
        double advance = credit.getAdvance() != null ? credit.getAdvance() : 0.0;
        double minimum = minimumDailyStake(total, advance);
        double stake = credit.getDailyStake() != null ? credit.getDailyStake() : 0.0;
        if (minimum > 0 && stake + 0.5 < minimum) {
            throw new CustomValidationException(String.format(
                    "La mise journalière (%,.0f F) est trop faible : %,.0f F au minimum pour solder en %d jours.",
                    stake, minimum, MAX_RECOVERY_DAYS));
        }
    }
}
