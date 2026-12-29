package com.optimize.elykia.organization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "staff_alert_log")
@Getter
@Setter
public class StaffAlertLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "staff_contract_id")
    private Long staffContractId;

    @Column(name = "staff_document_id")
    private Long staffDocumentId;

    @Column(name = "staff_member_id", nullable = false)
    private Long staffMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_type", nullable = false, length = 40)
    private StaffAlertType alertType;

    @Column(name = "threshold_days", nullable = false)
    private int thresholdDays;

    @Column(name = "target_date", nullable = false)
    private LocalDate targetDate;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;

    @Column(name = "channel", nullable = false, length = 30)
    private String channel = "IN_APP";

    @Column(name = "recipient_summary", length = 300)
    private String recipientSummary;
}
