package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CommercialCashEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface CommercialCashEntryRepository extends JpaRepository<CommercialCashEntry, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    List<CommercialCashEntry> findByIdempotencyKeyIn(java.util.Collection<String> idempotencyKeys);

    List<CommercialCashEntry> findByCommercialUsernameAndBusinessDateOrderByIdAsc(
            String commercialUsername, LocalDate businessDate);

    @Query("""
            select coalesce(sum(entry.amount), 0)
            from CommercialCashEntry entry
            where entry.commercialUsername = :username
              and entry.businessDate = :businessDate
            """)
    BigDecimal sumAmount(@Param("username") String username, @Param("businessDate") LocalDate businessDate);

    @Query("""
            select entry.category, coalesce(sum(entry.amount), 0)
            from CommercialCashEntry entry
            where entry.commercialUsername = :username
              and entry.businessDate = :businessDate
            group by entry.category
            """)
    List<Object[]> sumByCategory(@Param("username") String username, @Param("businessDate") LocalDate businessDate);
}
