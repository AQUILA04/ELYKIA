package com.optimize.elykia.mobilesync.infrastructure;

import com.optimize.elykia.mobilesync.domain.MobileActivityLog;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSearchCriteria;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MobileActivityLogSpecs {

    private MobileActivityLogSpecs() {
    }

    public static Specification<MobileActivityLog> forSessionTimeline(
            String sessionId,
            Long agencyId,
            Instant from,
            Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("sessionId"), sessionId));
            if (agencyId != null) {
                predicates.add(cb.equal(root.get("agencyId"), agencyId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), to));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<MobileActivityLog> fromCriteria(MobileActivityLogSearchCriteria c) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(c.getUsername())) {
                predicates.add(cb.equal(cb.lower(root.get("username")), c.getUsername().toLowerCase(Locale.ROOT)));
            }
            if (StringUtils.hasText(c.getActorProfil())) {
                predicates.add(cb.equal(root.get("actorProfil"), c.getActorProfil()));
            }
            if (c.getAgencyId() != null) {
                predicates.add(cb.equal(root.get("agencyId"), c.getAgencyId()));
            }
            if (StringUtils.hasText(c.getEntityType())) {
                predicates.add(cb.equal(root.get("entityType"), c.getEntityType()));
            }
            if (StringUtils.hasText(c.getEntityUid())) {
                predicates.add(cb.equal(root.get("entityUid"), c.getEntityUid()));
            }
            if (c.getOffline() != null) {
                predicates.add(cb.equal(root.get("offline"), c.getOffline()));
            }
            if (StringUtils.hasText(c.getDeviceId())) {
                predicates.add(cb.equal(root.get("deviceId"), c.getDeviceId()));
            }
            if (StringUtils.hasText(c.getSessionId())) {
                predicates.add(cb.equal(root.get("sessionId"), c.getSessionId()));
            }
            if (c.getFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), c.getFrom()));
            }
            if (c.getTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), c.getTo()));
            }
            if (StringUtils.hasText(c.getCategory())) {
                predicates.add(cb.equal(root.get("category"), c.getCategory()));
            }
            if (StringUtils.hasText(c.getSource())) {
                predicates.add(cb.equal(root.get("source"), c.getSource()));
            }
            if (StringUtils.hasText(c.getPlatform())) {
                predicates.add(cb.equal(root.get("platform"), c.getPlatform()));
            }
            if (StringUtils.hasText(c.getAppVersion())) {
                predicates.add(cb.equal(root.get("appVersion"), c.getAppVersion()));
            }
            if (c.getHttpStatus() != null) {
                predicates.add(cb.equal(root.get("httpStatus"), c.getHttpStatus()));
            }
            if (c.getHttpStatusFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("httpStatus"), c.getHttpStatusFrom()));
            }
            if (c.getHttpStatusTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("httpStatus"), c.getHttpStatusTo()));
            }
            if (c.getEventTypes() != null && !c.getEventTypes().isEmpty()) {
                predicates.add(root.get("eventType").in(c.getEventTypes()));
            }
            if (StringUtils.hasText(c.getQ())) {
                String pattern = "%" + c.getQ().trim().toLowerCase(Locale.ROOT) + "%";
                Predicate onMessage = cb.like(cb.lower(root.get("message")), pattern);
                Predicate onScreen = cb.like(cb.lower(root.get("screen")), pattern);
                Predicate onEntityUid = cb.like(cb.lower(root.get("entityUid")), pattern);
                Predicate onUsername = cb.like(cb.lower(root.get("username")), pattern);
                predicates.add(cb.or(onMessage, onScreen, onEntityUid, onUsername));
            }
            if (StringUtils.hasText(c.getOutcome())) {
                String outcome = c.getOutcome().trim().toUpperCase(Locale.ROOT);
                switch (outcome) {
                    case "SUCCESS" -> predicates.add(cb.or(
                            cb.like(root.get("eventType"), "%_SUCCESS"),
                            cb.like(root.get("eventType"), "%_CREATED"),
                            cb.like(root.get("eventType"), "%_RECORDED"),
                            cb.like(root.get("eventType"), "%_VERIFIED"),
                            cb.like(root.get("eventType"), "%_SUBMITTED"),
                            cb.like(root.get("eventType"), "%_PROCESSED"),
                            cb.like(root.get("eventType"), "%_ACCEPTED")
                    ));
                    case "FAILURE" -> predicates.add(cb.or(
                            cb.equal(root.get("category"), "ERROR"),
                            cb.like(root.get("eventType"), "%_FAILED"),
                            cb.like(root.get("eventType"), "%_ERROR"),
                            cb.like(root.get("eventType"), "%_REJECTED"),
                            root.get("eventType").in(List.of(
                                    "SESSION_EXPIRED",
                                    "SESSION_EXPIRED_KEPT_DATA",
                                    "DEVICE_NOT_AUTHORIZED",
                                    "SYNC_CONFLICT_SERVER",
                                    "UNHANDLED_REJECTION"
                            ))
                    ));
                    case "INFO" -> predicates.add(cb.and(
                            cb.notEqual(root.get("category"), "ERROR"),
                            cb.notLike(root.get("eventType"), "%_FAILED"),
                            cb.notLike(root.get("eventType"), "%_ERROR"),
                            cb.notLike(root.get("eventType"), "%_REJECTED"),
                            cb.notLike(root.get("eventType"), "%_SUCCESS")
                    ));
                    default -> {
                        // ignore unknown outcome
                    }
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
