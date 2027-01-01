package com.optimize.elykia.mobilesync.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;
import java.util.UUID;

@Data
public class MobileActivityLogEventDto {
    @NotNull
    private UUID eventId;
    private String occurredAt;
    @NotBlank
    private String category;
    @NotBlank
    private String eventType;
    private String entityType;
    private String entityUid;
    private Boolean offline;
    private String deviceId;
    private String sessionId;
    private String platform;
    private String appVersion;
    private String screen;
    private Integer httpStatus;
    private String message;
    private Map<String, Object> metadata;
}
