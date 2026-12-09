package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_sync_rejection")
@Getter
@Setter
@NoArgsConstructor
public class TontineSyncRejection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "commercial_username", nullable = false, length = 120)
    private String commercialUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 30)
    private TontineSyncItemType itemType;

    @Column(name = "mobile_reference", length = 120)
    private String mobileReference;

    @Column(name = "tontine_member_id")
    private Long tontineMemberId;

    @Column(name = "tontine_session_id")
    private Long tontineSessionId;

    @Column(name = "http_status", nullable = false)
    private Integer httpStatus;

    @Column(name = "error_code", length = 80)
    private String errorCode;

    @Column(name = "error_message", nullable = false, columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "payload_summary", columnDefinition = "TEXT")
    private String payloadSummary;

    @Column(name = "rejected_at", nullable = false)
    private LocalDateTime rejectedAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "resolved_entity_id")
    private Long resolvedEntityId;
}
