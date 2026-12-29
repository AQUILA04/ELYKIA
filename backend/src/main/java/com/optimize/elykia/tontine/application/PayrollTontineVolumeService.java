package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.api.PayrollTontineVolumeApi;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class PayrollTontineVolumeService implements PayrollTontineVolumeApi {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Volume collections(Collection<String> commercialUsernames, LocalDate businessDate) {
        List<String> names = commercialUsernames == null ? List.of() : commercialUsernames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase())
                .distinct()
                .toList();
        if (names.isEmpty() || businessDate == null) {
            return Volume.zero();
        }
        Object[] row = (Object[]) entityManager.createNativeQuery("""
                        SELECT COALESCE(SUM(amount), 0), COUNT(*)
                        FROM tontine_collection
                        WHERE LOWER(commercial_username) IN (:names)
                          AND COALESCE(visibility, 'ENABLED') <> 'DELETED'
                          AND COALESCE(accounting_date, cotisation_date, CAST(collection_date AS date)) = :day
                        """)
                .setParameter("names", names)
                .setParameter("day", businessDate)
                .getSingleResult();
        BigDecimal amount = row[0] == null ? BigDecimal.ZERO : new BigDecimal(row[0].toString());
        int count = row[1] == null ? 0 : ((Number) row[1]).intValue();
        return new Volume(amount, count);
    }
}
