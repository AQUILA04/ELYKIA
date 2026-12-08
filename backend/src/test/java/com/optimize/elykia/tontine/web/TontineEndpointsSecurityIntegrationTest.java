package com.optimize.elykia.tontine.web;

import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.integration.IntegrationTestSupport;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.application.*;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionClosure;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * Lot 1 — Invariant K15 : vérifie l'application réelle des annotations {@code @PreAuthorize}
 * sur les contrôleurs Tontine historiques et v2 (refus {@link AccessDeniedException} sans permission,
 * accès accordé avec la permission dédiée).
 */
@SpringBootTest
@ActiveProfiles("test")
class TontineEndpointsSecurityIntegrationTest extends IntegrationTestSupport {

    @Autowired private TontineV2SessionAndDashboardController v2SessionController;
    @Autowired private TontineV2MemberAndCollectionController v2MemberController;
    @Autowired private TontineV2OrderAndSelfServiceController v2OrderController;
    @Autowired private TontineSessionController legacySessionController;
    @Autowired private StockTontineRequestController legacyStockRequestController;
    @Autowired private StockTontineReturnController legacyStockReturnController;

    @MockitoBean private TontineDashboardV2Service dashboardService;
    @MockitoBean private TontineSessionClosureService closureService;
    @MockitoBean private TontineSettings tontineSettings;
    @MockitoBean private TontineMemberSettlementService settlementService;
    @MockitoBean private TontineCollectionCancelRequestService cancelRequestService;
    @MockitoBean private TontineSyncRejectionService syncRejectionService;
    @MockitoBean private TontineAdminToolApprovalService adminToolApprovalService;
    @MockitoBean private TontineMembershipRequestService membershipRequestService;
    @MockitoBean private TontineDeliveryService deliveryService;
    @MockitoBean private com.optimize.elykia.tontine.api.TontineSelfServiceClientPort selfServiceClientPort;

    @BeforeEach
    void stubServices() {
        when(dashboardService.getDashboard(any(), anyString())).thenReturn(null);
        TontineSession active = new TontineSession();
        active.setId(1L);
        active.setStatus(TontineSessionStatus.ACTIVE);
        when(closureService.closeSession(anyLong(), anyBoolean(), any())).thenReturn(new TontineSessionClosure());
        when(closureService.extendSession(anyLong(), any(), anyString())).thenReturn(active);
        when(closureService.reopenSession(anyLong(), anyString(), anyBoolean())).thenReturn(active);
        when(tontineSettings.snapshot()).thenReturn(new TontineSettings.TontineSettingsSnapshot(false, 7, 15, 5, true, "V3"));
        when(tontineSettings.update(any(), any(), any(), any(), any()))
                .thenReturn(new TontineSettings.TontineSettingsSnapshot(false, 7, 15, 5, true, "V3"));
        when(syncRejectionService.search(any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(Page.empty());
        when(cancelRequestService.search(any(), any(), any(), any())).thenReturn(Page.empty());
        when(deliveryService.validateSelected(anyList())).thenReturn(1);
        when(deliveryService.markReady(anyLong(), any())).thenReturn(null);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unauthorizedCaller_isRejectedOnAllSensitiveTontineEndpoints() {
        authenticate("com01", "PROMOTER", "ROLE_CONSULT_CREDIT");

        assertThatThrownBy(() -> v2SessionController.dashboard(null, "MONTH"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2SessionController.closeSession(1L, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2SessionController.reopenSession(1L,
                new TontineV2SessionAndDashboardController.ReopenSessionRequest("motif", false)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2SessionController.updateSettings(
                new TontineV2SessionAndDashboardController.UpdateSettingsRequest(false, 7, 15, 5, true)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2MemberController.settleWithoutDelivery(1L,
                new TontineV2MemberAndCollectionController.SettleMemberRequest("motif")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2MemberController.decideCancelRequest(1L,
                new TontineV2MemberAndCollectionController.DecisionRequest(true, "ok")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2OrderController.markOrderReady(1L, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2OrderController.deliverToClient(1L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> legacySessionController.getAllSessions())
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> legacyStockRequestController.getAll(null, null, null, PageRequest.of(0, 10)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> legacyStockReturnController.getAll(null, null, null, PageRequest.of(0, 10)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void fineGrainedPermissions_grantExactAccessOnlyToMatchingOperations() {
        // Commercial : peut demander une annulation, ne peut pas décider ni rouvrir une session
        authenticate("com03", "PROMOTER", UserPermissionConstant.TONTINE_COLLECT, UserPermissionConstant.TONTINE_COLLECTION_CANCEL_REQUEST);
        assertThat(v2SessionController.dashboard(null, "MONTH").getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> v2MemberController.decideCancelRequest(1L,
                new TontineV2MemberAndCollectionController.DecisionRequest(true, "ok")))
                .isInstanceOf(AccessDeniedException.class);

        // Gestionnaire : peut clôturer et prolonger, mais ne peut pas rouvrir (réservé ADM)
        authenticate("ges01", "GESTIONNAIRE",
                UserPermissionConstant.CONSULT_TONTINE,
                UserPermissionConstant.TONTINE_SESSION_MANAGE,
                UserPermissionConstant.TONTINE_SESSION_CLOSE,
                UserPermissionConstant.TONTINE_SETTINGS);
        assertThat(v2SessionController.closeSession(1L, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(v2SessionController.extendSession(1L,
                new TontineV2SessionAndDashboardController.ExtendSessionRequest(LocalDate.of(2026, 12, 15), "motif"))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(v2SessionController.updateSettings(
                new TontineV2SessionAndDashboardController.UpdateSettingsRequest(false, 7, 15, 5, true))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> v2SessionController.reopenSession(1L,
                new TontineV2SessionAndDashboardController.ReopenSessionRequest("motif", false)))
                .isInstanceOf(AccessDeniedException.class);

        // Magasinier : peut marquer une commande READY, pas valider en masse ni livrer au client
        authenticate("mag01", "MAGASINIER", UserPermissionConstant.STOREKEEPER);
        assertThat(v2OrderController.markOrderReady(1L, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> v2OrderController.deliverToClient(1L))
                .isInstanceOf(AccessDeniedException.class);

        // Administrateur : peut rouvrir une session et décider une annulation
        authenticate("adm01", "ADMIN",
                UserPermissionConstant.TONTINE_SESSION_REOPEN,
                UserPermissionConstant.TONTINE_COLLECTION_CANCEL);
        assertThat(v2SessionController.reopenSession(1L,
                new TontineV2SessionAndDashboardController.ReopenSessionRequest("motif ADM", false))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(v2MemberController.listCancelRequests(null, null, PageRequest.of(0, 10)).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        // Client espace client : accès au libre-service statement, refusé sur le back-office
        // Le client agit pour lui-même : l'identifiant vient de sa session, un autre client est refusé.
        authenticate("cli01", "CLIENT", "ROLE_CLIENT");
        when(selfServiceClientPort.currentClientId()).thenReturn(1L);
        assertThat(v2OrderController.clientStatement(null, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(v2OrderController.clientStatement(1L, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> v2OrderController.clientStatement(2L, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> v2MemberController.listSyncRejections(null, null, false, null, null, PageRequest.of(0, 10)))
                .isInstanceOf(AccessDeniedException.class);
    }

    private static void authenticate(String username, String profile, String... permissions) {
        List<SimpleGrantedAuthority> authorities = Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList();
        UserDetailsImpl principal = new UserDetailsImpl(1L, username, username + "@test.local", "x", authorities, profile);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }
}
