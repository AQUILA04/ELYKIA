package com.optimize.common.securities.security.oauth2;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.AccountPermission;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.models.UserProfil;
import com.optimize.common.securities.repository.UserAccountRepository;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2LocalUserResolverTest {

    @Mock private UserRepository userRepository;
    @Mock private UserAccountRepository userAccountRepository;

    private SecurityAuthProperties properties;
    private OAuth2LocalUserResolver resolver;

    @BeforeEach
    void setUp() {
        properties = new SecurityAuthProperties();
        resolver = new OAuth2LocalUserResolver(userRepository, userAccountRepository, properties);
    }

    @Test
    void resolvesByPreferredUsernameAndAutoLinksSubjectAndHydratesDbPermissions() {
        User user = activeUser(10L, "com001", "com001@elykia.tg", "PROMOTER", 4L);
        when(userRepository.findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject("https://auth.test", "sub-123"))
                .thenReturn(Optional.empty());
        when(userRepository.findByUserAccount_usernameIgnoreCase("com001")).thenReturn(Optional.of(user));

        Jwt jwt = buildJwt("https://auth.test", "sub-123", Map.of("preferred_username", "com001"));
        UserDetailsImpl details = resolver.resolve(jwt);

        assertThat(details.getUsername()).isEqualTo("com001");
        assertThat(details.getProfil()).isEqualTo("PROMOTER");
        assertThat(details.getAgencyId()).isEqualTo(4L);
        assertThat(details.getAuthorities()).extracting("authority").containsExactly("ROLE_CONSULT_CREDIT");
        assertThat(user.getUserAccount().getOauth2Subject()).isEqualTo("sub-123");
        assertThat(user.getUserAccount().getOauth2Issuer()).isEqualTo("https://auth.test");
        verify(userAccountRepository).save(user.getUserAccount());
    }

    @Test
    void rejectsUnverifiedEmailLookupToPreventAccountTakeover() {
        when(userRepository.findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject(any(), any()))
                .thenReturn(Optional.empty());
        when(userRepository.findByUserAccount_usernameIgnoreCase(any())).thenReturn(Optional.empty());

        Jwt jwt = buildJwt("https://auth.test", "sub-evil", Map.of(
                "preferred_username", "unknown",
                "email", "admin@elykia.tg",
                "email_verified", false
        ));

        assertThatThrownBy(() -> resolver.resolve(jwt)).isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void allowsVerifiedEmailLookupWhenEnabled() {
        User user = activeUser(1L, "admin", "admin@elykia.tg", "ADMIN", null);
        when(userRepository.findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject(any(), any()))
                .thenReturn(Optional.empty());
        when(userRepository.findByUserAccount_usernameIgnoreCase(any())).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("admin@elykia.tg")).thenReturn(Optional.of(user));

        Jwt jwt = buildJwt("https://auth.test", "sub-admin", Map.of(
                "preferred_username", "external-login",
                "email", "admin@elykia.tg",
                "email_verified", true
        ));

        UserDetailsImpl details = resolver.resolve(jwt);
        assertThat(details.getUsername()).isEqualTo("admin");
    }

    @Test
    void rejectsDisabledLocalUserEvenWithValidOAuth2Token() {
        User user = activeUser(2L, "disabledUser", "d@elykia.tg", "PROMOTER", 1L);
        user.getUserAccount().setActive(false);
        when(userRepository.findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject("https://auth.test", "sub-2"))
                .thenReturn(Optional.of(user));

        Jwt jwt = buildJwt("https://auth.test", "sub-2", Map.of("preferred_username", "disabledUser"));
        assertThatThrownBy(() -> resolver.resolve(jwt)).isInstanceOf(DisabledException.class);
    }

    @Test
    void rebindsSubjectAfterTheOauth2LinkWasRemoved() {
        User user = activeUser(4L, "com003", "c3@elykia.tg", "PROMOTER", 1L);
        when(userRepository.findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject("https://auth.test", "sub-new"))
                .thenReturn(Optional.empty());
        when(userRepository.findByUserAccount_usernameIgnoreCase("com003")).thenReturn(Optional.of(user));

        Jwt jwt = buildJwt("https://auth.test", "sub-new", Map.of("preferred_username", "com003"));
        UserDetailsImpl details = resolver.resolve(jwt);

        assertThat(details.getUsername()).isEqualTo("com003");
        assertThat(user.getUserAccount().getOauth2Subject()).isEqualTo("sub-new");
        assertThat(user.getUserAccount().getOauth2Issuer()).isEqualTo("https://auth.test");
        verify(userAccountRepository).save(user.getUserAccount());
    }

    @Test
    void rejectsDifferentSubjectWhenAccountIsAlreadyBound() {
        User user = activeUser(3L, "com002", "c2@elykia.tg", "PROMOTER", 1L);
        user.getUserAccount().setOauth2Issuer("https://auth.test");
        user.getUserAccount().setOauth2Subject("sub-original");

        when(userRepository.findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject("https://auth.test", "sub-hijack"))
                .thenReturn(Optional.empty());
        when(userRepository.findByUserAccount_usernameIgnoreCase("com002")).thenReturn(Optional.of(user));

        Jwt jwt = buildJwt("https://auth.test", "sub-hijack", Map.of("preferred_username", "com002"));
        assertThatThrownBy(() -> resolver.resolve(jwt)).isInstanceOf(BadCredentialsException.class);
    }

    private static Jwt buildJwt(String issuer, String subject, Map<String, Object> extra) {
        Map<String, Object> claims = new HashMap<>(extra);
        claims.put("iss", issuer);
        claims.put("sub", subject);
        return new Jwt("raw", Instant.now(), Instant.now().plusSeconds(600), Map.of("alg", "RS256"), claims);
    }

    private static User activeUser(Long id, String username, String email, String profilName, Long agencyId) {
        UserProfil profil = new UserProfil();
        profil.setId(1L);
        profil.setName(profilName);

        UserPermission perm = new UserPermission();
        perm.setId(1L);
        perm.setName("ROLE_CONSULT_CREDIT");

        UserAccount account = new UserAccount();
        account.setId(id);
        account.setUsername(username);
        account.setPassword("enc");
        account.setActive(true);
        account.setUserProfil(profil);
        account.setCurrentAgencyId(agencyId);
        account.setPermissions(Set.of(new AccountPermission(account, perm)));

        User user = new User("Jean", "Dupont", "M", email, "90123456", account);
        user.setId(id);
        user.setState(State.ENABLED);
        return user;
    }
}
