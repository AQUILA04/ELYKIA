package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionKind;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TontineSessionRepository extends GenericRepository<TontineSession, Long> {

    List<TontineSession> findAllByYearAndKind(Integer year, TontineSessionKind kind);

    /**
     * Session d'une année sans critère d'agence. Depuis V104 il peut y avoir une session annuelle par agence :
     * au-delà d'une, l'appelant doit passer par {@link #findAnnualSession(Long, Integer)} avec l'agence.
     */
    default Optional<TontineSession> findByYearAndKind(Integer year, TontineSessionKind kind) {
        List<TontineSession> sessions = findAllByYearAndKind(year, kind);
        if (sessions.size() > 1) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Plusieurs sessions " + year + " existent (une par agence) : l'agence de l'utilisateur est requise.");
        }
        return sessions.stream().findFirst();
    }

    /**
     * Session annuelle d'une agence ; à défaut, la session historique sans agence. Sans agence connue,
     * retombe sur {@link #findByYearAndKind(Integer, TontineSessionKind)}.
     */
    default Optional<TontineSession> findAnnualSession(Long agencyId, Integer year) {
        if (agencyId == null) {
            return findByYearAndKind(year, TontineSessionKind.ANNUAL);
        }
        Optional<TontineSession> own = findByAgencyIdAndYearAndKind(agencyId, year, TontineSessionKind.ANNUAL);
        if (own.isPresent()) {
            return own;
        }
        return findAllByYearAndKind(year, TontineSessionKind.ANNUAL).stream()
                .filter(session -> session.getAgencyId() == null)
                .findFirst();
    }

    Optional<TontineSession> findByAgencyIdAndYearAndKind(Long agencyId, Integer year, TontineSessionKind kind);

    /** @deprecated Utiliser {@link #findByAgencyIdAndYearAndKind(Long, Integer, TontineSessionKind)}. */
    @Deprecated
    default Optional<TontineSession> findByYear(Integer year) {
        return findByYearAndKind(year, TontineSessionKind.ANNUAL);
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM TontineSession s WHERE s.id = :id")
    Optional<TontineSession> lockById(@Param("id") Long id);

    Optional<TontineSession> findByCode(String code);

    boolean existsByCode(String code);

    List<TontineSession> findByStatusAndEndDateBefore(TontineSessionStatus status, LocalDate date);

    List<TontineSession> findByStatus(TontineSessionStatus status);

    List<TontineSession> findByAgencyIdAndStatus(Long agencyId, TontineSessionStatus status);

    long countByStatus(TontineSessionStatus status);

    long countByAgencyIdAndStatus(Long agencyId, TontineSessionStatus status);

    @Query("""
            SELECT s FROM TontineSession s
            WHERE (:agencyId IS NULL OR s.agencyId = :agencyId)
              AND (:status IS NULL OR s.status = :status)
              AND (:kind IS NULL OR s.kind = :kind)
              AND (:year IS NULL OR s.year = :year)
            """)
    Page<TontineSession> search(
            @Param("agencyId") Long agencyId,
            @Param("status") TontineSessionStatus status,
            @Param("kind") TontineSessionKind kind,
            @Param("year") Integer year,
            Pageable pageable);

    Optional<TontineSession> findFirstByStatusOrderByYearDesc(TontineSessionStatus status);
}
