package com.optimize.common.securities.security.oauth2;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.repository.UserAccountRepository;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Résout un jeton OAuth2 validé cryptographiquement vers un compte local ELYKIA ({@link UserDetailsImpl})
 * en conservant la BDD ELYKIA comme source de vérité unique des permissions {@code ROLE_*},
 * du profil et de l'agence.
 */
@Service
@RequiredArgsConstructor
public class OAuth2LocalUserResolver {

    private static final Logger log = LoggerFactory.getLogger(OAuth2LocalUserResolver.class);

    private final UserRepository userRepository;
    private final UserAccountRepository userAccountRepository;
    private final SecurityAuthProperties properties;

    private Clock clock = Clock.systemDefaultZone();

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public UserDetailsImpl resolve(Jwt jwt) {
        String issuer = jwt.getIssuer() != null ? jwt.getIssuer().toString() : null;
        String subject = jwt.getSubject();

        User user = resolveUserEntity(jwt, issuer, subject)
                .orElseThrow(() -> new UsernameNotFoundException(
                        "Aucun compte ELYKIA correspondant à l'identité OAuth2 (sub=" + subject + ")"));

        UserAccount account = user.getUserAccount();
        if (account == null || !Boolean.TRUE.equals(account.getActive()) || !State.ENABLED.equals(user.getState())) {
            log.warn("OAuth2 access denied for disabled local account username={}", user.getUsername());
            throw new DisabledException("Le compte utilisateur ELYKIA est désactivé.");
        }

        verifyAndBindExternalSubject(account, issuer, subject);
        return UserDetailsImpl.build(user);
    }

    private Optional<User> resolveUserEntity(Jwt jwt, String issuer, String subject) {
        // 1. Liaison forte déjà établie par (oauth2_issuer, oauth2_subject)
        if (StringUtils.hasText(issuer) && StringUtils.hasText(subject)) {
            Optional<User> linked = userRepository.findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject(issuer, subject);
            if (linked.isPresent()) {
                return linked;
            }
        }

        // 2. Claim principal configuré (par défaut preferred_username)
        String principalClaim = properties.getOauth2().getPrincipalClaim();
        Optional<User> byPrincipalClaim = findByClaim(jwt, principalClaim);
        if (byPrincipalClaim.isPresent()) {
            return byPrincipalClaim;
        }

        // 3. Claims de repli configurés (sub, email vérifié uniquement)
        for (String fallbackClaim : properties.getOauth2().getFallbackClaims()) {
            if (Objects.equals(fallbackClaim, principalClaim)) {
                continue;
            }
            Optional<User> found = findByClaim(jwt, fallbackClaim);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private Optional<User> findByClaim(Jwt jwt, String claimName) {
        if (!StringUtils.hasText(claimName)) {
            return Optional.empty();
        }
        String value = jwt.getClaimAsString(claimName);
        if (!StringUtils.hasText(value)) {
            return Optional.empty();
        }
        String trimmed = value.trim();
        if ("email".equalsIgnoreCase(claimName)) {
            if (!properties.getOauth2().isAllowEmailLookup()) {
                return Optional.empty();
            }
            // Sécurité anti-account-takeover : n'autoriser la recherche par email que si l'IdP certifie email_verified=true
            Boolean emailVerified = jwt.getClaimAsBoolean("email_verified");
            if (!Boolean.TRUE.equals(emailVerified)) {
                log.warn("Rejected OAuth2 email lookup because email_verified is not true for subject={}", jwt.getSubject());
                return Optional.empty();
            }
            return userRepository.findByEmailIgnoreCase(trimmed);
        }
        return userRepository.findByUserAccount_usernameIgnoreCase(trimmed);
    }

    private void verifyAndBindExternalSubject(UserAccount account, String issuer, String subject) {
        if (!StringUtils.hasText(issuer) || !StringUtils.hasText(subject)) {
            return;
        }
        if (StringUtils.hasText(account.getOauth2Subject())) {
            boolean sameSubject = subject.equals(account.getOauth2Subject());
            boolean sameIssuer = !StringUtils.hasText(account.getOauth2Issuer())
                    || issuer.equals(account.getOauth2Issuer());
            if (!sameSubject || !sameIssuer) {
                log.error("Security alert: OAuth2 subject mismatch for username={} (expected {}|{}, got {}|{})",
                        account.getUsername(), account.getOauth2Issuer(), account.getOauth2Subject(), issuer, subject);
                throw new BadCredentialsException("Ce compte ELYKIA est déjà lié à une autre identité OAuth2.");
            }
            return;
        }
        if (properties.getOauth2().isAutoLinkSubject()) {
            account.setOauth2Issuer(issuer);
            account.setOauth2Subject(subject);
            account.setOauth2LinkedAt(Instant.now(clock));
            userAccountRepository.save(account);
            log.info("Bound local account username={} to OAuth2 identity issuer={} subject={}",
                    account.getUsername(), issuer, subject);
        }
    }
}
