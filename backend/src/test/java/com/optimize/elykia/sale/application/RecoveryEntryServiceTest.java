package com.optimize.elykia.sale.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class RecoveryEntryServiceTest {

    private final UserService userService = mock(UserService.class);
    private final User user = mock(User.class);
    private final RecoveryEntryService service = new RecoveryEntryService(
            mock(CreditRepository.class), mock(ClientReliquatService.class), userService);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aCommercialOnlyEntersHisOwnCollections() {
        when(userService.getCurrentUser()).thenReturn(user);
        when(user.getUsername()).thenReturn("COM001");
        try (MockedStatic<CollectorAudienceSecurity> audience = mockStatic(CollectorAudienceSecurity.class)) {
            audience.when(() -> CollectorAudienceSecurity.isPromoterOnly(user)).thenReturn(true);

            assertThatCode(() -> service.assertMayEnterFor("com001")).doesNotThrowAnyException();
            assertThatThrownBy(() -> service.assertMayEnterFor("COM002")).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void theOfficeNeedsTheDedicatedPermission() {
        when(userService.getCurrentUser()).thenReturn(user);
        try (MockedStatic<CollectorAudienceSecurity> audience = mockStatic(CollectorAudienceSecurity.class)) {
            audience.when(() -> CollectorAudienceSecurity.isPromoterOnly(user)).thenReturn(false);

            assertThatThrownBy(() -> service.assertMayEnterFor("COM001")).isInstanceOf(AccessDeniedException.class);

            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "secretaire", "x",
                    List.of(new SimpleGrantedAuthority(UserPermissionConstant.RECOVERY_ENTRY_FOR_OTHERS))));

            assertThatCode(() -> service.assertMayEnterFor("COM001")).doesNotThrowAnyException();
        }
    }
}
