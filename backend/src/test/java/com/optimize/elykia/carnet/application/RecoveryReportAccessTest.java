package com.optimize.elykia.carnet.application;

import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.shared.security.UserProfilConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RecoveryReportAccessTest {

    private final RecoveryReportAccess access = new RecoveryReportAccess();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void gestionnaireProfileWithoutRoleGestionnaireAuthorityCanWorkSuperviseAndValidateCash() {
        authenticate("ges003", UserProfilConstant.GESTIONNAIRE, List.of("ROLE_CREDIT"));
        assertThat(access.canRead()).isTrue();
        assertThat(access.canWork()).isTrue();
        assertThat(access.canSupervise()).isTrue();
        assertThat(access.canValidateCash()).isTrue();
        assertThat(access.canReadCash()).isTrue();
    }

    @Test
    void recoveryManagerCanWorkAndReadCashButCannotSuperviseOrValidateCash() {
        authenticate("recov001", UserProfilConstant.RECOVERY_MANAGER, List.of("ROLE_RECOVERY_MANAGER"));
        assertThat(access.canRead()).isTrue();
        assertThat(access.canWork()).isTrue();
        assertThat(access.canReadCash()).isTrue();
        assertThat(access.canSupervise()).isFalse();
        assertThat(access.canValidateCash()).isFalse();
    }

    @Test
    void cashDeskWithRemittanceAuthorityCanValidateAndReadCashOnly() {
        authenticate("caisse01", "CAISSIER", List.of("ROLE_FINANCE_REMITTANCE_RECEIVE"));
        assertThat(access.canValidateCash()).isTrue();
        assertThat(access.canReadCash()).isTrue();
        assertThat(access.canWork()).isFalse();
        assertThat(access.canSupervise()).isFalse();
    }

    @Test
    void promoterIsDeniedAllRecoveryAccess() {
        authenticate("com001", UserProfilConstant.PROMOTER, List.of("ROLE_PROMOTER"));
        assertThat(access.canRead()).isFalse();
        assertThat(access.canWork()).isFalse();
        assertThat(access.canSupervise()).isFalse();
        assertThat(access.canValidateCash()).isFalse();
        assertThat(access.canReadCash()).isFalse();
    }

    private void authenticate(String username, String profile, List<String> authorities) {
        List<SimpleGrantedAuthority> granted = authorities.stream()
                .map(SimpleGrantedAuthority::new)
                .toList();
        UserDetailsImpl principal = new UserDetailsImpl(
                1L, username, username + "@elykia.local", "x", granted, profile);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, "x", granted));
    }
}
