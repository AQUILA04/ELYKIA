package com.optimize.elykia.carnet.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.domain.*;
import com.optimize.elykia.carnet.event.RecoveryManagerCollectionEvent;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerOperationRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerRemittanceRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryOperationCancelRequestRepository;
import com.optimize.elykia.carnet.web.dto.RecoveryRemittanceDtos.*;
import com.optimize.elykia.finance.api.RmCashRemittanceCommand;
import com.optimize.elykia.finance.api.RmCashRemittancePort;
import com.optimize.elykia.notification.api.AppNotificationFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecoveryManagerRemittanceServiceTest {

    @Mock private RecoveryManagerOperationRepository operationRepository;
    @Mock private RecoveryManagerRemittanceRepository remittanceRepository;
    @Mock private RecoveryOperationCancelRequestRepository cancelRequestRepository;
    @Mock private UserService userService;
    @Mock private com.optimize.elykia.sale.api.CreditRecoveryUseCase creditRecoveryUseCase;
    @Mock private AppNotificationFacade notificationFacade;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private RmCashRemittancePort rmCashRemittancePort;
    @Mock private RecoveryReportAccess recoveryReportAccess;

    private RecoveryManagerRemittanceService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC);
        service = new RecoveryManagerRemittanceService(
                operationRepository, remittanceRepository, cancelRequestRepository,
                userService, creditRecoveryUseCase, notificationFacade, eventPublisher, new ObjectMapper(), clock,
                rmCashRemittancePort, recoveryReportAccess);
    }

    @Test
    void validatingRemittancePostsCashAndSettlesCommercialDue() {
        User cashier = mock(User.class);
        when(cashier.getUsername()).thenReturn("caisse01");
        when(userService.getCurrentUser()).thenReturn(cashier);

        RecoveryManagerRemittance saved = new RecoveryManagerRemittance();
        saved.setId(55L);
        saved.setAgencyId(1L);
        saved.setReference("REM-RM-20261230-AA");
        saved.setAuthenticityCode("ELY-AAAA-BBBB");
        saved.setRecoveryManagerUsername("recov001");
        saved.setBusinessDate(LocalDate.of(2026, 12, 30));
        saved.setOperationsCount(1);
        saved.setExpectedAmount(new BigDecimal("25000.00"));
        saved.setDeclaredAmount(new BigDecimal("25000.00"));
        saved.setStatus(RmRemittanceStatus.SUBMITTED);
        when(remittanceRepository.lockById(55L)).thenReturn(Optional.of(saved));
        when(remittanceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        RecoveryManagerOperation op = new RecoveryManagerOperation();
        op.setId(10L);
        op.setCommercialUsername("COM001");
        op.setAmountCollected(25000.0);
        op.setOperationDate(LocalDate.of(2026, 12, 30));
        op.setStatus(RecoveryManagerOperationStatus.ACTIVE);
        when(operationRepository.findByRemittanceId(55L)).thenReturn(List.of(op));

        RemittanceView validated = service.validateRemittance(55L, new ValidateRemittanceRequest(
                new BigDecimal("25000"), "OK caisse"));
        assertThat(validated.status()).isEqualTo(RmRemittanceStatus.VALIDATED);
        assertThat(validated.gapAmount()).isEqualByComparingTo("0.00");

        ArgumentCaptor<RmCashRemittanceCommand> captor = ArgumentCaptor.forClass(RmCashRemittanceCommand.class);
        verify(rmCashRemittancePort).receive(captor.capture());
        assertThat(captor.getValue().receivedAmount()).isEqualByComparingTo("25000.00");
        assertThat(captor.getValue().commercialShares()).hasSize(1);
        assertThat(captor.getValue().commercialShares().get(0).commercialUsername()).isEqualTo("COM001");
    }

    @Test
    void cashGapWithoutNoteIsRejectedBeforeTreasuryMoves() {
        RecoveryManagerRemittance saved = new RecoveryManagerRemittance();
        saved.setId(55L);
        saved.setStatus(RmRemittanceStatus.SUBMITTED);
        saved.setExpectedAmount(new BigDecimal("25000.00"));
        when(remittanceRepository.lockById(55L)).thenReturn(Optional.of(saved));

        assertThatThrownBy(() -> service.validateRemittance(55L, new ValidateRemittanceRequest(
                new BigDecimal("24000"), "  ")))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("note");
        verify(rmCashRemittancePort, never()).receive(any());
    }

    @Test
    void receiptWithoutAgencyIsHiddenWhenAnAgencyIsSelected() {
        com.optimize.common.securities.security.agency.AgencyContext.setCurrentAgencyId(1L);
        try {
            RecoveryManagerOperation op = new RecoveryManagerOperation();
            op.setAuthenticityCode("ELY-AAAA-BBBB");
            op.setStatus(RecoveryManagerOperationStatus.ACTIVE);
            op.setAmountCollected(1000.0);
            op.setClientName("Client secret");
            when(operationRepository.findByAuthenticityCode("ELY-AAAA-BBBB")).thenReturn(Optional.of(op));

            ReceiptVerificationView view = service.verifyAuthenticityCode("ELY-AAAA-BBBB");
            assertThat(view.valid()).isFalse();
            assertThat(view.clientName()).isNull();
            assertThat(view.amount()).isNull();
        } finally {
            com.optimize.common.securities.security.agency.AgencyContext.clear();
        }
    }

    @Test
    void zeroReceivedAmountIsRejected() {
        RecoveryManagerRemittance saved = new RecoveryManagerRemittance();
        saved.setId(55L);
        saved.setStatus(RmRemittanceStatus.SUBMITTED);
        saved.setExpectedAmount(new BigDecimal("25000.00"));
        when(remittanceRepository.lockById(55L)).thenReturn(Optional.of(saved));

        assertThatThrownBy(() -> service.validateRemittance(55L, new ValidateRemittanceRequest(
                BigDecimal.ZERO, "vide")))
                .isInstanceOf(CustomValidationException.class);
        verify(rmCashRemittancePort, never()).receive(any());
    }

    @Test
    void approveCancellation_marksCancelledAndPublishesNegativeCollectionEvent() {
        User manager = mock(User.class);
        when(manager.getUsername()).thenReturn("ges003");
        when(userService.getCurrentUser()).thenReturn(manager);

        RecoveryOperationCancelRequest req = new RecoveryOperationCancelRequest();
        req.setId(3L);
        req.setOperationId(10L);
        req.setReason("Erreur de montant");
        req.setStatus(RmCancelRequestStatus.PENDING);

        RecoveryManagerOperation op = new RecoveryManagerOperation();
        op.setId(10L);
        op.setCommercialUsername("COM001");
        op.setAmountCollected(8000.0);
        op.setCreditTimelineId(77L);
        op.setOperationDate(LocalDate.of(2026, 12, 28));
        op.setStatus(RecoveryManagerOperationStatus.ACTIVE);

        when(cancelRequestRepository.lockById(3L)).thenReturn(Optional.of(req));
        when(operationRepository.lockById(10L)).thenReturn(Optional.of(op));
        when(cancelRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CancelRequestView result = service.approveCancellation(3L, new DecideCancelRequest("Approuvé"));

        assertThat(result.status()).isEqualTo(RmCancelRequestStatus.APPROVED);
        assertThat(op.getStatus()).isEqualTo(RecoveryManagerOperationStatus.CANCELLED);
        verify(creditRecoveryUseCase).cancelRecovery(77L);
        ArgumentCaptor<RecoveryManagerCollectionEvent> eventCaptor = ArgumentCaptor.forClass(RecoveryManagerCollectionEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getOperationDate()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(eventCaptor.getValue().getAmount()).isEqualTo(-8000.0);
    }

    @Test
    void cancelWithoutTimelineIsRejected() {
        RecoveryOperationCancelRequest req = new RecoveryOperationCancelRequest();
        req.setId(3L);
        req.setOperationId(10L);
        req.setStatus(RmCancelRequestStatus.PENDING);
        RecoveryManagerOperation op = new RecoveryManagerOperation();
        op.setId(10L);
        op.setStatus(RecoveryManagerOperationStatus.ACTIVE);
        when(cancelRequestRepository.lockById(3L)).thenReturn(Optional.of(req));
        when(operationRepository.lockById(10L)).thenReturn(Optional.of(op));

        assertThatThrownBy(() -> service.approveCancellation(3L, new DecideCancelRequest("x")))
                .isInstanceOf(CustomValidationException.class);
        verify(creditRecoveryUseCase, never()).cancelRecovery(any());
    }

    @Test
    void cancelDuringSubmittedBordereauRecalculatesExpectedAmount() {
        User manager = mock(User.class);
        when(manager.getUsername()).thenReturn("ges003");
        when(userService.getCurrentUser()).thenReturn(manager);

        RecoveryOperationCancelRequest req = new RecoveryOperationCancelRequest();
        req.setId(3L);
        req.setOperationId(10L);
        req.setReason("Erreur");
        req.setStatus(RmCancelRequestStatus.PENDING);

        RecoveryManagerOperation cancelled = new RecoveryManagerOperation();
        cancelled.setId(10L);
        cancelled.setCommercialUsername("COM001");
        cancelled.setAmountCollected(8000.0);
        cancelled.setCreditTimelineId(77L);
        cancelled.setOperationDate(LocalDate.of(2026, 12, 28));
        cancelled.setRemittanceId(55L);
        cancelled.setStatus(RecoveryManagerOperationStatus.ACTIVE);

        RecoveryManagerRemittance remittance = new RecoveryManagerRemittance();
        remittance.setId(55L);
        remittance.setAgencyId(1L);
        remittance.setRecoveryManagerUsername("recov001");
        remittance.setStatus(RmRemittanceStatus.SUBMITTED);
        remittance.setExpectedAmount(new BigDecimal("25000.00"));

        RecoveryManagerOperation remaining = new RecoveryManagerOperation();
        remaining.setId(11L);
        remaining.setCommercialUsername("COM001");
        remaining.setAmountCollected(17000.0);
        remaining.setStatus(RecoveryManagerOperationStatus.ACTIVE);

        when(cancelRequestRepository.lockById(3L)).thenReturn(Optional.of(req));
        when(operationRepository.lockById(10L)).thenReturn(Optional.of(cancelled));
        when(remittanceRepository.lockById(55L)).thenReturn(Optional.of(remittance));
        when(operationRepository.findByRemittanceId(55L)).thenReturn(List.of(remaining));
        when(cancelRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(remittanceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.approveCancellation(3L, new DecideCancelRequest("ok"));

        assertThat(cancelled.getRemittanceId()).isNull();
        assertThat(remittance.getExpectedAmount()).isEqualByComparingTo("17000.00");
        assertThat(remittance.getOperationsCount()).isEqualTo(1);
        assertThat(remittance.getStatus()).isEqualTo(RmRemittanceStatus.SUBMITTED);
    }

    @Test
    void unknownReceiptOutsideScopeLooksMissing() {
        when(recoveryReportAccess.canReadCash()).thenReturn(false);
        when(recoveryReportAccess.canWork()).thenReturn(false);
        RecoveryManagerOperation op = new RecoveryManagerOperation();
        op.setAuthenticityCode("ELY-AAAA-BBBB");
        op.setStatus(RecoveryManagerOperationStatus.ACTIVE);
        op.setAmountCollected(1000.0);
        when(operationRepository.findByAuthenticityCode("ELY-AAAA-BBBB")).thenReturn(Optional.of(op));

        ReceiptVerificationView view = service.verifyAuthenticityCode("ELY-AAAA-BBBB");
        assertThat(view.valid()).isFalse();
        assertThat(view.status()).isEqualTo("NOT_FOUND");
        assertThat(view.clientName()).isNull();
    }
}
