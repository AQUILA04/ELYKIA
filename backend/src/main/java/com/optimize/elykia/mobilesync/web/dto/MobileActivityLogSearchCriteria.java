package com.optimize.elykia.mobilesync.web.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MobileActivityLogSearchCriteria {
    private String username;
    private String actorProfil;
    private Long agencyId;
    private String entityType;
    private String entityUid;
    private Boolean offline;
    private String deviceId;
    private String sessionId;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant from;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant to;
    private String category;
    private String source;
    private String platform;
    private String appVersion;
    private Integer httpStatus;
    private Integer httpStatusFrom;
    private Integer httpStatusTo;
    private String q;
    private String outcome;
    private List<String> eventTypes;

    /** Alias pour le paramètre de requête HTTP {@code eventType}. */
    public void setEventType(List<String> eventType) {
        this.eventTypes = eventType;
    }
}
