package com.optimize.elykia.mobilesync.web;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.mobilesync.application.MobileActivityLogService;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogDto;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSearchCriteria;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSummaryDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MobileActivityLogAdminControllerTest {

    @Mock
    private MobileActivityLogService activityLogService;

    @InjectMocks
    private MobileActivityLogAdminController controller;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        AgencyContext.clear();
    }

    @Test
    void search_agencyBoundAuditor_overridesRequestedAgencyId() {
        UserDetailsImpl user = new UserDetailsImpl(1L, "auditor_ag1", "a@test.tg", "pwd", List.of(), "GESTIONNAIRE", 12L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        when(activityLogService.search(any(), any())).thenReturn(new PageImpl<>(List.of()));

        controller.search(
                MobileActivityLogSearchCriteria.builder()
                        .actorProfil("PROMOTER")
                        .agencyId(99L)
                        .offline(true)
                        .build(),
                PageRequest.of(0, 50));

        ArgumentCaptor<MobileActivityLogSearchCriteria> captor = ArgumentCaptor.forClass(MobileActivityLogSearchCriteria.class);
        verify(activityLogService).search(captor.capture(), any());
        assertThat(captor.getValue().getAgencyId()).isEqualTo(12L);
        assertThat(captor.getValue().getActorProfil()).isEqualTo("PROMOTER");
        assertThat(captor.getValue().getOffline()).isTrue();
    }

    @Test
    void search_globalAdmin_usesRequestedAgencyIdOrContext() {
        UserDetailsImpl admin = new UserDetailsImpl(2L, "admin", "admin@test.tg", "pwd", List.of(), "ADMIN", null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, List.of()));

        when(activityLogService.search(any(), any())).thenReturn(new PageImpl<>(List.of()));

        controller.search(
                MobileActivityLogSearchCriteria.builder()
                        .username("rm01")
                        .agencyId(55L)
                        .build(),
                PageRequest.of(0, 50));

        ArgumentCaptor<MobileActivityLogSearchCriteria> captor = ArgumentCaptor.forClass(MobileActivityLogSearchCriteria.class);
        verify(activityLogService).search(captor.capture(), any());
        assertThat(captor.getValue().getAgencyId()).isEqualTo(55L);
        assertThat(captor.getValue().getUsername()).isEqualTo("rm01");
    }

    @Test
    void sessionTimeline_enforcesAgencyForAgencyBoundUser() {
        UserDetailsImpl user = new UserDetailsImpl(1L, "auditor_ag1", "a@test.tg", "pwd", List.of(), "GESTIONNAIRE", 12L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        when(activityLogService.sessionTimeline(eq("sess-9"), eq(12L), any(), any(), eq(500)))
                .thenReturn(List.of(MobileActivityLogDto.builder().sessionId("sess-9").build()));

        var resp = controller.sessionTimeline("sess-9", null, null, 500);
        assertThat(resp.getStatusCode().is2xxSuccessful()).isTrue();
        verify(activityLogService).sessionTimeline("sess-9", 12L, null, null, 500);
    }

    @Test
    void summary_delegatesToService() {
        when(activityLogService.summarize(any())).thenReturn(MobileActivityLogSummaryDto.builder().totalEvents(5).build());

        var resp = controller.summary(new MobileActivityLogSearchCriteria());
        assertThat(resp.getStatusCode().is2xxSuccessful()).isTrue();
        verify(activityLogService).summarize(any());
    }
}
