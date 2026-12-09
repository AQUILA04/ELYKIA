package com.optimize.elykia.carnet.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.carnet.web.dto.CarnetEcartBulkResultDto;
import com.optimize.elykia.carnet.web.dto.CarnetEcartOutcomeDto;
import com.optimize.elykia.carnet.domain.CarnetEcartCreditAlignment;
import com.optimize.elykia.carnet.domain.CarnetEcartDecision;
import com.optimize.elykia.sale.domain.DebtDocument;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditFieldControl;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberFieldControl;
import com.optimize.elykia.tontine.domain.TontineMemberFieldControlLine;
import com.optimize.elykia.sale.domain.CarnetEcartAlignmentAction;
import com.optimize.elykia.shared.carnet.CarnetEcartDirection;
import com.optimize.elykia.shared.carnet.CarnetEcartDomain;
import com.optimize.elykia.shared.carnet.CarnetEcartStatus;
import com.optimize.elykia.sale.domain.FieldControlStatus;
import com.optimize.elykia.tontine.application.TontineService.FieldControlTontinePosting;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.carnet.infrastructure.persistence.CarnetEcartCreditAlignmentRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.CarnetEcartDecisionRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditFieldControlRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberFieldControlRepository;
import com.optimize.elykia.sale.application.DebtService;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.shared.security.UserProfilConstant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CarnetEcartDecisionServiceTest {

    @Mock private CarnetEcartDecisionRepository decisionRepository;
    @Mock private CarnetEcartCreditAlignmentRepository alignmentRepository;
    @Mock private CreditFieldControlRepository creditFieldControlRepository;
    @Mock private TontineMemberFieldControlRepository tontineFieldControlRepository;
    @Mock private CreditRecoveryUseCase creditRecoveryUseCase;
    @Mock private TontineService tontineService;
    @Mock private DebtService debtService;
    @Mock private UserService userService;
    @Mock private PlatformTransactionManager transactionManager;

    private CarnetEcartDecisionService service;

    @BeforeEach
    void setUp() {
        service = new CarnetEcartDecisionService(
                decisionRepository,
                alignmentRepository,
                creditFieldControlRepository,
                tontineFieldControlRepository,
                creditRecoveryUseCase,
                tontineService,
                debtService,
                userService,
                transactionManager,
                java.time.Clock.systemDefaultZone());
        User user = org.mockito.Mockito.mock(User.class);
        lenient().when(user.getUsername()).thenReturn("com");
        lenient().when(user.is(UserProfilConstant.PROMOTER)).thenReturn(true);
        lenient().when(user.is(UserProfilConstant.ADMIN)).thenReturn(false);
        lenient().when(user.is(UserProfilConstant.GESTIONNAIRE)).thenReturn(false);
        lenient().when(user.is(UserProfilConstant.SU)).thenReturn(false);
        lenient().when(userService.getCurrentUser()).thenReturn(user);
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
    }

    @Test
    void accept_inverseCreditCancelsTheLastRecoveryWhenItMatchesTheGap() {
        stubCreditControl(-500d);
        CreditTimeline last = new CreditTimeline();
        last.setId(40L);
        last.setAmount(500d);
        last.setReference("REC-LAST");
        last.setCollector("com");
        last.setAccountingDate(LocalDate.of(2026, 11, 20));
        when(creditRecoveryUseCase.listActiveRecoveriesNewestFirst(3L)).thenReturn(List.of(last));
        when(decisionRepository.save(any())).thenAnswer(invocation -> {
            CarnetEcartDecision decision = invocation.getArgument(0);
            decision.setId(200L);
            return decision;
        });
        when(alignmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarnetEcartBulkResultDto result = service.accept(List.of("CREDIT|7"));

        assertEquals(1, result.getSucceeded().size());
        assertTrue(result.getIgnored().isEmpty());
        verify(creditRecoveryUseCase).cancelRecovery(40L);
        verify(creditRecoveryUseCase, never()).recordAlignmentRecovery(anyLong(), anyDouble(), any(), any());
        verify(debtService, never()).createFieldControlShortage(any(), any(), any(Double.class), any(), any(), any());
        ArgumentCaptor<CarnetEcartDecision> captor = ArgumentCaptor.forClass(CarnetEcartDecision.class);
        verify(decisionRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertEquals(CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK, captor.getValue().getDirection());
        assertEquals(CarnetEcartStatus.ACCEPTED, captor.getValue().getStatus());
    }

    @Test
    void accept_inverseCreditCancelsSeveralRecoveriesAndRerecordsTheOverflow() {
        stubCreditControl(-700d);
        CreditTimeline newest = new CreditTimeline();
        newest.setId(41L);
        newest.setAmount(500d);
        newest.setReference("REC-A");
        newest.setCollector("com");
        newest.setAccountingDate(LocalDate.of(2026, 11, 22));
        CreditTimeline older = new CreditTimeline();
        older.setId(40L);
        older.setAmount(400d);
        older.setReference("REC-B");
        older.setCollector("com");
        older.setAccountingDate(LocalDate.of(2026, 11, 18));
        when(creditRecoveryUseCase.listActiveRecoveriesNewestFirst(3L)).thenReturn(List.of(newest, older));
        CreditTimeline recorded = new CreditTimeline();
        recorded.setId(99L);
        recorded.setAmount(200d);
        recorded.setReference("FC-ALIGN-7");
        when(creditRecoveryUseCase.recordAlignmentRecovery(
                eq(3L), eq(200d), eq("FC-ALIGN-7"), eq(LocalDate.of(2026, 11, 18))))
                .thenReturn(recorded);
        when(decisionRepository.save(any())).thenAnswer(invocation -> {
            CarnetEcartDecision decision = invocation.getArgument(0);
            decision.setId(201L);
            return decision;
        });
        when(alignmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarnetEcartBulkResultDto result = service.accept(List.of("CREDIT|7"));

        assertEquals(1, result.getSucceeded().size());
        verify(creditRecoveryUseCase).cancelRecovery(41L);
        verify(creditRecoveryUseCase).cancelRecovery(40L);
        verify(creditRecoveryUseCase).recordAlignmentRecovery(
                eq(3L), eq(200d), eq("FC-ALIGN-7"), eq(LocalDate.of(2026, 11, 18)));
        verify(debtService, never()).createFieldControlShortage(any(), any(), any(Double.class), any(), any(), any());
    }

    @Test
    void revert_restoresCancelledRecoveriesAndCancelsRecordedOverflow() {
        User admin = org.mockito.Mockito.mock(User.class);
        when(admin.getUsername()).thenReturn("admin");
        when(admin.is(UserProfilConstant.ADMIN)).thenReturn(true);
        when(userService.getCurrentUser()).thenReturn(admin);

        CarnetEcartDecision decision = new CarnetEcartDecision();
        decision.setId(201L);
        decision.setStatus(CarnetEcartStatus.ACCEPTED);
        decision.setDirection(CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK);
        decision.setDomain(CarnetEcartDomain.CREDIT);
        decision.setCreditFieldControlId(7L);
        decision.setDifferenceAmount(-700d);
        decision.setDecidedAt(LocalDateTime.of(2026, 11, 28, 10, 0));
        when(decisionRepository.findById(201L)).thenReturn(Optional.of(decision));

        CarnetEcartCreditAlignment cancelled = new CarnetEcartCreditAlignment();
        cancelled.setId(1L);
        cancelled.setDecisionId(201L);
        cancelled.setCreditId(3L);
        cancelled.setTimelineId(40L);
        cancelled.setAction(CarnetEcartAlignmentAction.CANCELLED);
        CarnetEcartCreditAlignment recorded = new CarnetEcartCreditAlignment();
        recorded.setId(2L);
        recorded.setDecisionId(201L);
        recorded.setCreditId(3L);
        recorded.setTimelineId(99L);
        recorded.setAction(CarnetEcartAlignmentAction.RECORDED);
        when(alignmentRepository.findByDecisionIdAndRevertedAtIsNullOrderByIdAsc(201L))
                .thenReturn(List.of(cancelled, recorded));
        when(creditRecoveryUseCase.listActiveRecoveriesNewestFirst(3L)).thenReturn(List.of());
        when(decisionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(alignmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarnetEcartOutcomeDto outcome = service.revert(201L);

        assertEquals(CarnetEcartStatus.REVERTED, decision.getStatus());
        assertTrue(outcome.getMessage().contains("rétablis"));
        verify(creditRecoveryUseCase).cancelRecovery(99L);
        verify(creditRecoveryUseCase).restoreRecovery(40L);
    }

    @Test
    void revert_rejectsNonAdmin() {
        assertThrows(CustomValidationException.class, () -> service.revert(201L));
        verify(creditRecoveryUseCase, never()).restoreRecovery(anyLong());
        verify(decisionRepository, never()).findById(anyLong());
    }

    @Test
    void accept_tontineRealignsExcessMonthAndShortsOnlyTheNet() {
        stubTontineControl();
        when(tontineService.reduceFieldControlExcess(eq(9L), eq("com"), eq(2026), eq(8), eq(31_000d), any())).thenReturn(31_000d);
        when(tontineService.recordFieldControlCollection(
                eq(9L), eq(186_000d), any(LocalDate.class), eq("com"), eq("FC-TONTINE-1")))
                .thenReturn(new FieldControlTontinePosting(
                        40L, "FC-TONTINE-1", "com", "Awa", LocalDate.of(2026, 7, 31), 186_000d, false));
        when(decisionRepository.save(any())).thenAnswer(invocation -> {
            CarnetEcartDecision decision = invocation.getArgument(0);
            if (decision.getId() == null) {
                decision.setId(100L);
            }
            return decision;
        });
        DebtDocument debt = new DebtDocument();
        debt.setId(50L);
        when(debtService.createFieldControlShortage(
                eq("com"), any(LocalDate.class), eq(186_000d), eq("TONTINE"), eq(100L), anyString()))
                .thenReturn(debt);

        CarnetEcartBulkResultDto result = service.accept(List.of("TONTINE|4|com"));

        assertEquals(1, result.getSucceeded().size());
        assertEquals(186_000d, result.getSucceeded().get(0).getAmount());
        assertTrue(result.getIgnored().isEmpty());
        verify(tontineService).reduceFieldControlExcess(eq(9L), eq("com"), eq(2026), eq(8), eq(31_000d), any());
        verify(debtService).createFieldControlShortage(
                eq("com"), any(LocalDate.class), eq(186_000d), eq("TONTINE"), eq(100L), anyString());
        verify(tontineService).publishFieldControlCollection(any());
        verify(tontineService, never()).alignAdhesionForFieldControl(anyLong(), any());
        ArgumentCaptor<CarnetEcartDecision> captor = ArgumentCaptor.forClass(CarnetEcartDecision.class);
        verify(decisionRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertTrue(captor.getAllValues().stream()
                .anyMatch(decision -> decision.getDirection() == CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK
                        && decision.getStatus() == CarnetEcartStatus.ACCEPTED));
    }

    @Test
    void accept_tontineBackdatesAdhesionAndAppliesDeclaredStake() {
        TontineMember member = new TontineMember();
        member.setId(9L);
        com.optimize.elykia.tontine.domain.TontineSession session =
                new com.optimize.elykia.tontine.domain.TontineSession();
        session.setStartDate(LocalDate.of(2026, 2, 1));
        session.setStatus(com.optimize.elykia.tontine.domain.TontineSessionStatus.CLOSED);
        member.setTontineSession(session);
        member.setRegistrationDate(LocalDate.of(2026, 10, 1).atStartOfDay());
        TontineMemberFieldControlLine february = line(1L, 2026, 2, 0d, 9_300d);
        february.setDeclaredDailyAmount(300d);
        TontineMemberFieldControl control = controlWith(february);
        control.setTontineMember(member);
        when(tontineFieldControlRepository.findById(4L)).thenReturn(Optional.of(control));
        when(tontineFieldControlRepository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(9L, State.ENABLED))
                .thenReturn(Optional.of(control));
        when(decisionRepository.findByTontineLineId(anyLong())).thenReturn(Optional.empty());
        when(tontineService.participationStart(member)).thenReturn(LocalDate.of(2026, 10, 1));
        when(tontineService.recordFieldControlCollection(
                eq(9L), eq(9_300d), any(LocalDate.class), eq("com"), eq("FC-TONTINE-1")))
                .thenReturn(new FieldControlTontinePosting(
                        41L, "FC-TONTINE-1", "com", "Awa", LocalDate.of(2026, 2, 28), 9_300d, false));
        when(decisionRepository.save(any())).thenAnswer(invocation -> {
            CarnetEcartDecision decision = invocation.getArgument(0);
            decision.setId(101L);
            return decision;
        });
        DebtDocument debt = new DebtDocument();
        debt.setId(51L);
        when(debtService.createFieldControlShortage(
                eq("com"), any(LocalDate.class), eq(9_300d), eq("TONTINE"), eq(101L), anyString()))
                .thenReturn(debt);

        CarnetEcartBulkResultDto result = service.accept(List.of("TONTINE|4|com"));

        assertEquals(1, result.getSucceeded().size());
        assertTrue(result.getSucceeded().get(0).getMessage().contains("01/02/2026"));
        verify(tontineService).alignAdhesionForFieldControl(9L, LocalDate.of(2026, 2, 1));
        verify(tontineService).correctFieldControlMonthStake(9L, LocalDate.of(2026, 2, 1), 300d);
    }

    @Test
    void accept_tontineInverseOnlyCancelsTheMonthWithoutShortage() {
        TontineMemberFieldControl control = controlWith(line(2L, 2026, 8, 31_000d, 0d));
        when(tontineFieldControlRepository.findById(4L)).thenReturn(Optional.of(control));
        when(tontineFieldControlRepository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(9L, State.ENABLED))
                .thenReturn(Optional.of(control));
        when(decisionRepository.findByTontineLineId(anyLong())).thenReturn(Optional.empty());
        when(tontineService.reduceFieldControlExcess(eq(9L), eq("com"), eq(2026), eq(8), eq(31_000d), any())).thenReturn(31_000d);
        when(decisionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarnetEcartBulkResultDto result = service.accept(List.of("TONTINE|4|com"));

        assertEquals(1, result.getSucceeded().size());
        assertEquals(0d, result.getSucceeded().get(0).getAmount());
        verify(tontineService, never()).recordFieldControlCollection(anyLong(), anyDouble(), any(), any(), any());
        verify(debtService, never()).createFieldControlShortage(any(), any(), anyDouble(), any(), any(), any());
    }

    @Test
    void accept_tontineInverseAppliesDeclaredStakeOnAnAlreadyCollectedMonth() {
        TontineMemberFieldControlLine line = line(2L, 2026, 8, 31_000d, 0d);
        line.setDeclaredDailyAmount(1_000d);
        TontineMemberFieldControl control = controlWith(line);
        when(tontineFieldControlRepository.findById(4L)).thenReturn(Optional.of(control));
        when(tontineFieldControlRepository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(9L, State.ENABLED))
                .thenReturn(Optional.of(control));
        when(decisionRepository.findByTontineLineId(anyLong())).thenReturn(Optional.empty());
        when(tontineService.reduceFieldControlExcess(eq(9L), eq("com"), eq(2026), eq(8), eq(31_000d), any())).thenReturn(31_000d);
        when(decisionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarnetEcartBulkResultDto result = service.accept(List.of("TONTINE|4|com"));

        assertEquals(1, result.getSucceeded().size());
        verify(tontineService).correctFieldControlMonthStake(9L, LocalDate.of(2026, 8, 1), 1_000d);
        verify(tontineService, never()).alignAdhesionForFieldControl(anyLong(), any());
    }

    @Test
    void reject_inverseCreditStoresTheDecisionWithoutMise() {
        stubCreditControl(-500d);
        when(decisionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarnetEcartBulkResultDto result = service.reject(List.of("CREDIT|7"), "Le carnet n'était pas à jour");

        assertEquals(1, result.getSucceeded().size());
        ArgumentCaptor<com.optimize.elykia.carnet.domain.CarnetEcartDecision> captor =
                ArgumentCaptor.forClass(com.optimize.elykia.carnet.domain.CarnetEcartDecision.class);
        verify(decisionRepository).save(captor.capture());
        assertEquals(CarnetEcartStatus.REJECTED, captor.getValue().getStatus());
        verify(creditRecoveryUseCase, never()).recordFieldControlRecovery(any());
        verify(debtService, never()).createFieldControlShortage(any(), any(), any(Double.class), any(), any(), any());
    }

    private void stubTontineControl() {
        TontineMemberFieldControl control = controlWith(
                line(1L, 2026, 7, 0d, 186_000d),
                line(2L, 2026, 8, 31_000d, 0d));
        when(tontineFieldControlRepository.findById(4L)).thenReturn(Optional.of(control));
        when(tontineFieldControlRepository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(9L, State.ENABLED))
                .thenReturn(Optional.of(control));
        when(decisionRepository.findByTontineLineId(anyLong())).thenReturn(Optional.empty());
    }

    private static TontineMemberFieldControl controlWith(TontineMemberFieldControlLine... lines) {
        TontineMember member = new TontineMember();
        member.setId(9L);
        TontineMemberFieldControl control = new TontineMemberFieldControl();
        control.setId(4L);
        control.setTontineMember(member);
        control.setLines(new java.util.ArrayList<>(List.of(lines)));
        return control;
    }

    private static TontineMemberFieldControlLine line(
            Long id, int year, int month, double system, double notebook) {
        TontineMemberFieldControlLine line = new TontineMemberFieldControlLine();
        line.setId(id);
        line.setYear(year);
        line.setMonth(month);
        line.setCommercialUsername("com");
        line.setSystemAmount(system);
        line.setNotebookAmount(notebook);
        line.setDifferenceAmount(notebook - system);
        return line;
    }

    private void stubCreditControl(double difference) {
        Credit credit = new Credit();
        credit.setId(3L);
        credit.setCollector("com");
        credit.setReference("CR-3");
        CreditFieldControl control = new CreditFieldControl();
        control.setId(7L);
        control.setCredit(credit);
        control.setDifferenceAmount(difference);
        control.setSystemTotalAmountPaid(1000d);
        control.setNotebookTotalAmount(1000d + difference);
        control.setStatus(FieldControlStatus.ECART);
        when(creditFieldControlRepository.findById(7L)).thenReturn(Optional.of(control));
        when(creditFieldControlRepository.findFirstByCredit_idAndStateOrderByObservedAtDesc(3L, State.ENABLED))
                .thenReturn(Optional.of(control));
        when(decisionRepository.findByCreditFieldControlId(7L)).thenReturn(Optional.empty());
    }

    @Test
    void accept_tontineExcessIsBoundedToTheInstantTheControlFrozeItsSnapshot() {
        java.time.LocalDateTime frozenAt = java.time.LocalDateTime.of(2026, 8, 20, 10, 0);
        TontineMemberFieldControl control = controlWith(line(2L, 2026, 8, 31_000d, 0d));
        control.setCreatedDate(frozenAt.minusDays(1));
        control.setLastModifiedDate(frozenAt);
        when(tontineFieldControlRepository.findById(4L)).thenReturn(Optional.of(control));
        when(tontineFieldControlRepository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(9L, State.ENABLED))
                .thenReturn(Optional.of(control));
        when(decisionRepository.findByTontineLineId(anyLong())).thenReturn(Optional.empty());
        when(tontineService.reduceFieldControlExcess(eq(9L), eq("com"), eq(2026), eq(8), eq(31_000d), eq(frozenAt))).thenReturn(31_000d);
        when(decisionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarnetEcartBulkResultDto result = service.accept(List.of("TONTINE|4|com"));

        assertEquals(1, result.getSucceeded().size());
        verify(tontineService).reduceFieldControlExcess(eq(9L), eq("com"), eq(2026), eq(8), eq(31_000d), eq(frozenAt));
    }
}
