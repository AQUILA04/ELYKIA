package com.optimize.elykia.sale.application;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.sale.api.SaleSyncFailureRecorder;
import com.optimize.elykia.sale.domain.SaleSyncFailure;
import com.optimize.elykia.sale.infrastructure.persistence.SaleSyncFailureRepository;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.sale.web.dto.SaleSyncFailureView;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

@Service
public class SaleSyncFailureService implements SaleSyncFailureRecorder {

    private final SaleSyncFailureRepository failures;
    private final TransactionTemplate write;

    public SaleSyncFailureService(SaleSyncFailureRepository failures, PlatformTransactionManager transactions) {
        this.failures = failures;
        this.write = new TransactionTemplate(transactions);
        this.write.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void record(Long agencyId, String commercial, String reference, String message, String path) {
        write.executeWithoutResult(status -> {
            SaleSyncFailure row = new SaleSyncFailure();
            row.setAgencyId(agencyId);
            row.setCommercialUsername(clip(commercial, 120));
            row.setSaleReference(clip(reference, 80));
            row.setPath(path == null || path.isBlank() ? "/api/v1/credits/distribute-articles" : clip(path, 200));
            row.setMessage(message == null || message.isBlank() ? "Requête refusée" : clip(message, 500));
            row.setOccurredAt(LocalDateTime.now());
            failures.save(row);
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<SaleSyncFailureView> list(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        var result = agencyId == null
                ? failures.findAllByOrderByOccurredAtDesc(PageRequest.of(safePage, safeSize))
                : failures.findByAgencyIdOrderByOccurredAtDesc(agencyId, PageRequest.of(safePage, safeSize));
        return PageResponse.of(result.map(row -> new SaleSyncFailureView(
                row.getId(),
                row.getSaleReference(),
                row.getCommercialUsername(),
                row.getMessage(),
                row.getOccurredAt())));
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
