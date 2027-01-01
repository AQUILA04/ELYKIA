package com.optimize.elykia.mobilesync.web.dto;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Value
@Builder
public class MobileActivityLogSummaryDto {
    Instant from;
    Instant to;
    long totalEvents;
    long errorCount;
    long syncErrorCount;
    long authFailureCount;
    long offlineEventCount;
    long uniqueUsers;
    long uniqueDevices;
    long uniqueSessions;
    Map<String, Long> byProfil;
    Map<String, Long> byCategory;
    Map<String, Long> bySource;
    Map<String, Long> byPlatform;
    List<NamedCount> topEventTypes;
    List<AppVersionStats> byAppVersion;

    @Value
    @Builder
    public static class NamedCount {
        String name;
        long count;
    }

    @Value
    @Builder
    public static class AppVersionStats {
        String appVersion;
        long count;
        long errorCount;
    }
}
