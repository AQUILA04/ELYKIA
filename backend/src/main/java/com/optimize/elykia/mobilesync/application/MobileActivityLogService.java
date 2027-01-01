package com.optimize.elykia.mobilesync.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.mobilesync.domain.MobileActivityLog;
import com.optimize.elykia.mobilesync.domain.MobileActivityRateLimitExceededException;
import com.optimize.elykia.mobilesync.infrastructure.MobileActivityLogRepository;
import com.optimize.elykia.mobilesync.infrastructure.MobileActivityLogSpecs;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogBatchRequest;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogDto;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogEventDto;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSearchCriteria;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSummaryDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Slf4j
public class MobileActivityLogService {

    public static final String SOURCE_MOBILE_APP = "MOBILE_APP";
    public static final String SOURCE_SERVER = "SERVER";
    public static final int MAX_BATCH = 50;
    public static final int MAX_METADATA_KEYS = 25;
    private static final int MAX_TRACKED_ANON_IPS = 4096;
    private static final long RATE_WINDOW_SECONDS = 60L;

    /**
     * Liste blanche des événements autorisés sans JWT valide (pré-authentification / appareil refusé).
     */
    public static final Set<String> ANONYMOUS_ALLOWED_EVENTS = Set.of(
            "APP_OPEN",
            "LOGIN_ATTEMPT",
            "LOGIN_FAILED",
            "DEVICE_NOT_AUTHORIZED"
    );

    private static final class IpRateWindow {
        final long windowEpochMinute;
        final AtomicInteger count = new AtomicInteger(0);

        IpRateWindow(long windowEpochMinute) {
            this.windowEpochMinute = windowEpochMinute;
        }
    }

    private final ConcurrentHashMap<String, IpRateWindow> anonymousIpWindows = new ConcurrentHashMap<>();

    private final MobileActivityLogRepository repository;
    private final SecurityAuthFacade securityAuthFacade;
    private final EntityManager entityManager;
    private final Clock clock;
    private final PlatformTransactionManager transactionManager;

    @Value("${elykia.mobile.activity-log.retention-days:180}")
    private int retentionDays;

    @Value("${elykia.mobile.activity-log.anonymous-rate-limit-per-minute:60}")
    private int anonymousRateLimitPerMinute = 60;

    /** Plafond toutes adresses confondues : tient même si l'adresse annoncée par l'appelant est falsifiée. */
    @Value("${elykia.mobile.activity-log.anonymous-global-rate-limit-per-minute:600}")
    private int anonymousGlobalRateLimitPerMinute = 600;

    private IpRateWindow anonymousGlobalWindow;

    @Transactional
    public int ingestMobileBatch(MobileActivityLogBatchRequest request, String authorizationHeader) {
        if (request == null || request.getEvents() == null || request.getEvents().isEmpty()) {
            return 0;
        }
        if (request.getEvents().size() > MAX_BATCH) {
            throw new CustomValidationException("Lot d'événements trop volumineux (max " + MAX_BATCH + ").");
        }

        boolean bearerProvided = hasBearerToken(authorizationHeader);
        UserDetailsImpl authenticatedUser = resolveUserFromContextOrBearer(authorizationHeader);

        // Anti-perte hors ligne : si le téléphone a envoyé un Bearer expiré/invalide, ou s'il envoie
        // des événements métier sans JWT valide, on refuse en 401 afin que la file SQLite locale
        // conserve 100 % des événements jusqu'au rafraîchissement du jeton.
        if (authenticatedUser == null) {
            boolean hasProtectedEvents = request.getEvents().stream()
                    .anyMatch(dto -> dto != null && !isAnonymousAllowed(dto.getEventType()));
            if (bearerProvided || hasProtectedEvents) {
                throw new BadCredentialsException(
                        "Authentification valide requise pour enregistrer ce lot d'activité mobile.");
            }
        }

        String ip = currentIp();
        if (authenticatedUser == null) {
            enforceAnonymousRateLimit(ip, request.getEvents().size());
        }
        String userAgent = currentUserAgent();

        List<UUID> ids = request.getEvents().stream()
                .map(MobileActivityLogEventDto::getEventId)
                .filter(Objects::nonNull)
                .toList();
        Set<UUID> existing = ids.isEmpty()
                ? new HashSet<>()
                : new HashSet<>(repository.findExistingEventIds(ids));

        List<MobileActivityLog> toSave = new ArrayList<>();
        Instant now = Instant.now(clock);
        for (MobileActivityLogEventDto dto : request.getEvents()) {
            if (dto == null || dto.getEventId() == null || existing.contains(dto.getEventId())) {
                continue;
            }
            MobileActivityLog entity = mapMobileEvent(dto, authenticatedUser, ip, userAgent, now);
            toSave.add(entity);
            existing.add(dto.getEventId());
        }
        if (!toSave.isEmpty()) {
            repository.saveAll(toSave);
        }
        return toSave.size();
    }

