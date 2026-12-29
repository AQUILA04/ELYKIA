package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.domain.CommercialCashCategory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ventile un versement du jour le plus ancien au plus récent,
 * et dans chaque jour : crédit, tontine, adhésions, contrôle terrain.
 * Le reste est un surplus.
 */
public final class DepositAllocator {

    public static final List<CommercialCashCategory> ORDER = List.of(
            CommercialCashCategory.CREDIT,
            CommercialCashCategory.TONTINE,
            CommercialCashCategory.ADHESION,
            CommercialCashCategory.TONTINE_MEMBERSHIP_FEE,
            CommercialCashCategory.FIELD_CONTROL);

    public record Slice(LocalDate date, CommercialCashCategory category, BigDecimal remaining) {
    }

    public record Line(LocalDate date, CommercialCashCategory category, BigDecimal amount) {
    }

    public record Proposal(List<Line> lines, BigDecimal surplus) {
    }

    private DepositAllocator() {
    }

    public static Proposal propose(List<Slice> open, BigDecimal payment) {
        BigDecimal left = CommercialCashDayBalances.scale(payment);
        if (left.signum() < 0) {
            throw new CustomValidationException("Le montant compté est invalide.");
        }
        List<Line> lines = new ArrayList<>();
        for (Slice slice : ordered(open)) {
            if (left.signum() == 0) {
                break;
            }
            BigDecimal take = slice.remaining().min(left);
            if (take.signum() > 0) {
                lines.add(new Line(slice.date(), slice.category(), take));
                left = left.subtract(take);
            }
        }
        return new Proposal(List.copyOf(lines), left);
    }

    public static Proposal accept(List<Slice> open, List<Line> requested, BigDecimal payment) {
        BigDecimal counted = CommercialCashDayBalances.scale(payment);
        if (requested == null || requested.isEmpty()) {
            return propose(open, counted);
        }
        List<Slice> slices = ordered(open);
        BigDecimal allocated = BigDecimal.ZERO.setScale(2);
        List<Line> lines = new ArrayList<>();
        for (Line line : requested) {
            BigDecimal amount = CommercialCashDayBalances.scale(line.amount());
            if (amount.signum() == 0) {
                continue;
            }
            if (amount.signum() < 0 || line.date() == null || line.category() == null) {
                throw new CustomValidationException("Une ligne de ventilation est incomplète.");
            }
            Slice slice = slices.stream()
                    .filter(candidate -> candidate.date().equals(line.date()) && candidate.category() == line.category())
                    .findFirst()
                    .orElseThrow(() -> new CustomValidationException(
                            "La ventilation ne correspond pas à un jour encore ouvert."));
            BigDecimal already = lines.stream()
                    .filter(chosen -> chosen.date().equals(line.date()) && chosen.category() == line.category())
                    .map(Line::amount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (already.add(amount).compareTo(slice.remaining()) > 0) {
                throw new CustomValidationException("Le montant ventilé dépasse le reste de cette journée.");
            }
            lines.add(new Line(line.date(), line.category(), amount));
            allocated = allocated.add(amount);
        }
        if (allocated.compareTo(counted) > 0) {
            throw new CustomValidationException("Le total ventilé dépasse le montant compté.");
        }
        return new Proposal(List.copyOf(lines), counted.subtract(allocated));
    }

    private static List<Slice> ordered(List<Slice> open) {
        if (open == null) {
            return List.of();
        }
        return open.stream()
                .filter(slice -> slice != null && slice.remaining() != null && slice.remaining().signum() > 0)
                .map(slice -> new Slice(slice.date(), slice.category(), CommercialCashDayBalances.scale(slice.remaining())))
                .sorted(Comparator.comparing(Slice::date).thenComparingInt(slice -> ORDER.indexOf(slice.category())))
                .toList();
    }
}
