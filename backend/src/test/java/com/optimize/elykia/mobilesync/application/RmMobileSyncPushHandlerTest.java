package com.optimize.elykia.mobilesync.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.carnet.application.RecoveryFieldPlanService;
import com.optimize.elykia.carnet.application.RecoveryManagerService;
import com.optimize.elykia.carnet.web.dto.CloseCreditsResponseDto;
import com.optimize.elykia.carnet.web.dto.CreditCloseResultDto;
import com.optimize.elykia.client.application.ClientCollectorAssignmentService;
import com.optimize.elykia.client.dto.BulkAssignCollectorsDto;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import com.optimize.elykia.mobilesync.infrastructure.SyncUidResolver;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationItem;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationResult;
import com.optimize.elykia.sale.application.CreditCarnetVerificationService;
import com.optimize.elykia.sale.application.CreditFieldControlService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.application.TontineMemberCarnetVerificationService;
import com.optimize.elykia.tontine.application.TontineMemberFieldControlService;
import com.optimize.elykia.tontine.application.TontineSocietyShareAdjustmentService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RmMobileSyncPushHandlerTest {

    @Mock private EntityManager entityManager;
    @Mock private SyncUidResolver uidResolver;
    @Mock private MobileSyncEventRepository eventRepository;

    @Mock private ClientCollectorAssignmentService collectorAssignmentService;
    @Mock private RecoveryFieldPlanService recoveryFieldPlanService;
    @Mock private CreditFieldControlService creditFieldControlService;
    @Mock private TontineMemberFieldControlService tontineMemberFieldControlService;
    @Mock private TontineMemberCarnetVerificationService tontineMemberCarnetVerificationService;
    @Mock private CreditCarnetVerificationService creditCarnetVerificationService;
    @Mock private TontineSocietyShareAdjustmentService societyShareAdjustmentService;
    @Mock private RecoveryManagerService recoveryManagerService;
    @Mock private com.optimize.elykia.carnet.application.RecoveryVisitAndPromiseService recoveryVisitAndPromiseService;
    @Mock private com.optimize.elykia.carnet.application.RecoveryManagerRemittanceService recoveryManagerRemittanceService;
    @Mock private com.optimize.elykia.tontine.application.TontineRmEnrolmentService tontineRmEnrolmentService;

    private RmMobileSyncPushHandler handler;

    @BeforeEach
    void setUp() {
        handler = new RmMobileSyncPushHandler(
                entityManager,
                new ObjectMapper(),
                uidResolver,
                eventRepository,
                collectorAssignmentService,
                recoveryFieldPlanService,
                creditFieldControlService,
                tontineMemberFieldControlService,
                tontineMemberCarnetVerificationService,
                creditCarnetVerificationService,
                societyShareAdjustmentService,
                recoveryManagerService,
                recoveryVisitAndPromiseService,
                recoveryManagerRemittanceService,
                tontineRmEnrolmentService
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateWith(String... authorities) {
        var granted = java.util.Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("rm001", "pwd", granted)
        );
    }

    @Test
    void supportsAllEightRmAggregateTypes() {
        assertThat(handler.supports("RM_COLLECTOR_ASSIGN")).isTrue();
        assertThat(handler.supports("RM_CLIENT_CONTACT")).isTrue();
        assertThat(handler.supports("RM_CREDIT_FIELD_CONTROL")).isTrue();
        assertThat(handler.supports("RM_TONTINE_FIELD_CONTROL")).isTrue();
        assertThat(handler.supports("RM_TONTINE_CARNET_VERIFICATION")).isTrue();
        assertThat(handler.supports("RM_CREDIT_CARNET_VERIFICATION")).isTrue();
        assertThat(handler.supports("RM_SOCIETY_SHARE")).isTrue();
        assertThat(handler.supports("RM_CLOSE_CREDIT")).isTrue();
        assertThat(handler.supports("CLIENT")).isFalse();
    }

    @Test
    void handlesCollectorAssignWithExactAuthorityCheck() {
        authenticateWith(UserPermissionConstant.ASSIGN_CLIENT_COLLECTOR);
        when(eventRepository.getSafeLatestCursor()).thenReturn(77L);

        UUID mutId = UUID.randomUUID();
        UUID opUid = UUID.randomUUID();
        MutationItem item = new MutationItem(
                mutId,
                RmMobileSyncPushHandler.RM_COLLECTOR_ASSIGN,
                opUid,
                "ASSIGN",
                Map.of(
                        "clientIds", List.of(10, 20),
                        "collector", "COM009",
                        "transferInProgressCredits", true
                ),
                List.of(), 0L, null
        );

        MutationResult result = handler.handle(item, item.payload(), "rm001");

        ArgumentCaptor<BulkAssignCollectorsDto> captor = ArgumentCaptor.forClass(BulkAssignCollectorsDto.class);
        verify(collectorAssignmentService).bulkAssignCollectors(captor.capture());
        assertThat(captor.getValue().getClientIds()).containsExactly(10L, 20L);
        assertThat(captor.getValue().getCollector()).isEqualTo("COM009");
        assertThat(captor.getValue().isTransferInProgressCredits()).isTrue();
        assertThat(result.status()).isEqualTo("APPLIED");
        assertThat(result.serverSeq()).isEqualTo(77L);
    }

    @Test
    void rejectsRmCloseCreditWithoutRecoveryManagerAuthority() {
        authenticateWith("ROLE_COMMERCIAL");
        MutationItem item = new MutationItem(
                UUID.randomUUID(),
                RmMobileSyncPushHandler.RM_CLOSE_CREDIT,
                UUID.randomUUID(),
                "CLOSE",
                Map.of("creditId", 42, "amount", 5000, "isPartial", false, "reference", "RMO-1"),
                List.of(), 0L, null
        );

        assertThatThrownBy(() -> handler.handle(item, item.payload(), "com001"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void propagatesServerCloseCreditFailureAsValidationException() {
        authenticateWith(UserPermissionConstant.RECOVERY_MANAGER);
        when(recoveryManagerService.closeCredits(any(), eq("rm001"))).thenReturn(
                CloseCreditsResponseDto.builder()
                        .successes(List.of())
                        .failures(List.of(
                                CreditCloseResultDto.builder()
                                        .creditId(42L)
                                        .errorMessage("Crédit déjà soldé")
                                        .build()
                        ))
                        .build()
        );

        MutationItem item = new MutationItem(
                UUID.randomUUID(),
                RmMobileSyncPushHandler.RM_CLOSE_CREDIT,
                UUID.randomUUID(),
                "CLOSE",
                Map.of("creditId", 42, "amount", 5000, "isPartial", false, "reference", "RMO-42"),
                List.of(), 0L, null
        );

        assertThatThrownBy(() -> handler.handle(item, item.payload(), "rm001"))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("Crédit déjà soldé");
    }

    @Test
    void handlesCarnetVerificationAndSocietyShareAndReturnsServerPayload() {
        authenticateWith(
                UserPermissionConstant.RECOVERY_MANAGER,
                UserPermissionConstant.TONTINE_CARNET_VERIFY,
                UserPermissionConstant.CREDIT_CARNET_VERIFY
        );
        when(uidResolver.latestSeqForEntity(eq(SyncEntityType.TONTINE_MEMBER), eq(91L))).thenReturn(120L);
        var memberResp = new ObjectMapper().convertValue(
                Map.of("id", 91L, "carnetVerified", true, "carnetVerifiedBy", "rm001"),
                com.optimize.elykia.tontine.web.dto.TontineMemberRespDto.class
        );
        when(tontineMemberCarnetVerificationService.setVerified(91L, true)).thenReturn(memberResp);

        MutationItem item = new MutationItem(
                UUID.randomUUID(),
                RmMobileSyncPushHandler.RM_TONTINE_CARNET_VERIFICATION,
                UUID.randomUUID(),
                "SET",
                Map.of("tontineMemberId", 91, "verified", true),
                List.of(), 0L, null
        );

        MutationResult result = handler.handle(item, item.payload(), "rm001");

        assertThat(result.status()).isEqualTo("APPLIED");
        assertThat(result.serverId()).isEqualTo(91L);
        assertThat(result.canonicalEntity()).isNotNull();
        assertThat(result.canonicalEntity().payload()).containsEntry("carnetVerified", true);
    }

    @Test
    void tontineEnrolMapsPackAndDailyStakeFromThePhone() {
        authenticateWith("ROLE_TONTINE_RM_ENROL");
        var saved = new ObjectMapper().convertValue(
                Map.of("id", 77L),
                com.optimize.elykia.tontine.web.dto.TontineMemberRespDto.class);
        when(tontineRmEnrolmentService.enrol(any())).thenReturn(saved);

        MutationItem item = new MutationItem(
                UUID.randomUUID(),
                RmMobileSyncPushHandler.RM_TONTINE_ENROL,
                UUID.randomUUID(),
                "CREATE",
                Map.of("clientId", 12, "dailyStake", 200, "packOfferId", 5, "note", "marché"),
                List.of(), 0L, null
        );

        MutationResult result = handler.handle(item, item.payload(), "rm001");

        ArgumentCaptor<com.optimize.elykia.tontine.web.dto.RmEnrolmentDtos.EnrolRequest> captor =
                ArgumentCaptor.forClass(com.optimize.elykia.tontine.web.dto.RmEnrolmentDtos.EnrolRequest.class);
        verify(tontineRmEnrolmentService).enrol(captor.capture());
        assertThat(captor.getValue().member().getClientId()).isEqualTo(12L);
        assertThat(captor.getValue().member().getAmount()).isEqualTo(200.0);
        assertThat(captor.getValue().member().getTontinePackId()).isEqualTo(5L);
        assertThat(result.status()).isEqualTo("APPLIED");
        assertThat(result.serverId()).isEqualTo(77L);
    }
}
