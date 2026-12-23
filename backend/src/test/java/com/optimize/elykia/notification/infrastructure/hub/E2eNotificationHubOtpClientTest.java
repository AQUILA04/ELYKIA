package com.optimize.elykia.notification.infrastructure.hub;

import com.optimize.elykia.notification.api.NotificationHubOtpModels.OtpSendRequest;
import com.optimize.elykia.notification.api.NotificationHubOtpModels.OtpVerifyRequest;
import com.optimize.elykia.notification.api.NotificationHubProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class E2eNotificationHubOtpClientTest {

    @Test
    void storesVerifiesAndExpiresOtpUsingInjectedClock() {
        NotificationHubProperties props = new NotificationHubProperties();
        props.setBaseUrl("http://localhost:1");
        props.setTenantId("e2e-system");
        props.getOauth2().setEnabled(false);

        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-21T10:00:00Z"));
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("UTC");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };

        E2eNotificationHubOtpClient client = new E2eNotificationHubOtpClient(
                props, new MockEnvironment(), JsonMapper.builder().build(), clock);
        client.setFixedCode("123456");

        var sent = client.sendOtp(OtpSendRequest.sms("+22890112233", "test"), "idem-1");
        assertEquals("E2E-123456", sent.reference());
        assertEquals("123456", client.getLastOtp("+22890112233").orElseThrow().code());

        assertTrue(client.verifyOtp(OtpVerifyRequest.of("+22890112233", "123456")).valid());
        assertFalse(client.verifyOtp(OtpVerifyRequest.of("+22890112233", "999999")).valid());

        now.set(now.get().plus(Duration.ofMinutes(15)));
        var expired = client.verifyOtp(OtpVerifyRequest.of("+22890112233", "123456"));
        assertFalse(expired.valid());
        assertEquals("EXPIRED", expired.reason());

        client.clear();
        assertTrue(client.getLastOtp("+22890112233").isEmpty());
    }
}
