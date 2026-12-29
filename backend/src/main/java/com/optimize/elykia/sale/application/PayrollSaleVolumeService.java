package com.optimize.elykia.sale.application;

import com.optimize.elykia.sale.api.PayrollSaleVolumeApi;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class PayrollSaleVolumeService implements PayrollSaleVolumeApi {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Volume creditSales(Collection<String> commercialUsernames, LocalDate businessDate) {
        return sales(commercialUsernames, businessDate, "CREDIT",
                List.of("VALIDATED", "INPROGRESS", "DELIVERED", "ENDED", "SETTLED"));
    }

    @Override
    public Volume cashSales(Collection<String> commercialUsernames, LocalDate businessDate) {
        return sales(commercialUsernames, businessDate, "CASH", List.of("VALIDATED", "SETTLED"));
    }

    @Override
    public Volume creditRecoveries(Collection<String> commercialUsernames, LocalDate businessDate) {
        List<String> names = normalized(commercialUsernames);
        if (names.isEmpty() || businessDate == null) {
            return Volume.zero();
        }
        List<?> rows = entityManager.createNativeQuery("""
                        SELECT ct.reference, ct.amount
                        FROM credit_timeline ct
                        JOIN credit c ON c.id = ct.credit_id
                        WHERE LOWER(COALESCE(ct.commercial_username, ct.collector)) IN (:names)
                          AND COALESCE(ct.visibility, 'ENABLED') <> 'DELETED'
                          AND c.type = 'CREDIT'
                          AND (ct.reference IS NULL OR ct.reference NOT LIKE 'TONTINE-CREDIT-SETTLE:%')
                          AND COALESCE(ct.accounting_date, CAST(ct.operation_date AS date)) = :day
                        """)
                .setParameter("names", names)
                .setParameter("day", businessDate)
                .getResultList();
        List<Piece> pieces = rows.stream()
                .map(Object[].class::cast)
                .map(row -> new Piece("credit-collection:" + row[0],
                        row[1] == null ? BigDecimal.ZERO : new BigDecimal(row[1].toString())))
                .toList();
        return new Volume(pieces.stream().map(Piece::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                pieces.size(), pieces);
    }

    @Override
    public Optional<LocalDate> saleBusinessDate(String saleReference) {
        if (saleReference == null || saleReference.isBlank()) {
            return Optional.empty();
        }
        List<?> rows = entityManager.createNativeQuery("""
                        SELECT COALESCE(accounting_date, begin_date)
                        FROM credit
                        WHERE reference = :reference
                        """)
                .setParameter("reference", saleReference)
                .setMaxResults(1)
                .getResultList();
        return date(rows);
    }

    @Override
    public Optional<LocalDate> recoveryBusinessDate(String recoveryReference) {
        if (recoveryReference == null || recoveryReference.isBlank()) {
            return Optional.empty();
        }
        List<?> rows = entityManager.createNativeQuery("""
                        SELECT COALESCE(accounting_date, CAST(operation_date AS date))
                        FROM credit_timeline
                        WHERE reference = :reference
                        """)
                .setParameter("reference", recoveryReference)
                .setMaxResults(1)
                .getResultList();
        return date(rows);
    }

    private Volume sales(Collection<String> commercialUsernames, LocalDate businessDate,
                         String type, List<String> statuses) {
        List<String> names = normalized(commercialUsernames);
        if (names.isEmpty() || businessDate == null) {
            return Volume.zero();
        }
        Object[] row = (Object[]) entityManager.createNativeQuery("""
                        SELECT COALESCE(SUM(total_amount), 0), COUNT(*)
                        FROM credit
                        WHERE LOWER(COALESCE(commercial_username, collector)) IN (:names)
                          AND type = :type
                          AND status IN (:statuses)
                          AND COALESCE(visibility, 'ENABLED') <> 'DELETED'
                          AND COALESCE(accounting_date, begin_date) = :day
                        """)
                .setParameter("names", names)
                .setParameter("type", type)
                .setParameter("statuses", statuses)
                .setParameter("day", businessDate)
                .getSingleResult();
        return volume(row);
    }

    private static List<String> normalized(Collection<String> usernames) {
        if (usernames == null) {
            return List.of();
        }
        return usernames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase())
                .distinct()
                .toList();
    }

    private static Volume volume(Object[] row) {
        BigDecimal amount = row[0] == null ? BigDecimal.ZERO : new BigDecimal(row[0].toString());
        int count = row[1] == null ? 0 : ((Number) row[1]).intValue();
        return new Volume(amount, count);
    }

    private static Optional<LocalDate> date(List<?> rows) {
        if (rows.isEmpty() || rows.get(0) == null) {
            return Optional.empty();
        }
        Object value = rows.get(0);
        if (value instanceof LocalDate localDate) {
            return Optional.of(localDate);
        }
        if (value instanceof java.sql.Date sqlDate) {
            return Optional.of(sqlDate.toLocalDate());
        }
        return Optional.of(LocalDate.parse(value.toString()));
    }
}
