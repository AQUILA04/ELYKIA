package com.optimize.elykia.mobilesync.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "mobile_activity_log")
@Getter
@Setter
@NoArgsConstructor
public class MobileActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, columnDefinition = "uuid")
    private UUID eventId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(nullable = false, length = 20)
    private String source;

    @Column(nullable = false, length = 40)
    private String category;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(length = 100)
    private String username;

    @Column(name = "actor_profil", length = 40)
    private String actorProfil;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "entity_type", length = 40)
    private String entityType;

    @Column(name = "entity_uid", length = 80)
    private String entityUid;

    @Column(nullable = false)
    private boolean offline;

    @Column(name = "device_id", length = 64)
    private String deviceId;

    @Column(name = "session_id", length = 64)
    private String sessionId;

    @Column(length = 20)
    private String platform;

    @Column(name = "app_version", length = 40)
    private String appVersion;

    @Column(length = 200)
    private String screen;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(length = 1000)
    private String message;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @Column(length = 64)
    private String ip;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @PrePersist
    void onCreate() {
        if (eventId == null) {
            eventId = UUID.randomUUID();
        }
        if (occurredAt == null) {
            occurredAt = receivedAt;
        }
    }
}
