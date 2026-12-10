package com.optimize.common.securities.security.services;

import com.optimize.common.securities.models.RefreshToken;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.repository.RefreshTokenRepository;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.jwt.exception.TokenRefreshException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    @Value("${bezkoder.app.jwtRefreshExpirationMs}")
    private Long refreshTokenDurationMs;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UserRepository userRepository;

    private Clock clock = Clock.systemDefaultZone();

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    public Optional<RefreshToken> findByToken(String token) {
        return refreshTokenRepository.findByToken(token);
    }

    @Transactional
    public RefreshToken createRefreshToken(Long userId) {
        return createRefreshToken(userId, UUID.randomUUID().toString());
    }

    @Transactional
    public RefreshToken createRefreshToken(Long userId, String tokenFamily) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new TokenRefreshException(String.valueOf(userId), "User not found for refresh token"));
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setExpiryDate(Instant.now(clock).plusMillis(refreshTokenDurationMs));
        refreshToken.setToken(UUID.randomUUID().toString());
        refreshToken.setTokenFamily(StringUtils.hasText(tokenFamily) ? tokenFamily : UUID.randomUUID().toString());
        refreshToken.setRevoked(false);
        return refreshTokenRepository.save(refreshToken);
    }

    @Transactional
    public RefreshToken verifyExpiration(RefreshToken token) {
        if (token.isRevoked()) {
            // Replay detection: revoke the whole token family immediately
            if (StringUtils.hasText(token.getTokenFamily())) {
                log.warn("Refresh token replay detected for family={} userId={}; revoking entire family",
                        token.getTokenFamily(), token.getUser() != null ? token.getUser().getId() : null);
                refreshTokenRepository.revokeByTokenFamily(token.getTokenFamily(), Instant.now(clock));
            }
            throw new TokenRefreshException(token.getToken(), "Refresh token has been revoked. Please make a new signin request");
        }
        if (token.getExpiryDate().compareTo(Instant.now(clock)) < 0) {
            refreshTokenRepository.delete(token);
            throw new TokenRefreshException(token.getToken(), "Refresh token was expired. Please make a new signin request");
        }
        return token;
    }

    @Transactional
    public RefreshToken rotateRefreshToken(RefreshToken currentToken) {
        verifyExpiration(currentToken);
        String family = StringUtils.hasText(currentToken.getTokenFamily())
                ? currentToken.getTokenFamily()
                : UUID.randomUUID().toString();
        RefreshToken replacement = createRefreshToken(currentToken.getUser().getId(), family);
        currentToken.setRevoked(true);
        currentToken.setRevokedAt(Instant.now(clock));
        currentToken.setReplacedByToken(replacement.getToken());
        currentToken.setTokenFamily(family);
        refreshTokenRepository.save(currentToken);
        return replacement;
    }

    @Transactional
    public void revokeByToken(String rawToken) {
        if (!StringUtils.hasText(rawToken)) {
            return;
        }
        refreshTokenRepository.findByToken(rawToken).ifPresent(token -> {
            Instant now = Instant.now(clock);
            if (StringUtils.hasText(token.getTokenFamily())) {
                refreshTokenRepository.revokeByTokenFamily(token.getTokenFamily(), now);
            } else {
                token.setRevoked(true);
                token.setRevokedAt(now);
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional
    public int revokeAllByUserId(Long userId) {
        return userRepository.findById(userId)
                .map(user -> refreshTokenRepository.revokeAllByUser(user, Instant.now(clock)))
                .orElse(0);
    }

    @Transactional
    public int deleteByUserId(Long userId) {
        return userRepository.findById(userId)
                .map(refreshTokenRepository::deleteByUser)
                .orElse(0);
    }
}
