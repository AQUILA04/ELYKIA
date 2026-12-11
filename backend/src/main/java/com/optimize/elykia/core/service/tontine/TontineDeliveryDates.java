package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Date de livraison d'une commande tontine : obligatoire à la création, jamais dans le passé,
 * et la remise (ainsi que le complément de solde) n'est possible que ce jour-là.
 */
public final class TontineDeliveryDates {

    private static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private TontineDeliveryDates() {
    }

    public static void requireOrderDate(LocalDate planned, LocalDate today) {
        if (planned == null) {
            throw new CustomValidationException("La date de livraison est obligatoire.");
        }
        if (planned.isBefore(today)) {
            throw new CustomValidationException(
                    "La date de livraison ne peut pas être dans le passé. Choisissez aujourd'hui ou un jour à venir.");
        }
    }

    public static void requireHandoverDay(LocalDate planned, LocalDate today) {
        if (planned == null) {
            throw new CustomValidationException(
                    "Cette commande n'a pas de date de livraison. Indiquez la date du jour pour remettre les articles aujourd'hui.");
        }
        if (planned.isAfter(today)) {
            throw new CustomValidationException(
                    "La remise n'est possible que le " + planned.format(FR) + ".");
        }
        if (planned.isBefore(today)) {
            throw new CustomValidationException(
                    "La date de livraison (" + planned.format(FR)
                            + ") est passée. Modifiez la commande pour la reporter à aujourd'hui, puis remettez les articles.");
        }
    }

    /** Jour métier de la collecte : la date d'opération transmise si elle n'est pas dans le futur, sinon aujourd'hui. */
    public static LocalDate collectionDay(java.time.LocalDateTime operationDate, LocalDate today) {
        if (operationDate == null) {
            return today;
        }
        LocalDate day = operationDate.toLocalDate();
        if (day.isAfter(today)) {
            return today;
        }
        return day;
    }
}
