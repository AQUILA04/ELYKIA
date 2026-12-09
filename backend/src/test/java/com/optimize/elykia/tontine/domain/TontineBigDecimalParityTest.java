package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.service.ParameterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

/**
 * Lot 3 — Invariant K21 : vérifie l'exactitude BigDecimal (scale 2, HALF_UP) et la parité à 0 franc
 * avec les règles métier historiques (part société V3, solde prévisionnel, reliquat commande,
 * complément de solde, dérogation part société).
 */
@ExtendWith(MockitoExtension.class)
class TontineBigDecimalParityTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-09-15T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private ParameterService parameterService;

    private V3TontineAllocationPolicy policy;
    private TontineProjectedBalanceCalculator projectedCalculator;

    @BeforeEach
    void setUp() {
        TontineAmountHistoryHelper helper = new TontineAmountHistoryHelper(parameterService);
        policy = new V3TontineAllocationPolicy(helper);
        projectedCalculator = new TontineProjectedBalanceCalculator(helper, FIXED_CLOCK);
        lenient().when(parameterService.isEnabled(any())).thenReturn(false);
    }

    @Test
    void moneyHelper_eliminatesClassicFloatingPointDrift() {
        BigDecimal sum = TontineMoney.ZERO;
        for (int i = 0; i < 31; i++) {
            sum = TontineMoney.add(sum, new BigDecimal("333.33"));
        }
        assertEquals(new BigDecimal("10333.23"), sum);
        assertEquals(new BigDecimal("0.30"), TontineMoney.add(new BigDecimal("0.10"), new BigDecimal("0.20")));
    }

    @Test
    void v3BigDecimal_matchesLegacyDoubleExactlyAcrossTenMonthsAndStakeChange() {
        TontineSession session = new TontineSession();
        session.setId(1L);
        session.setYear(2026);
        session.setStartDate(LocalDate.of(2026, 2, 1));
        session.setEndDate(LocalDate.of(2026, 11, 30));
        session.setStatus(TontineSessionStatus.ACTIVE);

        TontineMember member = new TontineMember();
        member.setId(10L);
        member.setTontineSession(session);
        member.setAmount(TontineMoney.of(1000.0));
        member.setRegistrationDate(LocalDateTime.of(2026, 2, 1, 8, 0));

        // Changement de mise en juin : 500 -> 1000
        TontineMemberAmountHistory h1 = new TontineMemberAmountHistory();
        h1.setTontineMember(member);
        h1.setAmount(TontineMoney.of(500.0));
        h1.setStartDate(LocalDate.of(2026, 2, 1));
        h1.setEndDate(LocalDate.of(2026, 5, 31));
        TontineMemberAmountHistory h2 = new TontineMemberAmountHistory();
        h2.setTontineMember(member);
        h2.setAmount(TontineMoney.of(1000.0));
        h2.setStartDate(LocalDate.of(2026, 6, 1));
        member.setAmountHistory(List.of(h1, h2));

        List<TontineCollection> collections = new ArrayList<>();
        long id = 1L;
        // Février à mai : 4 mois × 30 jours × 500 F = 60 000 F (4 parts × 500 = 2 000 F)
        for (int month = 2; month <= 5; month++) {
            collections.add(col(id++, member, LocalDate.of(2026, month, 15), 15_000.0, false));
        }
        // Juin à novembre : 6 mois × 31 jours × 1000 F = 186 000 F (6 parts × 1000 = 6 000 F)
        for (int month = 6; month <= 11; month++) {
            collections.add(col(id++, member, LocalDate.of(2026, month, 10), 31_000.0, false));
        }
        // Complément de solde (exempt de part société) : 5 000 F
        collections.add(col(id++, member, LocalDate.of(2026, 11, 25), 5_000.0, true));

        policy.recalculateMemberFromCollections(member, collections);

        BigDecimal gross = TontineMoney.of(member.getTotalContribution());
        BigDecimal share = TontineMoney.of(member.getSocietyShare());
        BigDecimal available = TontineMoney.of(member.getAvailableContribution());

        assertEquals(new BigDecimal("251000.00"), gross);
        assertEquals(new BigDecimal("8000.00"), share);
        assertEquals(new BigDecimal("243000.00"), available);
        // Équation de conservation stricte : brut = part société + disponible (écart = 0)
        assertEquals(0, gross.subtract(share).subtract(available).compareTo(BigDecimal.ZERO));
    }

    @Test
    void v3Override_andOrderBalance_preserveExactBigDecimalConservation() {
        TontineSession session = new TontineSession();
        session.setYear(2026);
        session.setStartDate(LocalDate.of(2026, 2, 1));
        session.setEndDate(LocalDate.of(2026, 11, 30));

        TontineMember member = new TontineMember();
        member.setId(22L);
        member.setTontineSession(session);
        member.setAmount(TontineMoney.of(1000.0));
        member.setRegistrationDate(LocalDateTime.of(2026, 2, 1, 9, 0));
        member.setSocietyShareOverride(TontineMoney.of(4_500.0));
        member.setSocietyShareLocked(true);

        List<TontineCollection> collections = List.of(
                col(1L, member, LocalDate.of(2026, 2, 10), 30_000.0, false),
                col(2L, member, LocalDate.of(2026, 3, 10), 30_000.0, false),
                col(3L, member, LocalDate.of(2026, 4, 10), 30_000.0, false),
                col(4L, member, LocalDate.of(2026, 5, 10), 30_000.0, false),
                col(5L, member, LocalDate.of(2026, 6, 10), 30_000.0, false)
        );
        policy.recalculateMemberFromCollections(member, collections);

        // K7 : la dérogation (4 500) survit au recalcul même avec 5 mois cotisés (part calculée = 5 000)
        assertEquals(new BigDecimal("5000.00"), TontineMoney.of(member.getSocietyShareComputed()));
        assertEquals(new BigDecimal("4500.00"), TontineMoney.of(member.getSocietyShare()));
        assertEquals(new BigDecimal("145500.00"), TontineMoney.of(member.getAvailableContribution()));

        // Plafond commande et reliquat exacts
        TontineOrderBalance beforeDelivery = TontineOrderBalance.of(
                member.getAvailableContribution(), TontineMoney.of(140_250.0), false);
        assertEquals(0.0, beforeDelivery.amountDue(), 0.0);
        assertEquals(5_250.0, beforeDelivery.refundableBalance(), 0.0);

        double projected = projectedCalculator.project(member);
        assertTrue(projected >= TontineMoney.toDouble(member.getAvailableContribution()));
    }

    private static TontineCollection col(Long id, TontineMember member, LocalDate date, double amount, boolean topUp) {
        TontineCollection c = new TontineCollection();
        c.setId(id);
        c.setTontineMember(member);
        c.setAmount(TontineMoney.of(amount));
        c.setCollectionDate(date.atStartOfDay());
        c.setCotisationDate(date);
        c.setReceivedOn(date);
        c.setContributionMonth(date.withDayOfMonth(1));
        c.setState(State.ENABLED);
        c.setAdvanceToNextMonth(false);
        c.setBalanceTopUp(topUp);
        return c;
    }
}
