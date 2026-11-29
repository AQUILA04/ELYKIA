package com.optimize.elykia.inventory.web;

import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.commercialstock.web.CommercialStockPreparationController;
import com.optimize.elykia.commercialstock.web.CommercialStockReturnControlController;
import com.optimize.elykia.integration.IntegrationTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les requêtes des écrans v2 (tableau de bord, demandes par étape, retours contrôlés) s'exécutent sur PostgreSQL
 * et respectent les permissions des écrans.
 */
@SpringBootTest
@ActiveProfiles("test")
class StockV2ScreensQueriesIntegrationTest extends IntegrationTestSupport {

    @Autowired private StockDashboardController dashboardController;
    @Autowired private CommercialStockPreparationController preparationController;
    @Autowired private CommercialStockReturnControlController returnController;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void storekeeper_readsDashboardRequestsAndReturns_onEveryPeriodAndStage() {
        authenticate("mag01", "MAGASINIER", "ROLE_STOREKEEPER");

        for (String period : List.of("TODAY", "WEEK", "MONTH", "YEAR")) {
            assertThat(dashboardController.dashboard(null, period).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThat(dashboardController.dashboard(1L, "MONTH").getStatusCode()).isEqualTo(HttpStatus.OK);

        for (String stage : List.of("TO_VALIDATE", "TO_PREPARE", "READY", "BACKORDER", "DELIVERED", "CLOSED")) {
            assertThat(preparationController.board(null, stage, "REQ", PageRequest.of(0, 20)).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThat(preparationController.counters(null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(preparationController.kpis(null).getStatusCode()).isEqualTo(HttpStatus.OK);

        for (String stage : List.of("TO_INSPECT", "TO_VALIDATE", "VALIDATED", "REFUSED")) {
            assertThat(returnController.board(null, stage, "RET", PageRequest.of(0, 20)).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThat(returnController.counters(null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(returnController.stats("com01", 90).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void commercial_cannotOpenTheStockScreens() {
        authenticate("com01", "COMMERCIAL", "ROLE_CREDIT");

        assertThatThrownBy(() -> dashboardController.dashboard(null, "MONTH")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> returnController.counters(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> returnController.validate(1L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> preparationController.counters(null)).isInstanceOf(AccessDeniedException.class);
    }

    private static void authenticate(String username, String profile, String... permissions) {
        List<SimpleGrantedAuthority> authorities = Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList();
        UserDetailsImpl principal = new UserDetailsImpl(1L, username, username + "@test.local", "x", authorities, profile);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }
}
