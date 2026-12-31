package com.optimize.elykia.mobilesync.web.dto;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.List;

@Value
@Builder
public class MobileActivityLogSearchCriteria {
    String username;
    String actorProfil;
    Long agencyId;
    String entityType;
    String entityUid;
    Boolean offline;
    String deviceId;
    String sessionId;
    Instant from;
    Instant to;
    String category;
    String source;
    String platform;
    String appVersion;
    Integer httpStatus;
    Integer httpStatusFrom;
    Integer httpStatusTo;
    String q;
    String outcome;
    List<String> eventTypes;
}
