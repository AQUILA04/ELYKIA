package com.optimize.elykia.carnet.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.domain.*;
import com.optimize.elykia.carnet.event.RecoveryManagerCollectionEvent;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerOperationRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerRemittanceRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryOperationCancelRequestRepository;
import com.optimize.elykia.carnet.web.dto.RecoveryRemittanceDtos.*;
import com.optimize.elykia.notification.api.AppNotificationFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

    private RecoveryManagerRemittanceService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC);
        service = new RecoveryManagerRemittanceService(
                operationRepository, remittanceRepository, cancelRequestRepository,
                userService, creditRecoveryUseCase, notificationFacade, eventPublisher, new ObjectMapper(), clock);
    }

    @Test
    void submitAndValidateRemittance_linksOperationsAndComputesGap() {
        User rm = mock(User.class);
        when(rm.getUsername()).thenReturn("recov001");
        when(userService.getCurrentUser()).thenReturn(rm);

        RecoveryManagerOperation op = new RecoveryManagerOperation();
        op.setId(10L);
        op.setAgencyId(1L);
        op.setRecoveryManagerUsername("recov001");
        op.setCommercialUsername("COM001");
        op.setAmountCollected(25000.0);
        op.setOperationDate(LocalDate.of(2026, 12, 30));
        op.setStatus(RecoveryManagerOperationStatus.ACTIVE);

        when(operationRepository.findPendingForRemittance(null, "recov001")).thenReturn(List.of(op));
        when(remittanceRepository.count()).thenReturn(0L);
        when(remittanceRepository.existsByAuthenticityCode(any())).thenReturn(false);
        when(operationRepository.existsByAuthenticityCode(any())).thenReturn(false);
        when(remittanceRepository.save(any())).thenAnswer(inv -> {
            RecoveryManagerRemittance r = inv.getArgument(0);
            if (r.getId() == null) r.setId(55L);
            return r;
        });

        RemittanceView submitted = service.submitRemittance(new SubmitRemittanceRequest(
                new BigDecimal("25000"), null, "Remise fin de journée"));

        assertThat(submitted.id()).isEqualTo(55L);
        assertThat(submitted.status()).isEqualTo(RmRemittanceStatus.SUBMITTED);
        assertThat(submitted.authenticityCode()).startsWith("ELY-");
        assertThat(op.getRemittanceId()).isEqualTo(55L);

        RecoveryManagerRemittance saved = new RecoveryManagerRemittance();
        saved.setId(55L);
        saved.setReference(submitted.reference());
        saved.setAuthenticityCode(submitted.authenticityCode());
        saved.setRecoveryManagerUsername("recov001");
        saved.setBusinessDate(LocalDate.of(2026, 12, 30));
        saved.setOperationsCount(1);
        saved.setExpectedAmount(new BigDecimal("25000.00"));
        saved.setDeclaredAmount(new BigDecimal("25000.00"));
        saved.setStatus(RmRemittanceStatus.SUBMITTED);
        when(remittanceRepository.findById(55L)).thenReturn(Optional.of(saved));

        RemittanceView validated = service.validateRemittance(55L, new ValidateRemittanceRequest(
                new BigDecimal("25000"), "OK caisse"));
        assertThat(validated.status()).isEqualTo(RmRemittanceStatus.VALIDATED);
        assertThat(validated.gapAmount()).isEqualByComparingTo("0.00");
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
        op.setStatus(RecoveryManagerOperationStatus.ACTIVE);

        when(cancelRequestRepository.findById(3L)).thenReturn(Optional.of(req));
        when(operationRepository.findById(10L)).thenReturn(Optional.of(op));
        when(cancelRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CancelRequestView result = service.approveCancellation(3L, new DecideCancelRequest("Approuvé"));

        assertThat(result.status()).isEqualTo(RmCancelRequestStatus.APPROVED);
        assertThat(op.getStatus()).isEqualTo(RecoveryManagerOperationStatus.CANCELLED);
        verify(creditRecoveryUseCase).cancelRecovery(77L);
        verify(eventPublisher).publishEvent(any(RecoveryManagerCollectionEvent.class));
    }
}
