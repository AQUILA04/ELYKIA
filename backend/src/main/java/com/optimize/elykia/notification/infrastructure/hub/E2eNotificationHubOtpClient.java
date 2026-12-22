package com.optimize.elykia.notification.infrastructure.hub;

import com.optimize.elykia.notification.api.NotificationHubOtpClient;
import com.optimize.elykia.notification.api.NotificationHubOtpModels.OtpSendRequest;
import com.optimize.elykia.notification.api.NotificationHubOtpModels.OtpSendResponse;
import com.optimize.elykia.notification.api.NotificationHubOtpModels.OtpVerifyRequest;
import com.optimize.elykia.notification.api.NotificationHubOtpModels.OtpVerifyResponse;
import com.optimize.elykia.notification.api.NotificationHubProperties;
import org.springframework.core.env.Environment;
import tools.jackson.databind.ObjectMapper;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stub déterministe du client OTP Notification Hub, exclusivement actif sous {@code @Profile("e2e-system")}.
 * Aucun appel réseau externe n'est effectué ; les codes générés sont conservés en mémoire pour lecture par Playwright.
 */
public class E2eNotificationHubOtpClient extends NotificationHubOtpClient {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Clock clock;
    private final Map<String, StoredOtp> otpsByPhone = new ConcurrentHashMap<>();
    private final AtomicReference<String> fixedCode = new AtomicReference<>(null);

    public E2eNotificationHubOtpClient(
            NotificationHubProperties properties,
            Environment environment,
            ObjectMapper objectMapper,
            Clock clock) {
        super(properties, null, environment, objectMapper);
        this.clock = clock;
    }

    @Override
    public OtpSendResponse sendOtp(OtpSendRequest request, String idempotencyKey) {
        String phone = normalizePhone(request != null ? request.to() : null);
        String code = Optional.ofNullable(fixedCode.get()).orElseGet(this::generateSixDigitCode);
        UUID sessionId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Instant expiresAt = clock.instant().plus(DEFAULT_TTL);
        String reference = "E2E-" + code;
        otpsByPhone.put(phone, new StoredOtp(phone, code, sessionId, expiresAt, reference));
        return new OtpSendResponse(sessionId, expiresAt, notificationId, "SMS", "E2E_STUB", reference, reference);
    }

    @Override
    public OtpVerifyResponse verifyOtp(OtpVerifyRequest request) {
        if (request == null || request.to() == null || request.code() == null) {
            return new OtpVerifyResponse(false, "INVALID_REQUEST");
        }
        String phone = normalizePhone(request.to());
        StoredOtp stored = otpsByPhone.get(phone);
        if (stored == null) {
            return new OtpVerifyResponse(false, "NOT_FOUND");
        }
        if (clock.instant().isAfter(stored.expiresAt())) {
            return new OtpVerifyResponse(false, "EXPIRED");
        }
        if (!stored.code().equals(request.code().trim())) {
            return new OtpVerifyResponse(false, "INVALID_CODE");
        }
        return new OtpVerifyResponse(true, null);
    }

    public Optional<StoredOtp> getLastOtp(String phone) {
        if (phone == null || phone.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(otpsByPhone.get(normalizePhone(phone)));
    }

    public void setFixedCode(String code) {
        this.fixedCode.set(code == null || code.isBlank() ? null : code.trim());
    }

    public void clear() {
        otpsByPhone.clear();
        fixedCode.set(null);
    }

    private String generateSixDigitCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private static String normalizePhone(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("\\s+", "").trim();
    }

    public record StoredOtp(String phone, String code, UUID sessionId, Instant expiresAt, String reference) {
    }
}
