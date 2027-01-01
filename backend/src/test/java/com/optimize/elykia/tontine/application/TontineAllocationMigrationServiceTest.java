package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRun;
import com.optimize.elykia.tontine.domain.TontineMemberAllocationSnapshot;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRunStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineAllocationMigrationRunRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberAllocationSnapshotRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.domain.TontineAllocationPolicy;
import com.optimize.elykia.tontine.domain.TontineAllocationPolicyResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineAllocationMigrationServiceTest {

    @Mock private TontineAllocationMigrationRunRepository runRepository;
    @Mock private com.optimize.elykia.tontine.infrastructure.persistence.TontineAllocationMigrationFailureRepository failureRepository;
    @Mock private TontineMemberAllocationSnapshotRepository snapshotRepository;
    @Mock private TontineMemberRepository memberRepository;
    @Mock private TontineCollectionRepository collectionRepository;
    @Mock private TontineSessionRepository sessionRepository;
    @Mock private TontineAllocationPolicyResolver policyResolver;
    @Mock private TontineAllocationMigrationJobRunner jobRunner;
    @Mock private TontineAllocationMigrationRun activeRun;
    @Mock private TontineMember member;
    @Mock private Client client;
    @Mock private TontineCollection collection;
    @Mock private TontineAllocationPolicy policy;

    @Test
    void assertWritesAllowed_rejectsTontineWritesWhileMigrationIsPendingOrRunning() {
        // Given
        TontineAllocationMigrationService service = service();
        when(runRepository.findLatestByStatusIn(any())).thenReturn(Optional.of(activeRun));

        // When
        CustomValidationException exception = assertThrows(CustomValidationException.class, service::assertWritesAllowed);

        // Then
        assertEquals("Recalcul des parts société en cours. Les opérations tontine sont temporairement suspendues.",
                exception.getMessage());
    }

    @Test
    void startMigration_createsPendingRunForCurrentSessionAndDispatchesAsyncWorker() {
        // Given
        TontineAllocationMigrationService service = service();
        TontineSession session = new TontineSession();
        session.setId(22L);
        when(runRepository.findLatestByStatusIn(any())).thenReturn(Optional.empty());
        when(sessionRepository.findByYearAndKind(LocalDate.now().getYear(),
                com.optimize.elykia.tontine.domain.TontineSessionKind.ANNUAL)).thenReturn(Optional.of(session));
        when(memberRepository.countEnabledBySessionId(22L)).thenReturn(12L);
        when(runRepository.saveAndFlush(any(TontineAllocationMigrationRun.class))).thenAnswer(invocation -> {
            TontineAllocationMigrationRun run = invocation.getArgument(0);
            run.setId(91L);
            return run;
        });
        ArgumentCaptor<TontineAllocationMigrationRun> runCaptor = ArgumentCaptor.forClass(TontineAllocationMigrationRun.class);

        // When
        TontineAllocationMigrationRun run = service.startMigration("V1", "V2", "admin.a");

        // Then
        verify(runRepository).saveAndFlush(runCaptor.capture());
        TontineAllocationMigrationRun created = runCaptor.getValue();
        assertEquals(22L, created.getSessionId());
        assertEquals("V1", created.getFromVersion());
        assertEquals("V2", created.getToVersion());
        assertEquals(TontineAllocationMigrationRunStatus.PENDING, created.getStatus());
        assertEquals("admin.a", created.getTriggeredBy());
        assertEquals(12, created.getTotalMembers());
        assertEquals(0, created.getProcessedMembers());
        assertEquals(0, created.getFailedMembers());
        assertEquals(0L, created.getLastProcessedMemberId());
        assertSame(created, run);
        verify(jobRunner).runAsync(91L);
    }

    @Test
    void processMemberInNewTransaction_isIdempotentWhenSnapshotAlreadyExists() {
        // Given
        TontineAllocationMigrationService service = service();
        when(runRepository.findById(91L)).thenReturn(Optional.of(activeRun));
        when(snapshotRepository.existsByRun_IdAndMemberId(91L, 44L)).thenReturn(true);

        // When
        service.processMemberInNewTransaction(91L, 44L);

        // Then
        verify(memberRepository, never()).findByIdWithClient(any());
        verify(collectionRepository, never()).findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(any(), any());
        verify(snapshotRepository, never()).save(any());
        verify(policyResolver, never()).resolve(any());
    }

    @Test
    void processMemberInNewTransaction_snapshotsOldAllocationThenRecalculatesAndPersistsMemberAndCollections() {
        // Given
        TontineAllocationMigrationService service = service();
        when(runRepository.findById(91L)).thenReturn(Optional.of(activeRun));
        when(snapshotRepository.existsByRun_IdAndMemberId(91L, 44L)).thenReturn(false);
        when(memberRepository.findByIdWithClient(44L)).thenReturn(Optional.of(member));
        when(member.getId()).thenReturn(44L);
        when(member.getClient()).thenReturn(client);
        when(client.getId()).thenReturn(73L);
        when(member.getSocietyShare()).thenReturn(TontineMoney.of(1_200.0));
        when(member.getTotalContribution()).thenReturn(TontineMoney.of(8_000.0));
        when(member.getAvailableContribution()).thenReturn(TontineMoney.of(6_800.0));
        when(member.getValidatedMonths()).thenReturn(5);
        when(member.getCurrentMonthDays()).thenReturn(12);
        when(collection.getId()).thenReturn(333L);
        when(collection.getSocietyShareAmount()).thenReturn(TontineMoney.of(400.0));
        List<TontineCollection> collections = List.of(collection);
        when(collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(44L, State.ENABLED))
                .thenReturn(collections);
        when(policyResolver.resolve(any())).thenReturn(policy);
        ArgumentCaptor<TontineMemberAllocationSnapshot> snapshotCaptor =
                ArgumentCaptor.forClass(TontineMemberAllocationSnapshot.class);

        // When
        service.processMemberInNewTransaction(91L, 44L);

        // Then
        verify(snapshotRepository).save(snapshotCaptor.capture());
        TontineMemberAllocationSnapshot snapshot = snapshotCaptor.getValue();
        assertSame(activeRun, snapshot.getRun());
        assertEquals(44L, snapshot.getMemberId());
        assertEquals(73L, snapshot.getClientId());
        assertEquals(1_200.0, TontineMoney.toDouble(snapshot.getSocietyShare()));
        assertEquals(8_000.0, TontineMoney.toDouble(snapshot.getTotalContribution()));
        assertEquals(6_800.0, TontineMoney.toDouble(snapshot.getAvailableContribution()));
        assertEquals(5, snapshot.getValidatedMonths());
        assertEquals(12, snapshot.getCurrentMonthDays());
        assertEquals(1, snapshot.getCollectionsSocietyShare().size());
        assertEquals(333L, snapshot.getCollectionsSocietyShare().get(0).get("collectionId"));
        assertEquals(400.0, snapshot.getCollectionsSocietyShare().get(0).get("societyShareAmount"));
        verify(policy).recalculateMemberFromCollections(member, collections);
        verify(collectionRepository).saveAll(collections);
        verify(memberRepository).save(member);
    }

    @Test
    void retryRun_resumesFailedRunAndDispatchesAsyncWorker() {
        TontineAllocationMigrationService service = service();
        TontineAllocationMigrationRun failed = new TontineAllocationMigrationRun();
        failed.setId(7L);
        failed.setSessionId(5L);
        failed.setStatus(TontineAllocationMigrationRunStatus.FAILED);
        failed.setErrorMessage("boom");
        when(runRepository.findLatestByStatusIn(any())).thenReturn(Optional.empty());
        when(runRepository.findById(7L)).thenReturn(Optional.of(failed));
        when(runRepository.saveAndFlush(failed)).thenReturn(failed);

        TontineAllocationMigrationRun run = service.retryRun(7L);

        assertEquals(TontineAllocationMigrationRunStatus.PENDING, run.getStatus());
        assertEquals(null, run.getErrorMessage());
        verify(jobRunner).runAsync(7L);
    }

    @Test
    void recordStartFailure_storesFailedRunWithReason() {
        TontineAllocationMigrationService service = service();
        when(sessionRepository.findByYearAndKind(LocalDate.now().getYear(),
                com.optimize.elykia.tontine.domain.TontineSessionKind.ANNUAL)).thenReturn(Optional.empty());
        ArgumentCaptor<TontineAllocationMigrationRun> captor = ArgumentCaptor.forClass(TontineAllocationMigrationRun.class);

        service.recordStartFailure("V2", "V3", "system", new IllegalStateException("boom"));

        verify(runRepository).saveAndFlush(captor.capture());
        assertEquals(TontineAllocationMigrationRunStatus.FAILED, captor.getValue().getStatus());
        assertEquals("Démarrage impossible : boom", captor.getValue().getErrorMessage());
    }

    @Test
    void retryRun_refusesRunThatIsNotFailed() {
        TontineAllocationMigrationService service = service();
        TontineAllocationMigrationRun completed = new TontineAllocationMigrationRun();
        completed.setId(8L);
        completed.setStatus(TontineAllocationMigrationRunStatus.COMPLETED);
        when(runRepository.findLatestByStatusIn(any())).thenReturn(Optional.empty());
        when(runRepository.findById(8L)).thenReturn(Optional.of(completed));

        assertThrows(CustomValidationException.class, () -> service.retryRun(8L));
        verify(jobRunner, never()).runAsync(any());
    }

    @Test
    void executeMigration_ignoresMissingRunId() {
        service().executeMigration(null);
        verify(runRepository, never()).findById(any());
    }

    private TontineAllocationMigrationService service() {
        return new TontineAllocationMigrationService(runRepository, failureRepository, snapshotRepository, memberRepository,
                collectionRepository, sessionRepository, policyResolver,
                org.mockito.Mockito.mock(TontineAvailableContributionAdjuster.class), jobRunner,
                org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class),
                org.mockito.Mockito.mock(com.optimize.common.securities.service.ParameterService.class));
    }

    @Test
    void followUp_startsNewRunWhenConfiguredVersionChangedDuringRun() {
        TontineAllocationMigrationService service = service();
        TontineAllocationMigrationRun finished = new TontineAllocationMigrationRun();
        finished.setId(10L);
        finished.setToVersion("V2");
        finished.setStatus(TontineAllocationMigrationRunStatus.COMPLETED);
        TontineSession session = new TontineSession();
        session.setId(22L);
        when(runRepository.findById(10L)).thenReturn(Optional.of(finished));
        when(policyResolver.currentVersion()).thenReturn("V3");
        when(runRepository.findLatestByStatusIn(any())).thenReturn(Optional.empty());
        when(sessionRepository.findByYearAndKind(LocalDate.now().getYear(),
                com.optimize.elykia.tontine.domain.TontineSessionKind.ANNUAL)).thenReturn(Optional.of(session));
        when(runRepository.saveAndFlush(any(TontineAllocationMigrationRun.class))).thenAnswer(invocation -> {
            TontineAllocationMigrationRun run = invocation.getArgument(0);
            run.setId(11L);
            return run;
        });
        ArgumentCaptor<TontineAllocationMigrationRun> captor = ArgumentCaptor.forClass(TontineAllocationMigrationRun.class);

        service.runFollowUpIfVersionChanged(10L);

        verify(runRepository).saveAndFlush(captor.capture());
        assertEquals("V2", captor.getValue().getFromVersion());
        assertEquals("V3", captor.getValue().getToVersion());
        verify(jobRunner).runAsync(11L);
    }

    @Test
    void followUp_doesNothingWhenVersionIsUnchanged() {
        TontineAllocationMigrationService service = service();
        TontineAllocationMigrationRun finished = new TontineAllocationMigrationRun();
        finished.setId(10L);
        finished.setToVersion("V3");
        finished.setStatus(TontineAllocationMigrationRunStatus.COMPLETED);
        when(runRepository.findById(10L)).thenReturn(Optional.of(finished));
        when(policyResolver.currentVersion()).thenReturn("V3");

        service.runFollowUpIfVersionChanged(10L);

        verify(jobRunner, never()).runAsync(any());
    }
}
