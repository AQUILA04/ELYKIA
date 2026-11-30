package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.RecoveryPromise;
import com.optimize.elykia.sale.domain.RecoveryPromiseChannel;
import com.optimize.elykia.sale.domain.RecoveryPromiseStatus;
import com.optimize.elykia.sale.domain.SaleAgingBucket;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.RecoveryPromiseRepository;
import com.optimize.elykia.sale.web.dto.RecoveryPromiseBody;
import com.optimize.elykia.sale.web.dto.RecoveryPromiseView;
import com.optimize.elykia.sale.web.dto.SaleAgingBucketView;
import com.optimize.elykia.sale.web.dto.SaleAgingView;
import com.optimize.elykia.sale.web.dto.SaleLateItemView;
import com.optimize.elykia.shared.web.PageResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class SalePortfolioService {

    private static final String AGING_SQL = """
            SELECT CASE
                     WHEN c.expected_end_date IS NULL OR c.expected_end_date >= CURRENT_DATE THEN 'CURRENT'
                     WHEN (CURRENT_DATE - c.expected_end_date) <= 7 THEN 'DAYS_1_7'
                     WHEN (CURRENT_DATE - c.expected_end_date) <= 30 THEN 'DAYS_8_30'
                     WHEN (CURRENT_DATE - c.expected_end_date) <= 90 THEN 'DAYS_31_90'
                     ELSE 'DAYS_OVER_90'
                   END AS bucket,
                   COUNT(*) AS sale_count,
                   COALESCE(SUM(c.total_amount_remaining), 0) AS outstanding
            FROM credit c
            WHERE c.status IN ('INPROGRESS', 'VALIDATED')
              AND COALESCE(c.total_amount_remaining, 0) > 0.5
              AND (CAST(:agencyId AS bigint) IS NULL OR c.agency_id = CAST(:agencyId AS bigint))
            GROUP BY 1
            """;

    private static final String LATE_SQL = """
            SELECT c.id, c.reference, COALESCE(c.commercial_username, c.collector), c.expected_end_date,
                   (CURRENT_DATE - c.expected_end_date), COALESCE(c.total_amount_remaining, 0)
            FROM credit c
            WHERE c.status = 'INPROGRESS'
              AND c.expected_end_date < CURRENT_DATE
              AND COALESCE(c.total_amount_remaining, 0) > 0.5
              AND (CAST(:agencyId AS bigint) IS NULL OR c.agency_id = CAST(:agencyId AS bigint))
              AND (CAST(:commercial AS varchar) IS NULL OR COALESCE(c.commercial_username, c.collector) = CAST(:commercial AS varchar))
            ORDER BY c.expected_end_date ASC
            """;

    private static final String LATE_COUNT_SQL = """
            SELECT COUNT(*)
            FROM credit c
            WHERE c.status = 'INPROGRESS'
              AND c.expected_end_date < CURRENT_DATE
              AND COALESCE(c.total_amount_remaining, 0) > 0.5
              AND (CAST(:agencyId AS bigint) IS NULL OR c.agency_id = CAST(:agencyId AS bigint))
              AND (CAST(:commercial AS varchar) IS NULL OR COALESCE(c.commercial_username, c.collector) = CAST(:commercial AS varchar))
            """;

    private static final String CLOSING_FROM = """
            FROM credit c
            LEFT JOIN client cl ON cl.id = c.client_id
            WHERE c.status = 'INPROGRESS'
              AND c.expected_end_date BETWEEN CAST(:fromDate AS date) AND CAST(:toDate AS date)
              AND COALESCE(c.total_amount_remaining, 0) > 0.5
              AND (CAST(:agencyId AS bigint) IS NULL OR c.agency_id = CAST(:agencyId AS bigint))
              AND (CAST(:commercial AS varchar) IS NULL OR COALESCE(c.commercial_username, c.collector) = CAST(:commercial AS varchar))
            """;

    private static final String CLOSING_SQL = """
            SELECT c.id, c.reference, TRIM(CONCAT(COALESCE(cl.firstname, ''), ' ', COALESCE(cl.lastname, ''))),
                   COALESCE(c.commercial_username, c.collector), c.expected_end_date,
                   COALESCE(c.daily_stake, 0), COALESCE(c.total_amount_remaining, 0)
            """ + CLOSING_FROM + " ORDER BY c.expected_end_date ASC, c.id ASC";

    private static final String CLOSING_COUNT_SQL = "SELECT COUNT(*) " + CLOSING_FROM;

    private final EntityManager entityManager;
    private final CreditRepository credits;
    private final RecoveryPromiseRepository promises;
    private final UserService users;

    public SalePortfolioService(
            EntityManager entityManager,
            CreditRepository credits,
            RecoveryPromiseRepository promises,
            UserService users) {
        this.entityManager = entityManager;
        this.credits = credits;
        this.promises = promises;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public SaleAgingView aging() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        Query query = entityManager.createNativeQuery(AGING_SQL);
        query.setParameter("agencyId", agencyId);
        Map<SaleAgingBucket, SaleAgingBucketView> found = new EnumMap<>(SaleAgingBucket.class);
        for (Object row : query.getResultList()) {
            Object[] cells = (Object[]) row;
            SaleAgingBucket bucket = SaleAgingBucket.valueOf(String.valueOf(cells[0]));
            long count = ((Number) cells[1]).longValue();
            double outstanding = ((Number) cells[2]).doubleValue();
            found.put(bucket, new SaleAgingBucketView(bucket.name(), count, outstanding));
        }
        List<SaleAgingBucketView> buckets = new ArrayList<>();
        double total = 0;
        double overdue = 0;
        for (SaleAgingBucket bucket : SaleAgingBucket.values()) {
            SaleAgingBucketView view = found.getOrDefault(bucket, new SaleAgingBucketView(bucket.name(), 0, 0));
            buckets.add(view);
            total += view.outstanding();
            if (bucket.countsInPar30()) {
                overdue += view.outstanding();
            }
        }
        double par30 = total <= 0.5 ? 0 : overdue / total;
        long open = agencyId == null
                ? promises.countByStatus(RecoveryPromiseStatus.OPEN)
                : promises.countByStatusAndAgencyId(RecoveryPromiseStatus.OPEN, agencyId);
        return new SaleAgingView(buckets, total, par30, open);
    }

    @Transactional(readOnly = true)
    public PageResponse<SaleLateItemView> late(String commercial, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        String commercialFilter = commercial == null || commercial.isBlank() ? null : commercial.trim();
        Query rows = entityManager.createNativeQuery(LATE_SQL);
        bindLate(rows, agencyId, commercialFilter);
        rows.setFirstResult(safePage * safeSize);
        rows.setMaxResults(safeSize);
        List<SaleLateItemView> content = new ArrayList<>();
        for (Object row : rows.getResultList()) {
            Object[] cells = (Object[]) row;
            content.add(new SaleLateItemView(
                    ((Number) cells[0]).longValue(),
                    cells[1] == null ? null : String.valueOf(cells[1]),
                    cells[2] == null ? null : String.valueOf(cells[2]),
                    toDate(cells[3]),
                    cells[4] == null ? 0 : ((Number) cells[4]).longValue(),
                    ((Number) cells[5]).doubleValue()));
        }
        Query countQuery = entityManager.createNativeQuery(LATE_COUNT_SQL);
        bindLate(countQuery, agencyId, commercialFilter);
        long total = ((Number) countQuery.getSingleResult()).longValue();
        int totalPages = safeSize == 0 ? 0 : (int) Math.ceil(total / (double) safeSize);
        return new PageResponse<>(content, new PageResponse.PageMetadata(safeSize, safePage, total, totalPages));
    }

    /**
     * Échéances : ventes à crédit en cours qui doivent se clôturer sur la période (fin prévue).
     * Les mises sont dues chaque jour ; il n'y a pas d'échéancier stocké.
     */
    @Transactional(readOnly = true)
    public PageResponse<com.optimize.elykia.sale.web.dto.SaleClosingItemView> closing(
            java.time.LocalDate from, java.time.LocalDate to, String commercial, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        java.time.LocalDate start = from != null ? from : java.time.LocalDate.now();
        java.time.LocalDate end = to != null && !to.isBefore(start) ? to : start;
        Long agencyId = AgencyContext.getCurrentAgencyId();
        String commercialFilter = commercial == null || commercial.isBlank() ? null : commercial.trim();
        Query rows = entityManager.createNativeQuery(CLOSING_SQL);
        bindClosing(rows, start, end, agencyId, commercialFilter);
        rows.setFirstResult(safePage * safeSize);
        rows.setMaxResults(safeSize);
        List<com.optimize.elykia.sale.web.dto.SaleClosingItemView> content = new java.util.ArrayList<>();
        for (Object row : rows.getResultList()) {
            Object[] cells = (Object[]) row;
            content.add(new com.optimize.elykia.sale.web.dto.SaleClosingItemView(
                    ((Number) cells[0]).longValue(),
                    cells[1] == null ? null : cells[1].toString(),
                    cells[2] == null || cells[2].toString().isBlank() ? null : cells[2].toString(),
                    cells[3] == null ? null : cells[3].toString(),
                    cells[4] instanceof java.sql.Date date ? date.toLocalDate()
                            : cells[4] instanceof java.time.LocalDate local ? local : null,
                    cells[5] instanceof Number n ? n.doubleValue() : 0.0,
                    cells[6] instanceof Number n ? n.doubleValue() : 0.0));
        }
        Query countQuery = entityManager.createNativeQuery(CLOSING_COUNT_SQL);
        bindClosing(countQuery, start, end, agencyId, commercialFilter);
        long total = ((Number) countQuery.getSingleResult()).longValue();
        int totalPages = (int) Math.ceil(total / (double) safeSize);
        return new PageResponse<>(content, new PageResponse.PageMetadata(safeSize, safePage, total, totalPages));
    }

    private static void bindClosing(Query query, java.time.LocalDate from, java.time.LocalDate to,
                                    Long agencyId, String commercial) {
        query.setParameter("fromDate", from);
        query.setParameter("toDate", to);
        query.setParameter("agencyId", agencyId);
        query.setParameter("commercial", commercial);
    }

    @Transactional
    public RecoveryPromiseView promise(Long saleId, RecoveryPromiseBody body) {
        Credit sale = requireSale(saleId);
        if (body == null || body.amount() == null || body.amount() <= 0 || body.promisedOn() == null) {
            throw new CustomValidationException("Indiquez le montant et la date de la promesse.");
        }
        RecoveryPromiseChannel channel = "VISIT".equalsIgnoreCase(body.channel())
                ? RecoveryPromiseChannel.VISIT
                : "CALL".equalsIgnoreCase(body.channel()) ? RecoveryPromiseChannel.CALL : null;
        if (channel == null) {
            throw new CustomValidationException("Canal attendu : CALL ou VISIT.");
        }
        RecoveryPromise promise = new RecoveryPromise();
        promise.setAgencyId(sale.getAgencyId());
        promise.setSaleId(saleId);
        promise.setAmount(body.amount());
        promise.setPromisedOn(body.promisedOn());
        promise.setChannel(channel);
        promise.setStatus(RecoveryPromiseStatus.OPEN);
        promise.setNote(body.note() == null || body.note().isBlank() ? null : body.note().trim());
        promise.setCreatedBy(currentUsername());
        promise.setCreatedAt(LocalDateTime.now());
        return toView(promises.save(promise));
    }

    @Transactional(readOnly = true)
    public List<RecoveryPromiseView> promises(Long saleId) {
        requireSale(saleId);
        return promises.findBySaleIdOrderByIdDesc(saleId).stream().map(this::toView).toList();
    }

    @Transactional
    public RecoveryPromiseView closePromise(Long saleId, Long promiseId, String status) {
        requireSale(saleId);
        RecoveryPromise promise = promises.findById(promiseId)
                .filter(item -> saleId.equals(item.getSaleId()))
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        if (promise.getStatus() != RecoveryPromiseStatus.OPEN) {
            throw new CustomValidationException("Cette promesse est déjà close.");
        }
        if ("KEPT".equalsIgnoreCase(status)) {
            promise.setStatus(RecoveryPromiseStatus.KEPT);
        } else if ("BROKEN".equalsIgnoreCase(status)) {
            promise.setStatus(RecoveryPromiseStatus.BROKEN);
        } else {
            throw new CustomValidationException("Statut attendu : KEPT ou BROKEN.");
        }
        return toView(promises.save(promise));
    }

    private void bindLate(Query query, Long agencyId, String commercial) {
        query.setParameter("agencyId", agencyId);
        query.setParameter("commercial", commercial);
    }

    private Credit requireSale(Long saleId) {
        Credit sale = credits.findById(saleId).orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId != null && sale.getAgencyId() != null && !agencyId.equals(sale.getAgencyId())) {
            throw new ResourceNotFoundException("resource.not.found");
        }
        return sale;
    }

    private String currentUsername() {
        if (users.getCurrentUser() == null || users.getCurrentUser().getUsername() == null) {
            throw new CustomValidationException("Utilisateur introuvable.");
        }
        return users.getCurrentUser().getUsername();
    }

    private RecoveryPromiseView toView(RecoveryPromise promise) {
        return new RecoveryPromiseView(promise.getId(), promise.getSaleId(), promise.getAmount(), promise.getPromisedOn(),
                promise.getChannel().name(), promise.getStatus().name(), promise.getNote(),
                promise.getCreatedBy(), promise.getCreatedAt());
    }

    private static LocalDate toDate(Object value) {
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return null;
    }
}
