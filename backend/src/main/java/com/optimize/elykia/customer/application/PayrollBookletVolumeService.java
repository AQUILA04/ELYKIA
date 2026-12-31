package com.optimize.elykia.customer.application;

import com.optimize.elykia.customer.api.PayrollBookletVolumeApi;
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
public class PayrollBookletVolumeService implements PayrollBookletVolumeApi {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<Piece> booklets(Collection<String> commercialUsernames, LocalDate businessDate) {
        List<String> names = commercialUsernames == null ? List.of() : commercialUsernames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase())
                .distinct()
                .toList();
        if (names.isEmpty() || businessDate == null) {
            return List.of();
        }
        // Une adhésion complétée par recharge peut garder un droit nul : le carnet compte quand même.
        List<?> rows = entityManager.createNativeQuery("""
                        SELECT COALESCE(booklet_cash_key, 'client-adhesion:' || id), GREATEST(adhesion_fee, 1)
                        FROM client_adhesion
                        WHERE LOWER(booklet_commercial_username) IN (:names)
                          AND booklet_sold_on = :day
                          AND COALESCE(visibility, 'ENABLED') <> 'DELETED'
                        """)
                .setParameter("names", names)
                .setParameter("day", businessDate)
                .getResultList();
        return rows.stream()
                .map(Object[].class::cast)
                .map(row -> new Piece(row[0].toString(), new BigDecimal(row[1].toString())))
                .toList();
    }
}
