package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDocumentOutboxEntry;
import com.optimize.elykia.shared.domain.MonthlyReportOutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FinanceDocumentOutboxRepository extends JpaRepository<FinanceDocumentOutboxEntry, Long> {

    Optional<FinanceDocumentOutboxEntry> findByObjectKey(String objectKey);

    List<FinanceDocumentOutboxEntry> findByStatusInAndRetryCountLessThan(
            List<MonthlyReportOutboxStatus> statuses, int maxRetry);
}