    /**
     * Ne lève jamais : un échec d'audit ne doit pas faire échouer l'opération métier déjà enregistrée.
     * La transaction est ouverte à l'intérieur du {@code try} pour que l'échec au commit soit aussi attrapé.
     */
    public void recordServerEvent(
            String category,
            String eventType,
            String username,
            String actorProfil,
            Long agencyId,
            String entityType,
            String entityUid,
            String message,
            Map<String, Object> metadata) {
        try {
            Instant now = Instant.now(clock);
            MobileActivityLog entity = new MobileActivityLog();
            entity.setEventId(UUID.randomUUID());
            entity.setOccurredAt(now);
            entity.setReceivedAt(now);
            entity.setSource(SOURCE_SERVER);
            entity.setCategory(truncate(category, 40));
            entity.setEventType(truncate(eventType, 80));
            entity.setUsername(truncate(username, 100));
            entity.setActorProfil(truncate(actorProfil, 40));
            entity.setAgencyId(agencyId);
            entity.setEntityType(truncate(entityType, 40));
            entity.setEntityUid(truncate(entityUid, 80));
            entity.setOffline(false);
            entity.setMessage(truncate(message, 1000));
            entity.setMetadata(sanitizeMetadata(metadata));
            entity.setIp(currentIp());
            entity.setUserAgent(truncate(currentUserAgent(), 512));
            entity.setDeviceId(truncate(currentHeader("X-Elykia-Device-Id"), 64));
            entity.setSessionId(truncate(currentHeader("X-Elykia-Session-Id"), 64));
            entity.setPlatform(truncate(currentHeader("X-Elykia-Platform"), 20));
            entity.setAppVersion(truncate(currentHeader("X-Elykia-App-Version"), 40));
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            transaction.executeWithoutResult(status -> repository.save(entity));
        } catch (Exception e) {
            log.warn("Failed to record mobile server activity event {}: {}", eventType, e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Page<MobileActivityLogDto> search(MobileActivityLogSearchCriteria criteria, Pageable pageable) {
        MobileActivityLogSearchCriteria normalized = normalize(criteria);
        return repository.findAll(MobileActivityLogSpecs.fromCriteria(normalized), pageable)
                .map(this::toDto);
    }

    @Transactional(readOnly = true)
    public List<MobileActivityLogDto> sessionTimeline(
            String sessionId, Long enforcedAgencyId, Instant from, Instant to, int limit) {
        if (!StringUtils.hasText(sessionId)) {
            return List.of();
        }
        int capped = Math.min(Math.max(limit, 1), 500);
        Specification<MobileActivityLog> spec = MobileActivityLogSpecs.forSessionTimeline(
                sessionId.trim(), enforcedAgencyId, from, to);
        Pageable pageable = PageRequest.of(0, capped, Sort.by(Sort.Direction.ASC, "occurredAt"));
        return repository.findAll(spec, pageable)
                .getContent()
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public MobileActivityLogSummaryDto summarize(MobileActivityLogSearchCriteria criteria) {
        MobileActivityLogSearchCriteria normalized = normalize(criteria);
        Specification<MobileActivityLog> base = MobileActivityLogSpecs.fromCriteria(normalized);

        long totalEvents = repository.count(base);
        long errorCount = repository.count(base.and(
                (root, q, cb) -> cb.equal(root.get("category"), "ERROR")));
        long syncErrorCount = repository.count(base.and(
                (root, q, cb) -> root.get("eventType").in(List.of(
                        "SYNC_BOOTSTRAP_FAILED",
                        "SYNC_PULL_FAILED",
                        "SYNC_PUSH_FAILED",
                        "SYNC_PUSH_PARTIAL_ERROR",
                        "SYNC_PUSH_REJECTED",
                        "SYNC_CONFLICT_SERVER",
                        "RM_SYNC_FAILED"
                ))));
        long authFailureCount = repository.count(base.and(
                (root, q, cb) -> root.get("eventType").in(List.of(
                        "LOGIN_FAILED",
                        "TOKEN_REFRESH_FAILED",
                        "SESSION_EXPIRED",
                        "SESSION_EXPIRED_KEPT_DATA",
                        "DEVICE_NOT_AUTHORIZED"
                ))));
        long offlineEventCount = repository.count(base.and(
                (root, q, cb) -> cb.isTrue(root.get("offline"))));

        return MobileActivityLogSummaryDto.builder()
                .from(normalized.getFrom())
                .to(normalized.getTo())
                .totalEvents(totalEvents)
                .errorCount(errorCount)
                .syncErrorCount(syncErrorCount)
                .authFailureCount(authFailureCount)
                .offlineEventCount(offlineEventCount)
                .uniqueUsers(countDistinct(base, "username"))
                .uniqueDevices(countDistinct(base, "deviceId"))
                .uniqueSessions(countDistinct(base, "sessionId"))
                .byProfil(groupCount(base, "actorProfil"))
                .byCategory(groupCount(base, "category"))
                .bySource(groupCount(base, "source"))
                .byPlatform(groupCount(base, "platform"))
                .topEventTypes(topNamed(base, "eventType", 10))
                .byAppVersion(appVersionStats(base, 15))
                .build();
    }

    @Transactional
    public int purgeExpired() {
        Instant cutoff = Instant.now(clock).minusSeconds(retentionDays * 24L * 3600L);
        return repository.deleteOlderThan(cutoff);
    }

    private void enforceAnonymousRateLimit(String ip, int eventCount) {
        if (anonymousRateLimitPerMinute <= 0) {
            return;
        }
        String clientKey = StringUtils.hasText(ip) ? ip : "unknown";
        long currentWindow = Instant.now(clock).getEpochSecond() / RATE_WINDOW_SECONDS;
        int cost = Math.max(eventCount, 1);

        if (anonymousIpWindows.size() > MAX_TRACKED_ANON_IPS) {
            anonymousIpWindows.entrySet().removeIf(entry -> entry.getValue().windowEpochMinute < currentWindow);
            if (anonymousIpWindows.size() > MAX_TRACKED_ANON_IPS) {
                anonymousIpWindows.clear();
            }
        }

        IpRateWindow window = anonymousIpWindows.compute(clientKey, (k, existing) -> {
            if (existing == null || existing.windowEpochMinute != currentWindow) {
                return new IpRateWindow(currentWindow);
            }
            return existing;
        });

        // L'adresse est contrôlée d'abord : un appelant déjà bloqué n'entame pas le budget commun.
        if (window.count.addAndGet(cost) > anonymousRateLimitPerMinute || exceedsGlobalLimit(currentWindow, cost)) {
            throw new MobileActivityRateLimitExceededException(
                    "Trop d'événements pré-authentification envoyés. Réessayez dans une minute.");
        }
    }

    private synchronized boolean exceedsGlobalLimit(long currentWindow, int cost) {
        if (anonymousGlobalWindow == null || anonymousGlobalWindow.windowEpochMinute != currentWindow) {
            anonymousGlobalWindow = new IpRateWindow(currentWindow);
        }
        return anonymousGlobalWindow.count.addAndGet(cost) > anonymousGlobalRateLimitPerMinute;
    }

    private static boolean hasBearerToken(String authorizationHeader) {
        return StringUtils.hasText(authorizationHeader)
                && authorizationHeader.startsWith("Bearer ")
                && StringUtils.hasText(authorizationHeader.substring(7).trim());
    }

    private static boolean isAnonymousAllowed(String eventType) {
        return StringUtils.hasText(eventType)
                && ANONYMOUS_ALLOWED_EVENTS.contains(eventType.trim().toUpperCase(Locale.ROOT));
    }

    private MobileActivityLog mapMobileEvent(
            MobileActivityLogEventDto dto,
            UserDetailsImpl authenticatedUser,
            String ip,
            String userAgent,
            Instant now) {
        MobileActivityLog entity = new MobileActivityLog();
        entity.setEventId(dto.getEventId());
        entity.setOccurredAt(parseInstant(dto.getOccurredAt(), now));
        entity.setReceivedAt(now);
        entity.setSource(SOURCE_MOBILE_APP);
        entity.setCategory(truncate(dto.getCategory(), 40));
        entity.setEventType(truncate(dto.getEventType(), 80));
        // Anti-usurpation : identité, profil et agence résolus exclusivement depuis le JWT valide
        if (authenticatedUser != null) {
            entity.setUsername(truncate(authenticatedUser.getUsername(), 100));
            entity.setActorProfil(truncate(authenticatedUser.getProfil(), 40));
            entity.setAgencyId(authenticatedUser.getAgencyId());
        }
        entity.setEntityType(truncate(dto.getEntityType(), 40));
        entity.setEntityUid(truncate(dto.getEntityUid(), 80));
        entity.setOffline(Boolean.TRUE.equals(dto.getOffline()));
        entity.setDeviceId(truncate(
                StringUtils.hasText(dto.getDeviceId()) ? dto.getDeviceId() : currentHeader("X-Elykia-Device-Id"), 64));
        entity.setSessionId(truncate(
                StringUtils.hasText(dto.getSessionId()) ? dto.getSessionId() : currentHeader("X-Elykia-Session-Id"), 64));
        entity.setPlatform(truncate(
                StringUtils.hasText(dto.getPlatform()) ? dto.getPlatform() : currentHeader("X-Elykia-Platform"), 20));
        entity.setAppVersion(truncate(
                StringUtils.hasText(dto.getAppVersion()) ? dto.getAppVersion() : currentHeader("X-Elykia-App-Version"), 40));
        entity.setScreen(truncate(dto.getScreen(), 200));
        entity.setHttpStatus(dto.getHttpStatus());
        entity.setMessage(truncate(dto.getMessage(), 1000));
        entity.setMetadata(sanitizeMetadata(dto.getMetadata()));
        entity.setIp(ip);
        entity.setUserAgent(truncate(userAgent, 512));
        return entity;
    }

    private UserDetailsImpl resolveUserFromContextOrBearer(String authorizationHeader) {
        Authentication contextAuth = SecurityContextHolder.getContext().getAuthentication();
        if (contextAuth != null && contextAuth.isAuthenticated()
                && contextAuth.getPrincipal() instanceof UserDetailsImpl details) {
            return details;
        }
        if (!hasBearerToken(authorizationHeader)) {
            return null;
        }
        String token = authorizationHeader.substring(7).trim();
        try {
            return securityAuthFacade.authenticateBearerToken(token)
                    .map(result -> result.authentication().getPrincipal())
                    .filter(UserDetailsImpl.class::isInstance)
                    .map(UserDetailsImpl.class::cast)
                    .orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    private MobileActivityLogSearchCriteria normalize(MobileActivityLogSearchCriteria criteria) {
        if (criteria == null) {
            return MobileActivityLogSearchCriteria.builder().build();
        }
        List<String> eventTypes = criteria.getEventTypes() == null || criteria.getEventTypes().isEmpty()
                ? null
                : criteria.getEventTypes().stream().filter(StringUtils::hasText).map(String::trim).toList();
        return MobileActivityLogSearchCriteria.builder()
                .username(blankToNull(criteria.getUsername()))
                .actorProfil(blankToNull(criteria.getActorProfil()))
                .agencyId(criteria.getAgencyId())
                .entityType(blankToNull(criteria.getEntityType()))
                .entityUid(blankToNull(criteria.getEntityUid()))
                .offline(criteria.getOffline())
                .deviceId(blankToNull(criteria.getDeviceId()))
                .sessionId(blankToNull(criteria.getSessionId()))
                .from(criteria.getFrom())
                .to(criteria.getTo())
                .category(blankToNull(criteria.getCategory()))
                .source(blankToNull(criteria.getSource()))
                .platform(blankToNull(criteria.getPlatform()))
                .appVersion(blankToNull(criteria.getAppVersion()))
                .httpStatus(criteria.getHttpStatus())
                .httpStatusFrom(criteria.getHttpStatusFrom())
                .httpStatusTo(criteria.getHttpStatusTo())
                .q(blankToNull(criteria.getQ()))
                .outcome(blankToNull(criteria.getOutcome()))
                .eventTypes(eventTypes)
                .build();
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private long countDistinct(Specification<MobileActivityLog> base, String field) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> cq = cb.createQuery(Long.class);
        Root<MobileActivityLog> root = cq.from(MobileActivityLog.class);
        cq.select(cb.countDistinct(root.get(field)));
        Predicate pred = base.toPredicate(root, cq, cb);
        Predicate notNull = cb.isNotNull(root.get(field));
        cq.where(pred == null ? notNull : cb.and(pred, notNull));
        Long result = entityManager.createQuery(cq).getSingleResult();
        return result == null ? 0L : result;
    }

    private Map<String, Long> groupCount(Specification<MobileActivityLog> base, String field) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Object[] row : queryGroupedCounts(base, field, null)) {
            if (row[0] != null) {
                out.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
            }
        }
        return out;
    }

    private List<MobileActivityLogSummaryDto.NamedCount> topNamed(
            Specification<MobileActivityLog> base, String field, int limit) {
        return queryGroupedCounts(base, field, limit).stream()
                .map(row -> MobileActivityLogSummaryDto.NamedCount.builder()
                        .name(String.valueOf(row[0]))
                        .count(((Number) row[1]).longValue())
                        .build())
                .toList();
    }

    private List<Object[]> queryGroupedCounts(
            Specification<MobileActivityLog> base, String field, Integer limit) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<MobileActivityLog> root = cq.from(MobileActivityLog.class);
        var countExpr = cb.count(root);
        cq.multiselect(root.get(field), countExpr);
        Predicate pred = base.toPredicate(root, cq, cb);
        Predicate notNull = cb.isNotNull(root.get(field));
        cq.where(pred == null ? notNull : cb.and(pred, notNull));
        cq.groupBy(root.get(field));
        if (limit != null) {
            cq.orderBy(cb.desc(countExpr));
        }
        var typed = entityManager.createQuery(cq);
        if (limit != null) {
            typed.setMaxResults(limit);
        }
        return typed.getResultList();
    }

    private List<MobileActivityLogSummaryDto.AppVersionStats> appVersionStats(
            Specification<MobileActivityLog> base, int limit) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<MobileActivityLog> root = cq.from(MobileActivityLog.class);
        var countExpr = cb.count(root);
        cq.multiselect(root.get("appVersion"), countExpr);
        Predicate pred = base.toPredicate(root, cq, cb);
        if (pred != null) {
            cq.where(pred);
        }
        cq.groupBy(root.get("appVersion"));
        cq.orderBy(cb.desc(countExpr));
        List<Object[]> rows = entityManager.createQuery(cq).setMaxResults(limit).getResultList();
        List<MobileActivityLogSummaryDto.AppVersionStats> out = new ArrayList<>();
        for (Object[] row : rows) {
            String version = row[0] == null ? "(inconnu)" : String.valueOf(row[0]);
            long count = ((Number) row[1]).longValue();
            Specification<MobileActivityLog> versionSpec = base.and((r, q, c) -> {
                if (row[0] == null) {
                    return c.isNull(r.get("appVersion"));
                }
                return c.equal(r.get("appVersion"), row[0]);
            }).and((r, q, c) -> c.equal(r.get("category"), "ERROR"));
            long errorCount = repository.count(versionSpec);
            out.add(MobileActivityLogSummaryDto.AppVersionStats.builder()
                    .appVersion(version)
                    .count(count)
                    .errorCount(errorCount)
                    .build());
        }
        return out;
    }

    private MobileActivityLogDto toDto(MobileActivityLog e) {
        return MobileActivityLogDto.builder()
                .id(e.getId())
                .eventId(e.getEventId())
                .occurredAt(e.getOccurredAt())
                .receivedAt(e.getReceivedAt())
                .source(e.getSource())
                .category(e.getCategory())
                .eventType(e.getEventType())
                .username(e.getUsername())
                .actorProfil(e.getActorProfil())
                .agencyId(e.getAgencyId())
                .entityType(e.getEntityType())
                .entityUid(e.getEntityUid())
                .offline(e.isOffline())
                .deviceId(e.getDeviceId())
                .sessionId(e.getSessionId())
                .platform(e.getPlatform())
                .appVersion(e.getAppVersion())
                .screen(e.getScreen())
                .httpStatus(e.getHttpStatus())
                .message(e.getMessage())
                .metadata(e.getMetadata())
                .ip(e.getIp())
                .userAgent(e.getUserAgent())
                .build();
    }

    private static Instant parseInstant(String raw, Instant fallback) {
        if (!StringUtils.hasText(raw)) {
            return fallback;
        }
        try {
            return Instant.parse(raw);
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    public static Map<String, Object> sanitizeMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : metadata.entrySet()) {
            if (out.size() >= MAX_METADATA_KEYS) {
                break;
            }
            String key = entry.getKey();
            if (key == null || entry.getValue() == null || isSensitiveMetadataKey(key)) {
                continue;
            }
            Object sanitizedVal = sanitizeMetadataValue(entry.getValue());
            if (sanitizedVal != null) {
                out.put(truncate(key, 80), sanitizedVal);
            }
        }
        return out.isEmpty() ? null : out;
    }

    private static boolean isSensitiveMetadataKey(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        for (String marker : List.of(
                "pin", "otp", "token", "password", "secret", "authorization", "photo", "base64", "challenge")) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private static Object sanitizeMetadataValue(Object value) {
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        String repr = (value instanceof String s ? s : String.valueOf(value)).replace("\u0000", "");
        int limit = value instanceof String ? 500 : 300;
        return repr.length() > limit ? repr.substring(0, 100) + "…[truncated]" : repr;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        // PostgreSQL refuse le caractère nul : un seul ferait échouer tout le lot.
        String trimmed = value.replace("\u0000", "").trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra
                ? sra.getRequest()
                : null;
    }

    private static String currentIp() {
        HttpServletRequest req = currentRequest();
        if (req == null) {
            return null;
        }
        // X-Real-IP est écrasé par nginx ; le début de X-Forwarded-For reste au choix de l'appelant.
        String realIp = req.getHeader("X-Real-IP");
        return truncate(StringUtils.hasText(realIp) ? realIp : req.getRemoteAddr(), 64);
    }

    private static String currentUserAgent() {
        return currentHeader("User-Agent", 512);
    }

    private static String currentHeader(String name) {
        return currentHeader(name, 64);
    }

    private static String currentHeader(String name, int maxLen) {
        HttpServletRequest req = currentRequest();
        return req == null ? null : truncate(req.getHeader(name), maxLen);
    }
}
