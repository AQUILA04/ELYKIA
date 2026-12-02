package com.optimize.elykia.finance.domain;

import com.optimize.elykia.shared.domain.MonthlyReportOutboxStatus;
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

import java.time.LocalDateTime;

@Entity
@Table(name = "finance_document_outbox")
@Getter
@Setter
public class FinanceDocumentOutboxEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "object_key", nullable = false, unique = true, length = 255)
    private String objectKey;

    @Column(name = "content_type", nullable = false, length = 80)
    private String contentType;

    @Column(name = "local_file_path", nullable = false, length = 500)
    private String localFilePath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MonthlyReportOutboxStatus status = MonthlyReportOutboxStatus.PENDING;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "last_attempt_at")
    private LocalDateTime lastAttemptAt;

    @Column(name = "error_message", length = 500)
    private String errorMessage;
}
