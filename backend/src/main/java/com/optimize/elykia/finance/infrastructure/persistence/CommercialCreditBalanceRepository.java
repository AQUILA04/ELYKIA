package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CommercialCreditBalance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommercialCreditBalanceRepository extends JpaRepository<CommercialCreditBalance, Long> {

    /** Verrouille le solde pendant sa lecture et sa mise à jour : pas de perte d'écriture entre deux appels simultanés. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query(
            "select b from CommercialCreditBalance b where b.agencyId = :agencyId and b.commercialUsername = :commercial")
    Optional<CommercialCreditBalance> lockByAgencyAndCommercial(
            @org.springframework.data.repository.query.Param("agencyId") Long agencyId,
            @org.springframework.data.repository.query.Param("commercial") String commercial);

    Optional<CommercialCreditBalance> findByAgencyIdAndCommercialUsername(Long agencyId, String commercialUsername);

    List<CommercialCreditBalance> findByAgencyIdOrderByCommercialUsernameAsc(Long agencyId);

    @org.springframework.data.jpa.repository.Query("""
            SELECT COALESCE(SUM(b.balance), 0)
            FROM CommercialCreditBalance b
            WHERE (:agencyId IS NULL OR b.agencyId = :agencyId)
            """)
    java.math.BigDecimal sumBalanceByAgency(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);
}
