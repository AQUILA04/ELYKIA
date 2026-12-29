package com.optimize.common.securities.security.services;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.config.ProfileProperties;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserOauth2UnlinkTest {

    @Mock private UserRepository userRepository;
    @Mock private UserProfilService userProfilService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ProfileProperties profileProperties;
    @Mock private UserAccountService userAccountService;
    @Mock private UserPermissionService userPermissionService;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository,
                userProfilService,
                passwordEncoder,
                profileProperties,
                userAccountService,
                userPermissionService);
    }

    @Test
    void unlinkClearsIssuerSubjectAndLinkedAt() {
        User user = userWithLink();
        when(userRepository.findById(9L)).thenReturn(Optional.of(user));

        userService.unlinkOAuth2Identity(9L);

        assertThat(user.getUserAccount().getOauth2Subject()).isNull();
        assertThat(user.getUserAccount().getOauth2Issuer()).isNull();
        assertThat(user.getUserAccount().getOauth2LinkedAt()).isNull();
        verify(userAccountService).update(user.getUserAccount());
    }

    @Test
    void unlinkIsIdempotentWhenNoLinkRemains() {
        User user = userWithLink();
        user.getUserAccount().setOauth2Issuer(null);
        user.getUserAccount().setOauth2Subject(null);
        user.getUserAccount().setOauth2LinkedAt(null);
        when(userRepository.findById(9L)).thenReturn(Optional.of(user));

        userService.unlinkOAuth2Identity(9L);

        verify(userAccountService, never()).update(user.getUserAccount());
    }

    @Test
    void unlinkRefusesAccountWithoutLoginIdentity() {
        User user = new User("Afi", "Koffi", "F", "afi@elykia.tg", "90123456", "afi", "secret");
        user.setId(9L);
        user.setUserAccount(null);
        user.setState(State.ENABLED);
        when(userRepository.findById(9L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.unlinkOAuth2Identity(9L))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("identifiant de connexion");
    }

    private static User userWithLink() {
        UserAccount account = new UserAccount();
        account.setUsername("g15");
        account.setOauth2Issuer("https://auth.test");
        account.setOauth2Subject("sub-1");
        account.setOauth2LinkedAt(Instant.parse("2026-12-29T10:00:00Z"));
        User user = new User("Afi", "Koffi", "F", "afi@elykia.tg", "90123456", account);
        user.setId(9L);
        user.setState(State.ENABLED);
        return user;
    }
}
