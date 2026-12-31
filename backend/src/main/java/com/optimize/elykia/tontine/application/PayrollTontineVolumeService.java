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

    private static final String COLLECTIONS = """
            SELECT id, amount
            FROM tontine_collection
            WHERE LOWER(commercial_username) IN (:names)
              AND COALESCE(visibility, 'ENABLED') <> 'DELETED'
              AND COALESCE(accounting_date, cotisation_date, CAST(collection_date AS date)) = :day
            """;

    @Override
    public Volume collections(Collection<String> commercialUsernames, LocalDate businessDate) {
        return read(COLLECTIONS, "tontine-collection:", commercialUsernames, businessDate);
    }

    @Override
    public Volume onlineCollections(Collection<String> commercialUsernames, LocalDate businessDate) {
        // Référence posée à la validation d'un paiement de l'espace client.
        return read(COLLECTIONS + " AND reference LIKE 'CS-TONTINE-%'", "tontine-collection:",
                commercialUsernames, businessDate);
    }

    @Override
    public Volume membershipFees(Collection<String> commercialUsernames, LocalDate businessDate) {
        return read("""
                SELECT id, amount
                FROM tontine_membership_fee_payment
                WHERE LOWER(commercial_username) IN (:names)
                  AND status = 'COLLECTED'
                  AND amount > 0
                  AND CAST(collected_at AS date) = :day
                """, "tontine-membership-fee:", commercialUsernames, businessDate);
    }

    private Volume read(String sql, String ledgerPrefix,
                        Collection<String> commercialUsernames, LocalDate businessDate) {
        List<String> names = commercialUsernames == null ? List.of() : commercialUsernames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase())
                .distinct()
                .toList();
        if (names.isEmpty() || businessDate == null) {
            return Volume.zero();
        }
        List<?> rows = entityManager.createNativeQuery(sql)
                .setParameter("names", names)
                .setParameter("day", businessDate)
                .getResultList();
        List<Piece> pieces = rows.stream()
                .map(Object[].class::cast)
                .map(row -> new Piece(ledgerPrefix + row[0],
                        row[1] == null ? BigDecimal.ZERO : new BigDecimal(row[1].toString())))
                .toList();
        return new Volume(pieces.stream().map(Piece::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                pieces.size(), pieces);
    }
}
