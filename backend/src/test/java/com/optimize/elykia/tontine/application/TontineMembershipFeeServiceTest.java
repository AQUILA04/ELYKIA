package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource;
import com.optimize.elykia.tontine.domain.TontineMembershipFeePayment;
import com.optimize.elykia.tontine.domain.TontineMembershipFeeStatus;
import com.optimize.elykia.tontine.domain.TontineMembershipRequest;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontineRequestStatus;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMembershipFeePaymentRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMembershipRequestRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TontineMembershipFeeServiceTest {

    private TontineMembershipFeePaymentRepository payments;
    private TontineMembershipRequestRepository requests;
    private TontineSessionRepository sessions;
    private ClientService clients;
    private ApplicationEventPublisher events;
    private TontineMembershipFeeService service;

    @BeforeEach
    void setUp() {
        payments = mock(TontineMembershipFeePaymentRepository.class);
        requests = mock(TontineMembershipRequestRepository.class);
        sessions = mock(TontineSessionRepository.class);
        clients = mock(ClientService.class);
        events = mock(ApplicationEventPublisher.class);
        service = new TontineMembershipFeeService(
                payments, requests, sessions, clients, events,
                Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC));
        when(payments.save(any())).thenAnswer(invocation -> {
            TontineMembershipFeePayment payment = invocation.getArgument(0);
            if (payment.getId() == null) {
                payment.setId(9L);
            }
            return payment;
        });
    }

    @Test
    void freeTariffRejectsANonZeroPayment() {
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.requireDeclaredFee(TontineMoney.ZERO, new BigDecimal("300")));
        assertEquals("L'adhésion est gratuite pour cette session : aucun droit d'entrée ne doit être payé.",
                error.getMessage());
    }

    @Test
    void customerDeclarationMustMatchTheSessionTariff() {
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.requireDeclaredFee(new BigDecimal("300"), new BigDecimal("500")));
        assertEquals("Le droit d'entrée de cette session est de 300 FCFA.", error.getMessage());
    }

    @Test
    void gatewaySuccessIsIdempotentAndMarksTheFeeCollected() {
        TontineMembershipFeePayment payment = new TontineMembershipFeePayment();
        payment.setId(4L);
        payment.setClientId(1L);
        payment.setAmount(new BigDecimal("300.00"));
        payment.setStatus(TontineMembershipFeeStatus.IN_PROGRESS);
        payment.setMembershipRequestId(8L);
        payment.setCommercialUsername("COM001");
        when(payments.findById(4L)).thenReturn(Optional.of(payment));
        TontineMembershipRequest request = new TontineMembershipRequest();
        request.setId(8L);
        request.setStatus(TontineRequestStatus.PENDING);
        when(requests.findById(8L)).thenReturn(Optional.of(request));

        service.applyGatewaySuccess(4L, "OP-1");
        service.applyGatewaySuccess(4L, "OP-1");

        assertEquals(TontineMembershipFeeStatus.COLLECTED, payment.getStatus());
        assertEquals(TontineMembershipFeeStatus.COLLECTED, request.getMembershipFeeStatus());
        verify(events).publishEvent(any());
    }

    @Test
    void rejectedRequestAfterCollectionOpensARefund() {
        TontineMembershipRequest request = new TontineMembershipRequest();
        request.setId(8L);
        request.setMembershipFeeAmount(new BigDecimal("300"));
        TontineMembershipFeePayment payment = new TontineMembershipFeePayment();
        payment.setId(4L);
        payment.setStatus(TontineMembershipFeeStatus.COLLECTED);
        payment.setAmount(new BigDecimal("300"));
        payment.setCashRecorded(true);
        payment.setCommercialUsername("COM001");
        when(payments.findFirstByMembershipRequestIdAndStatusInOrderByIdDesc(any(), any()))
                .thenReturn(Optional.of(payment));

        service.onRequestClosedWithoutMember(request, "Demande refusée après paiement du droit d'entrée.");

        assertEquals(TontineMembershipFeeStatus.REFUND_DUE, payment.getStatus());
        assertEquals(TontineMembershipFeeStatus.REFUND_DUE, request.getMembershipFeeStatus());
    }

    @Test
    void staffFeeRequiresConfirmationWhenTheTariffIsPositive() {
        TontineSession session = new TontineSession();
        session.setMembershipFeeStaff(new BigDecimal("500"));
        TontineMember member = new TontineMember();
        Client client = new Client();
        client.setTontineCollector("COM001");

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.collectStaffFee(member, session, client, new BigDecimal("500"), false));
        assertEquals("Confirmez l'encaissement du droit d'entrée de 500 FCFA.", error.getMessage());
        verify(payments, never()).save(any());
    }

    @Test
    void approvalKeepsTheFeeAskedWithTheRequestWhenTheTariffChangedSince() {
        TontineMembershipRequest request = new TontineMembershipRequest();
        request.setId(8L);
        request.setMembershipFeeAmount(new BigDecimal("300.00"));
        request.setMembershipFeeStatus(TontineMembershipFeeStatus.NOT_REQUIRED);
        com.optimize.elykia.tontine.domain.TontineMember member = new com.optimize.elykia.tontine.domain.TontineMember();
        member.setMembershipFeeAmount(new BigDecimal("500.00"));

        service.collectDeclaredFeeOnApproval(request, member, "COM001");

        assertEquals(0, member.getMembershipFeeAmount().compareTo(new BigDecimal("300")));
    }

    @Test
    void rejectedRequestAfterAManualDeclarationStaysToBeRefunded() {
        TontineMembershipRequest request = new TontineMembershipRequest();
        request.setId(8L);
        request.setMembershipFeeAmount(new BigDecimal("300"));
        TontineMembershipFeePayment payment = new TontineMembershipFeePayment();
        payment.setId(4L);
        payment.setStatus(TontineMembershipFeeStatus.DECLARED);
        payment.setAmount(new BigDecimal("300"));
        when(payments.findFirstByMembershipRequestIdAndStatusInOrderByIdDesc(any(), any()))
                .thenReturn(Optional.of(payment));

        service.onRequestClosedWithoutMember(request, "Demande refusée après paiement du droit d'entrée.");

        assertEquals(TontineMembershipFeeStatus.REFUND_DUE, payment.getStatus());
        assertEquals(TontineMembershipFeeStatus.REFUND_DUE, request.getMembershipFeeStatus());
        verify(events, never()).publishEvent(any());
    }
}
