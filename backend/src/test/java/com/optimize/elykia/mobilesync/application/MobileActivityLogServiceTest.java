package com.optimize.elykia.mobilesync.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.mobilesync.domain.MobileActivityLog;
import com.optimize.elykia.mobilesync.domain.MobileActivityRateLimitExceededException;
import com.optimize.elykia.mobilesync.infrastructure.MobileActivityLogRepository;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogBatchRequest;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogEventDto;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MobileActivityLogServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-31T08:00:00Z");

    @Mock
    private MobileActivityLogRepository repository;
    @Mock
    private SecurityAuthFacade securityAuthFacade;
    @Mock
    private EntityManager entityManager;
    @Mock
    private PlatformTransactionManager transactionManager;

    private MobileActivityLogService service;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        service = new MobileActivityLogService(repository, securityAuthFacade, entityManager, fixedClock, transactionManager);
        ReflectionTestUtils.setField(service, "retentionDays", 180);
        ReflectionTestUtils.setField(service, "anonymousRateLimitPerMinute", 60);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void ingestMobileBatch_authenticatedUser_persistsIdentityProfilAgencyAndSanitizesMetadata() {
        UserDetailsImpl user = new UserDetailsImpl(10L, "com001", "com001@test.tg", "pwd", List.of(), "PROMOTER", 42L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        UUID eventId = UUID.randomUUID();
        MobileActivityLogEventDto dto = new MobileActivityLogEventDto();
        dto.setEventId(eventId);
        dto.setOccurredAt("2026-12-31T07:45:00Z");
        dto.setCategory("BUSINESS");
        dto.setEventType("RECOVERY_RECORDED");
        dto.setEntityType("RECOVERY");
        dto.setEntityUid("rec-uid-1");
        dto.setOffline(true);
        dto.setDeviceId("dev-1");
        dto.setSessionId("sess-1");
        dto.setPlatform("android");
        dto.setAppVersion("3.20.0");
        dto.setScreen("/tabs/recovery");
        dto.setMessage("Recouvrement saisi hors ligne");
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("amount", 15000);
        meta.put("password", "secret");
        meta.put("accessToken", "jwt-abc");
        meta.put("cardPhoto", "base64...");
        meta.put("challengeCode", "ABC123");
        meta.put("nestedPayload", Map.of("huge", "x".repeat(400)));
        for (int i = 0; i < 35; i++) {
            meta.put("extraKey" + i, i);
        }
        dto.setMetadata(meta);

        MobileActivityLogBatchRequest req = new MobileActivityLogBatchRequest();
        req.setEvents(List.of(dto));

        when(repository.findExistingEventIds(anyCollection())).thenReturn(Set.of());

        int accepted = service.ingestMobileBatch(req, null);

        assertThat(accepted).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MobileActivityLog>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        MobileActivityLog saved = captor.getValue().get(0);
        assertThat(saved.getEventId()).isEqualTo(eventId);
        assertThat(saved.getOccurredAt()).isEqualTo(Instant.parse("2026-12-31T07:45:00Z"));
        assertThat(saved.getReceivedAt()).isEqualTo(FIXED_NOW);
        assertThat(saved.getSource()).isEqualTo("MOBILE_APP");
        assertThat(saved.getUsername()).isEqualTo("com001");
        assertThat(saved.getActorProfil()).isEqualTo("PROMOTER");
        assertThat(saved.getAgencyId()).isEqualTo(42L);
        assertThat(saved.isOffline()).isTrue();
        assertThat(saved.getMetadata()).hasSize(MobileActivityLogService.MAX_METADATA_KEYS);
        assertThat(saved.getMetadata()).doesNotContainKeys("password", "accessToken", "cardPhoto", "challengeCode");
        assertThat(String.valueOf(saved.getMetadata().get("nestedPayload"))).endsWith("…[truncated]");
    }

    @Test
    void ingestMobileBatch_deduplicatesExistingAndInBatchDuplicates() {
        UserDetailsImpl user = new UserDetailsImpl(11L, "rm01", "rm01@test.tg", "pwd", List.of(), "RECOVERY_MANAGER", 7L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        UUID existingId = UUID.randomUUID();
        UUID newId = UUID.randomUUID();

        MobileActivityLogEventDto e1 = event(existingId, "RM_ACTION", "RM_FIELD_VISIT_RECORDED");
        MobileActivityLogEventDto e2 = event(newId, "RM_ACTION", "RM_PAYMENT_PROMISE_RECORDED");
        MobileActivityLogEventDto e3 = event(newId, "RM_ACTION", "RM_PAYMENT_PROMISE_RECORDED");

        MobileActivityLogBatchRequest req = new MobileActivityLogBatchRequest();
        req.setEvents(List.of(e1, e2, e3));

        when(repository.findExistingEventIds(anyCollection())).thenReturn(Set.of(existingId));

        int accepted = service.ingestMobileBatch(req, null);

        assertThat(accepted).isEqualTo(1);
    }

    @Test
    void ingestMobileBatch_anonymousPreAuthWhitelistSucceeds() {
        MobileActivityLogEventDto allowed = event(UUID.randomUUID(), "AUTH", "LOGIN_FAILED");

        MobileActivityLogBatchRequest req = new MobileActivityLogBatchRequest();
        req.setEvents(List.of(allowed));
        when(repository.findExistingEventIds(anyCollection())).thenReturn(Set.of());

        int accepted = service.ingestMobileBatch(req, null);

        assertThat(accepted).isEqualTo(1);
    }

    @Test
    void ingestMobileBatch_rejectsWith401WhenBearerIsExpiredOrEventIsProtected() {
        // Cas 1 : Bearer expiré envoyé par le téléphone après une tournée hors ligne -> doit lever BadCredentials (401)
        when(securityAuthFacade.authenticateBearerToken("expired-jwt")).thenReturn(Optional.empty());
        MobileActivityLogBatchRequest offlineBusinessBatch = new MobileActivityLogBatchRequest();
        offlineBusinessBatch.setEvents(List.of(event(UUID.randomUUID(), "BUSINESS", "RECOVERY_RECORDED")));

        assertThatThrownBy(() -> service.ingestMobileBatch(offlineBusinessBatch, "Bearer expired-jwt"))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(repository);

        // Cas 2 : Événement métier sans aucun Bearer -> doit aussi lever BadCredentials (401)
        assertThatThrownBy(() -> service.ingestMobileBatch(offlineBusinessBatch, null))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void ingestMobileBatch_enforcesAnonymousIpRateLimit() {
        ReflectionTestUtils.setField(service, "anonymousRateLimitPerMinute", 2);
        when(repository.findExistingEventIds(anyCollection())).thenReturn(Set.of());

        MobileActivityLogBatchRequest b1 = new MobileActivityLogBatchRequest();
        b1.setEvents(List.of(
                event(UUID.randomUUID(), "AUTH", "APP_OPEN"),
                event(UUID.randomUUID(), "AUTH", "LOGIN_FAILED")));
        assertThat(service.ingestMobileBatch(b1, null)).isEqualTo(2);

        MobileActivityLogBatchRequest b2 = new MobileActivityLogBatchRequest();
        b2.setEvents(List.of(event(UUID.randomUUID(), "AUTH", "LOGIN_FAILED")));
        assertThatThrownBy(() -> service.ingestMobileBatch(b2, null))
                .isInstanceOf(MobileActivityRateLimitExceededException.class);
    }

    @Test
    void ingestMobileBatch_rejectsBatchLargerThanMax() {
        List<MobileActivityLogEventDto> tooMany = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            tooMany.add(event(UUID.randomUUID(), "AUTH", "APP_OPEN"));
        }
        MobileActivityLogBatchRequest req = new MobileActivityLogBatchRequest();
        req.setEvents(tooMany);

        assertThatThrownBy(() -> service.ingestMobileBatch(req, null))
                .isInstanceOf(CustomValidationException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void sessionTimeline_usesSpecificationWithoutNullableJpqlParameters() {
        MobileActivityLog logEntity = new MobileActivityLog();
        logEntity.setId(1L);
        logEntity.setEventId(UUID.randomUUID());
        logEntity.setOccurredAt(FIXED_NOW);
        logEntity.setReceivedAt(FIXED_NOW);
        logEntity.setSource("MOBILE_APP");
        logEntity.setCategory("RM_ACTION");
        logEntity.setEventType("RM_FIELD_VISIT_RECORDED");
        logEntity.setSessionId("sess-1");

        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(logEntity)));

        var timeline = service.sessionTimeline("sess-1", 12L, null, null, 500);
        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getEventType()).isEqualTo("RM_FIELD_VISIT_RECORDED");
    }

    @Test
    void purgeExpired_deletesRowsOlderThanRetentionDays() {
        when(repository.deleteOlderThan(any())).thenReturn(14);

        int deleted = service.purgeExpired();

        assertThat(deleted).isEqualTo(14);
        Instant expectedCutoff = FIXED_NOW.minusSeconds(180L * 24L * 3600L);
        verify(repository).deleteOlderThan(expectedCutoff);
    }

    @Test
    void recordServerEvent_swallowsCommitFailureAndBoundsHeadersToColumnSizes() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Elykia-Platform", "p".repeat(64));
        request.addHeader("X-Elykia-App-Version", "v".repeat(64));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        doThrow(new UnexpectedRollbackException("rollback")).when(transactionManager).commit(any());

        assertThatCode(() -> service.recordServerEvent(
                "SYNC", "SYNC_PUSH_PROCESSED", "com001", "PROMOTER", 1L, "SYNC_BATCH", null, "ok", null))
                .doesNotThrowAnyException();

        ArgumentCaptor<MobileActivityLog> saved = ArgumentCaptor.forClass(MobileActivityLog.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getPlatform()).hasSize(20);
        assertThat(saved.getValue().getAppVersion()).hasSize(40);
    }

    @Test
    void ingestMobileBatch_spoofedForwardedForDoesNotBypassTheAnonymousLimit() {
        ReflectionTestUtils.setField(service, "anonymousRateLimitPerMinute", 1);
        when(repository.findExistingEventIds(anyCollection())).thenReturn(Set.of());

        assertThat(service.ingestMobileBatch(anonymousBatchFrom("10.0.0.1", "1.1.1.1"), null)).isEqualTo(1);
        assertThatThrownBy(() -> service.ingestMobileBatch(anonymousBatchFrom("10.0.0.1", "2.2.2.2"), null))
                .isInstanceOf(MobileActivityRateLimitExceededException.class);
    }

    @Test
    void ingestMobileBatch_capsAnonymousEventsAcrossAllAddresses() {
        ReflectionTestUtils.setField(service, "anonymousGlobalRateLimitPerMinute", 1);
        when(repository.findExistingEventIds(anyCollection())).thenReturn(Set.of());

        assertThat(service.ingestMobileBatch(anonymousBatchFrom("10.0.0.1", "1.1.1.1"), null)).isEqualTo(1);
        assertThatThrownBy(() -> service.ingestMobileBatch(anonymousBatchFrom("10.0.0.2", "2.2.2.2"), null))
                .isInstanceOf(MobileActivityRateLimitExceededException.class);
    }

    private static MobileActivityLogBatchRequest anonymousBatchFrom(String realIp, String forwardedFor) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Real-IP", realIp);
        request.addHeader("X-Forwarded-For", forwardedFor);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        MobileActivityLogBatchRequest batch = new MobileActivityLogBatchRequest();
        batch.setEvents(List.of(event(UUID.randomUUID(), "AUTH", "LOGIN_FAILED")));
        return batch;
    }

    private static MobileActivityLogEventDto event(UUID id, String category, String eventType) {
        MobileActivityLogEventDto dto = new MobileActivityLogEventDto();
        dto.setEventId(id);
        dto.setCategory(category);
        dto.setEventType(eventType);
        return dto;
    }
}
