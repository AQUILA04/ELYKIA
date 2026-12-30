package com.optimize.elykia.carnet.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.domain.*;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryCaseStatusRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryFieldVisitRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryPaymentPromiseRepository;
import com.optimize.elykia.carnet.web.dto.RecoveryCrmDtos.*;
import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecoveryVisitAndPromiseServiceTest {

    @Mock private RecoveryFieldVisitRepository visitRepository;
    @Mock private RecoveryPaymentPromiseRepository promiseRepository;
    @Mock private RecoveryCaseStatusRepository caseStatusRepository;
    @Mock private CreditRepository creditRepository;
    @Mock private UserService userService;
    @Mock private AppNotificationFacade notificationFacade;

    private Clock clock;
    private RecoveryVisitAndPromiseService service;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-12-30T09:00:00Z"), ZoneOffset.UTC);
        service = new RecoveryVisitAndPromiseService(
                visitRepository, promiseRepository, caseStatusRepository,
                creditRepository, userService, notificationFacade, clock);
    }

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void recordVisitWithPromise_createsVisitPromiseAndActiveCase() {
        Credit credit = new Credit();
        credit.setId(42L);
        credit.setAgencyId(1L);
        credit.setReference("CR-042");
        credit.setCollector("COM001");

        when(visitRepository.findBySyncUid(any())).thenReturn(Optional.empty());
        when(creditRepository.findById(42L)).thenReturn(Optional.of(credit));
        when(visitRepository.save(any())).thenAnswer(inv -> {
            RecoveryFieldVisit v = inv.getArgument(0);
            v.setId(100L);
            return v;
        });
        when(promiseRepository.save(any())).thenAnswer(inv -> {
            RecoveryPaymentPromise p = inv.getArgument(0);
            p.setId(200L);
            return p;
        });
        when(caseStatusRepository.findById(42L)).thenReturn(Optional.empty());
        when(caseStatusRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var req = new CreateVisitRequest(
                UUID.randomUUID(), 42L, LocalDate.of(2026, 12, 30),
                RecoveryVisitChannel.FIELD_VISIT, RecoveryVisitOutcome.PROMISE_TO_PAY,
                "Promet de payer vendredi", 6.13, 1.22, null,
                new BigDecimal("15000"), LocalDate.of(2027, 1, 2));

        VisitView view = service.recordVisit(req, "recov001");

        assertThat(view.id()).isEqualTo(100L);
        assertThat(view.createdPromiseId()).isEqualTo(200L);
        ArgumentCaptor<RecoveryCaseStatus> caseCaptor = ArgumentCaptor.forClass(RecoveryCaseStatus.class);
        verify(caseStatusRepository).save(caseCaptor.capture());
        assertThat(caseCaptor.getValue().getStage()).isEqualTo(RecoveryCaseStage.PROMISE_ACTIVE);
    }

    @Test
    void reconcilePromisesOnPayment_marksKeptWhenFullAmountPaid() {
        RecoveryPaymentPromise promise = new RecoveryPaymentPromise();
        promise.setId(1L);
        promise.setCreditId(42L);
        promise.setPromisedAmount(new BigDecimal("10000"));
        promise.setAmountRealized(BigDecimal.ZERO);
        promise.setStatus(RecoveryPromiseStatus.PENDING);

        when(promiseRepository.findByCreditIdAndStatusOrderByDueDateAsc(42L, RecoveryPromiseStatus.PENDING))
                .thenReturn(List.of(promise));

        service.reconcilePromisesOnPayment(42L, 12000.0);

        assertThat(promise.getStatus()).isEqualTo(RecoveryPromiseStatus.KEPT);
        assertThat(promise.getAmountRealized()).isEqualByComparingTo("10000");
        verify(promiseRepository).save(promise);
    }

    @Test
    void markOverduePromisesBroken_marksBrokenAndNotifies() {
        RecoveryPaymentPromise overdue = new RecoveryPaymentPromise();
        overdue.setId(7L);
        overdue.setCreditReference("CR-007");
        overdue.setClientName("Kofi Mensah");
        overdue.setPromisedAmount(new BigDecimal("5000"));
        overdue.setDueDate(LocalDate.of(2026, 12, 29));
        overdue.setRecoveryManagerUsername("recov001");
        overdue.setStatus(RecoveryPromiseStatus.PENDING);

        when(promiseRepository.findByStatusAndDueDateBefore(RecoveryPromiseStatus.PENDING, LocalDate.of(2026, 12, 30)))
                .thenReturn(List.of(overdue));

        int count = service.markOverduePromisesBroken();

        assertThat(count).isEqualTo(1);
        assertThat(overdue.getStatus()).isEqualTo(RecoveryPromiseStatus.BROKEN);
        verify(notificationFacade).notifyStaffAlert(eq(7L), anyString(), anyString(), eq("/recovery/promises"));
    }

    @Test
    void listVisitsForCreditHidesAnotherAgencyAndAVisitWithoutAgency() {
        AgencyContext.setCurrentAgencyId(1L);
        RecoveryFieldVisit own = new RecoveryFieldVisit();
        own.setId(1L);
        own.setCreditId(42L);
        own.setAgencyId(1L);
        own.setRecoveryManagerUsername("recov001");
        RecoveryFieldVisit foreign = new RecoveryFieldVisit();
        foreign.setId(2L);
        foreign.setCreditId(42L);
        foreign.setAgencyId(2L);
        foreign.setRecoveryManagerUsername("recov002");
        RecoveryFieldVisit unscoped = new RecoveryFieldVisit();
        unscoped.setId(3L);
        unscoped.setCreditId(42L);
        unscoped.setRecoveryManagerUsername("recov001");
        when(visitRepository.findByCreditIdOrderByVisitDateDescIdDesc(42L))
                .thenReturn(List.of(own, foreign, unscoped));
        when(userService.getCurrentUser()).thenReturn(null);

        var visits = service.listVisitsForCredit(42L);

        assertThat(visits).extracting(VisitView::id).containsExactly(1L);
    }
}
