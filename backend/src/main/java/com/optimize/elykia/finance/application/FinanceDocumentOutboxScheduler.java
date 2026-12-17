package com.optimize.elykia.finance.application;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FinanceDocumentOutboxScheduler {

    private final FinanceDocumentStorage documents;

    public FinanceDocumentOutboxScheduler(FinanceDocumentStorage documents) {
        this.documents = documents;
    }

    @Scheduled(fixedDelay = 300_000)
    @SchedulerLock(name = "retryPendingFinanceDocuments", lockAtLeastFor = "PT4M", lockAtMostFor = "PT30M")
    public void retryPendingDocuments() {
        documents.dispatchPending();
    }
}
