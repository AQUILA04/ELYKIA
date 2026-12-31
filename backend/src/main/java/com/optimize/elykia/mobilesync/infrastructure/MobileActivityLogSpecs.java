package com.optimize.elykia.mobilesync.infrastructure;

import com.optimize.elykia.mobilesync.domain.MobileActivityLog;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSearchCriteria;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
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
            addTextEq(predicates, cb, root, "actorProfil", c.getActorProfil());
            addObjEq(predicates, cb, root, "agencyId", c.getAgencyId());
            addTextEq(predicates, cb, root, "entityType", c.getEntityType());
            addTextEq(predicates, cb, root, "entityUid", c.getEntityUid());
            addObjEq(predicates, cb, root, "offline", c.getOffline());
            addTextEq(predicates, cb, root, "deviceId", c.getDeviceId());
            addTextEq(predicates, cb, root, "sessionId", c.getSessionId());
            addRange(predicates, cb, root, "occurredAt", c.getFrom(), c.getTo());
            addTextEq(predicates, cb, root, "category", c.getCategory());
            addTextEq(predicates, cb, root, "source", c.getSource());
            addTextEq(predicates, cb, root, "platform", c.getPlatform());
            addTextEq(predicates, cb, root, "appVersion", c.getAppVersion());
            addObjEq(predicates, cb, root, "httpStatus", c.getHttpStatus());
            addRange(predicates, cb, root, "httpStatus", c.getHttpStatusFrom(), c.getHttpStatusTo());
            if (c.getEventTypes() != null && !c.getEventTypes().isEmpty()) {
                predicates.add(root.get("eventType").in(c.getEventTypes()));
            }
            if (StringUtils.hasText(c.getQ())) {
                String pattern = "%" + c.getQ().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("message")), pattern),
                        cb.like(cb.lower(root.get("screen")), pattern),
                        cb.like(cb.lower(root.get("entityUid")), pattern),
                        cb.like(cb.lower(root.get("username")), pattern)));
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

    private static void addTextEq(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Root<MobileActivityLog> root,
            String field,
            String value) {
        if (StringUtils.hasText(value)) {
            predicates.add(cb.equal(root.get(field), value));
        }
    }

    private static void addObjEq(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Root<MobileActivityLog> root,
            String field,
            Object value) {
        if (value != null) {
            predicates.add(cb.equal(root.get(field), value));
        }
    }

    private static <T extends Comparable<? super T>> void addRange(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Root<MobileActivityLog> root,
            String field,
            T min,
            T max) {
        if (min != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get(field), min));
        }
        if (max != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get(field), max));
        }
    }
}
