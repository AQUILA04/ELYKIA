package com.optimize.elykia.mobilesync.web.dto;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Value
@Builder
public class MobileActivityLogDto {
    Long id;
    UUID eventId;
    Instant occurredAt;
    Instant receivedAt;
    String source;
    String category;
    String eventType;
    String username;
    String actorProfil;
    Long agencyId;
    String entityType;
    String entityUid;
    boolean offline;
    String deviceId;
    String sessionId;
    String platform;
    String appVersion;
    String screen;
    Integer httpStatus;
    String message;
    Map<String, Object> metadata;
    String ip;
    String userAgent;
}
