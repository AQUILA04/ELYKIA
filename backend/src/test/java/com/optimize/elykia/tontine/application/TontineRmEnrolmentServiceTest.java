package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.application.ClientCollectorAssignmentService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.RmEnrolmentDtos;
import com.optimize.elykia.tontine.web.dto.TontineMemberDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TontineRmEnrolmentServiceTest {

    private final TontineService tontineService = mock(TontineService.class);
    private final TontineMemberRepository memberRepository = mock(TontineMemberRepository.class);
    private final TontineSessionRepository sessionRepository = mock(TontineSessionRepository.class);
    private final UserService userService = mock(UserService.class);
    private TontineRmEnrolmentService service;
    private TontineMember member;

    @BeforeEach
    void setUp() {
        service = new TontineRmEnrolmentService(tontineService, mock(TontineMemberFieldControlService.class),
                memberRepository, sessionRepository, mock(ClientCollectorAssignmentService.class), userService,
                mock(TontinePackOrderGenerationService.class), Clock.systemUTC());
        Client client = mock(Client.class);
        when(client.getTontineCollector()).thenReturn("com001");
        member = new TontineMember();
        member.setClient(client);
        member.setTontineSession(new TontineSession());
        member.setState(State.ENABLED);
        member.setAcknowledgementStatus(TontineAcknowledgementStatus.PENDING);
        when(memberRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(member));
        when(memberRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    private void actingAs(String profile, String username) {
        User user = mock(User.class);
        when(user.getUsername()).thenReturn(username);
        when(user.is(anyString())).thenAnswer(call -> profile.equals(call.getArgument(0)));
        when(userService.getCurrentUser()).thenReturn(user);
    }

    @Test
    void pendingEnrolmentBlocksOrdersUntilTheClientCommercialTakesCharge() {
        assertThatThrownBy(member::requireTakenCharge).isInstanceOf(CustomValidationException.class);
        actingAs(UserProfilConstant.PROMOTER, "com001");

        service.takeCharge(1L);

        assertThat(member.getAcknowledgementStatus()).isEqualTo(TontineAcknowledgementStatus.ACKNOWLEDGED);
        member.requireTakenCharge();
    }

    @Test
    void anotherCommercialCannotTakeCharge() {
        actingAs(UserProfilConstant.PROMOTER, "com002");

        assertThatThrownBy(() -> service.takeCharge(1L)).isInstanceOf(CustomValidationException.class);
        assertThat(member.awaitsTakeCharge()).isTrue();
    }

    @Test
    void lateEnrolmentWithoutNotebookControlIsRefused() {
        TontineSession closed = new TontineSession();
        closed.setStatus(TontineSessionStatus.CLOSED);
        when(sessionRepository.findById(5L)).thenReturn(Optional.of(closed));
        TontineMemberDto dto = new TontineMemberDto();
        dto.setClientId(9L);
        dto.setSessionId(5L);

        assertThatThrownBy(() -> service.enrol(new RmEnrolmentDtos.EnrolRequest(dto, null)))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("contrôle de carnet");
        verify(tontineService, never()).registerMember(any(TontineMemberDto.class));
    }

    @Test
    void enrolmentWithContributionsCannotBeCancelled() {
        actingAs(UserProfilConstant.GESTIONNAIRE, "gest");
        member.setTotalContribution(new BigDecimal("500"));

        assertThatThrownBy(() -> service.cancel(1L)).isInstanceOf(CustomValidationException.class);
        assertThat(member.getState()).isEqualTo(State.ENABLED);
    }
}
