package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.domain.StockTontineRequest;
import com.optimize.elykia.tontine.domain.StockTontineRequestItem;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestRepository;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Création manuelle d'une demande de sortie tontine.
 * Hors de {@link StockTontineRequestService#save} pour ne pas bloquer les demandes issues des commandes.
 */
@Service
public class StockTontineRequestManualCreateService {

    static final int LOCK_NAMESPACE = 62062;
    static final int DUPLICATE_WINDOW_MINUTES = 5;
    static final int CLIENT_REQUEST_ID_MAX_LENGTH = 64;

    private static final List<StockRequestStatus> OPEN_STATUSES = List.of(
            StockRequestStatus.CREATED,
            StockRequestStatus.VALIDATED);

    private final StockTontineRequestService stockTontineRequestService;
    private final StockTontineRequestRepository repository;
    private final UserService userService;
    private final NamedParameterJdbcTemplate jdbc;
    private final StockTontineRequestManualCreateService self;
    private final Clock clock;

    public StockTontineRequestManualCreateService(
            StockTontineRequestService stockTontineRequestService,
            StockTontineRequestRepository repository,
            UserService userService,
            NamedParameterJdbcTemplate jdbc,
            Clock clock,
            @Lazy StockTontineRequestManualCreateService self) {
        this.stockTontineRequestService = stockTontineRequestService;
        this.repository = repository;
        this.userService = userService;
        this.jdbc = jdbc;
        this.clock = clock;
        this.self = self;
    }

    public StockTontineRequest create(StockTontineRequest request) {
        if (request == null) {
            throw new CustomValidationException("La demande de stock tontine est requise.");
        }
        String clientRequestId = normalizeClientRequestId(request.getClientRequestId());
        request.setClientRequestId(clientRequestId);
        if (clientRequestId != null) {
            Optional<StockTontineRequest> existing = self.findByClientRequestId(clientRequestId);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        try {
            return self.createInTransaction(request);
        } catch (DataIntegrityViolationException ex) {
            if (clientRequestId == null) {
                throw ex;
            }
            return self.findByClientRequestId(clientRequestId).orElseThrow(() -> ex);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<StockTontineRequest> findByClientRequestId(String clientRequestId) {
        return repository.findByClientRequestIdWithItems(clientRequestId);
    }

    @Transactional
    public StockTontineRequest createInTransaction(StockTontineRequest request) {
        String collector = request.getCollector();
        if (!StringUtils.hasText(collector)) {
            collector = userService.getCurrentUser().getUsername();
            request.setCollector(collector);
        }
        lockCollector(collector);
        if (request.getClientRequestId() != null) {
            Optional<StockTontineRequest> existing = repository.findByClientRequestIdWithItems(request.getClientRequestId());
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        rejectRecentDuplicate(request, collector);
        return stockTontineRequestService.save(request);
    }

    private void lockCollector(String collector) {
        jdbc.query(
                "SELECT pg_advisory_xact_lock(:ns, :collectorKey)",
                new MapSqlParameterSource()
                        .addValue("ns", LOCK_NAMESPACE)
                        .addValue("collectorKey", collector.hashCode()),
                rs -> null);
    }

    private void rejectRecentDuplicate(StockTontineRequest request, String collector) {
        String signature = signature(request.getItems());
        LocalDateTime since = LocalDateTime.now(clock).minusMinutes(DUPLICATE_WINDOW_MINUTES);
        List<StockTontineRequest> recent = repository.findRecentManualOpenByCollector(
                collector, OPEN_STATUSES, since);
        for (StockTontineRequest candidate : recent) {
            if (signature.equals(signature(candidate.getItems()))) {
                String reference = StringUtils.hasText(candidate.getReference())
                        ? candidate.getReference()
                        : String.valueOf(candidate.getId());
                throw new CustomValidationException(
                        "Une demande identique (" + reference + ") a déjà été créée récemment.");
            }
        }
    }

    static String signature(Iterable<StockTontineRequestItem> items) {
        List<String> parts = new ArrayList<>();
        if (items != null) {
            for (StockTontineRequestItem item : items) {
                Long articleId = item.getArticle() != null ? item.getArticle().getId() : null;
                int qty = item.getQuantity() == null ? 0 : item.getQuantity();
                parts.add(articleId + ":" + qty);
            }
        }
        parts.sort(Comparator.naturalOrder());
        return String.join("|", parts);
    }

    static String normalizeClientRequestId(String clientRequestId) {
        if (!StringUtils.hasText(clientRequestId)) {
            return null;
        }
        String trimmed = clientRequestId.trim();
        if (trimmed.length() > CLIENT_REQUEST_ID_MAX_LENGTH) {
            throw new CustomValidationException("L'identifiant de requête client est trop long.");
        }
        return trimmed;
    }
}
