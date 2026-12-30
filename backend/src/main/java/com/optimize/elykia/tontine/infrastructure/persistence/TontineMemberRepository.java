package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.tontine.web.dto.TontineCommercialMemberExportProjectionDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberRespDto;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TontineMemberRepository extends GenericRepository<TontineMember, Long> {

        Optional<TontineMember> findByTontineSession_YearAndClient_Id(Integer year, Long clientId);

        Optional<TontineMember> findByTontineSession_IdAndClient_IdAndState(Long sessionId, Long clientId, State state);

        @Query("""
                SELECT COUNT(tm) FROM TontineMember tm
                WHERE tm.client.id = :clientId
                  AND tm.state = com.optimize.common.entities.enums.State.ENABLED
                  AND tm.deliveryStatus <> com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.DELIVERED
                  AND tm.id <> :memberId
                """)
        long countOtherOpenMemberships(@Param("clientId") Long clientId, @Param("memberId") Long memberId);
        List<TontineMember> findByClient_IdAndStateOrderByRegistrationDateDesc(Long clientId, State state);

        Page<TontineMember> findByTontineSession_YearAndClient_Collector(Integer year, String collectorUsername,
                        Pageable pageable);

        Page<TontineMember> findByTontineSession_Year(Integer year, Pageable pageable);

        @Query("""
                SELECT new com.optimize.elykia.tontine.web.dto.TontineCommercialMemberExportProjectionDto(
                    tm.id,
                    c.code,
                    c.firstname,
                    c.lastname,
                    c.quarter,
                    CAST(tm.totalContribution AS Double),
                    CAST(tm.societyShare AS Double),
                    CAST(tm.availableContribution AS Double)
                )
                FROM TontineMember tm
                JOIN tm.client c
                JOIN tm.tontineSession s
                WHERE s.year = :year
                  AND c.tontineCollector = :commercial
                  AND tm.state = :state
                ORDER BY c.quarter ASC, c.lastname ASC, c.firstname ASC
                """)
        List<TontineCommercialMemberExportProjectionDto> findExportProjectionsBySessionYearAndTontineCollector(
                        @Param("year") Integer year,
                        @Param("commercial") String commercial,
                        @Param("state") State state);

        @Query("""
                SELECT tm FROM TontineMember tm
                JOIN FETCH tm.client c
                JOIN FETCH tm.tontineSession s
                WHERE s.year = :year
                  AND tm.state = :state
                  AND tm.deliveryStatus IN (
                      com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.SESSION_INPROGRESS,
                      com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.PENDING,
                      com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.ORDER_AWAITING,
                      com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.VALIDATED,
                      com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.READY
                  )
                  AND c.tontineCollector IN :collectors
                ORDER BY c.quarter ASC, c.lastname ASC, c.firstname ASC
                """)
        List<TontineMember> findActiveBySessionYearAndTontineCollectors(
                        @Param("year") Integer year,
                        @Param("collectors") List<String> collectors,
                        @Param("state") State state);

        // Méthodes pour les sessions historiques
        List<TontineMember> findByTontineSessionIdAndState(Long sessionId, State state);

        Page<TontineMember> findByTontineSessionIdAndState(Long sessionId, State state, Pageable pageable);

        @Query("""
                SELECT tm FROM TontineMember tm
                WHERE tm.tontineSession.id = :sessionId
                  AND tm.state = :state
                  AND tm.id > :lastId
                ORDER BY tm.id ASC
                """)
        Page<TontineMember> findNextEnabledBySessionId(
                @Param("sessionId") Long sessionId,
                @Param("state") State state,
                @Param("lastId") Long lastId,
                Pageable pageable);

        @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
        @Query("UPDATE TontineMember tm SET tm.totalContribution = 0, tm.societyShare = 0, " +
                "tm.availableContribution = 0, tm.validatedMonths = 0, tm.currentMonthDays = 0, " +
                "tm.societyShareOverride = NULL, tm.societyShareComputed = 0, " +
                "tm.societyShareStatus = com.optimize.elykia.tontine.domain.TontineSocietyShareStatus.AUTO, " +
                "tm.societyShareLocked = false " +
                "WHERE tm.tontineSession.id = :sessionId AND tm.state = com.optimize.common.entities.enums.State.ENABLED")
        int resetContributionsBySessionId(@Param("sessionId") Long sessionId);

        @Query("SELECT COUNT(tm) FROM TontineMember tm " +
                "WHERE tm.tontineSession.id = :sessionId AND tm.state = com.optimize.common.entities.enums.State.ENABLED")
        long countEnabledBySessionId(@Param("sessionId") Long sessionId);

        @Query("""
                SELECT tm FROM TontineMember tm
                JOIN FETCH tm.client
                WHERE tm.id = :id
                """)
        java.util.Optional<TontineMember> findByIdWithClient(@Param("id") Long id);

        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT tm FROM TontineMember tm WHERE tm.id = :id")
        java.util.Optional<TontineMember> findByIdForUpdate(@Param("id") Long id);

        Page<TontineMember> findByDeliveryStatus(TontineMemberDeliveryStatus status, Pageable pageable);

        @Query("SELECT SUM(tm.societyShare) FROM TontineMember tm WHERE tm.tontineSession.id = :sessionId AND tm.state = :state")
        Double sumSocietyShareByTontineSessionId(
                        @Param("sessionId") Long sessionId,
                        @Param("state") State state);

        @Query("""
                        SELECT SUM(tm.societyShare) FROM TontineMember tm
                        JOIN tm.client c
                        WHERE tm.tontineSession.id = :sessionId AND tm.state = :state
                        AND c.tontineCollector = :commercial
                        """)
        Double sumSocietyShareBySessionForCommercial(
                        @Param("sessionId") Long sessionId,
                        @Param("state") State state,
                        @Param("commercial") String commercial);

        long countByTontineSessionIdAndState(Long sessionId, State state);

        long countByTontineSessionIdAndStateAndDeliveryStatus(Long sessionId, State state,
                        TontineMemberDeliveryStatus deliveryStatus);

        @Query("""
                        SELECT COUNT(tm) FROM TontineMember tm
                        JOIN tm.client c
                        WHERE tm.tontineSession.id = :sessionId AND tm.state = :state
                        AND c.tontineCollector = :commercial
                        """)
        long countBySessionForCommercial(
                        @Param("sessionId") Long sessionId,
                        @Param("state") State state,
                        @Param("commercial") String commercial);

        @Query("""
                        SELECT COUNT(tm) FROM TontineMember tm
                        JOIN tm.client c
                        WHERE tm.tontineSession.id = :sessionId AND tm.state = :state
                        AND tm.deliveryStatus = :deliveryStatus
                        AND c.tontineCollector = :commercial
                        """)
        long countBySessionForCommercialAndDeliveryStatus(
                        @Param("sessionId") Long sessionId,
                        @Param("state") State state,
                        @Param("deliveryStatus") TontineMemberDeliveryStatus deliveryStatus,
                        @Param("commercial") String commercial);

        @Query("SELECT new com.optimize.elykia.tontine.web.dto.TopCommercialDto(tm.client.collector, COUNT(tm), CAST(SUM(tm.totalContribution) AS Double)) "
                        +
                        "FROM TontineMember tm " +
                        "WHERE tm.tontineSession.id = :sessionId AND tm.state = :state AND tm.client.collector IS NOT NULL "
                        +
                        "GROUP BY tm.client.collector " +
                        "ORDER BY SUM(tm.totalContribution) DESC")
        List<com.optimize.elykia.tontine.web.dto.TopCommercialDto> findTopCommercials(
                        @Param("sessionId") Long sessionId,
                        @Param("state") State state, Pageable pageable);

        @Query("SELECT SUM(tm.totalContribution) FROM TontineMember tm WHERE tm.tontineSession.id = :sessionId AND tm.state = :state")
        Double sumTotalContributionByTontineSessionId(
                        @Param("sessionId") Long sessionId,
                        @Param("state") State state);

        @Query("""
                        SELECT SUM(tm.totalContribution) FROM TontineMember tm
                        JOIN tm.client c
                        WHERE tm.tontineSession.id = :sessionId AND tm.state = :state
                        AND c.tontineCollector = :commercial
                        """)
        Double sumTotalContributionBySessionForCommercial(
                        @Param("sessionId") Long sessionId,
                        @Param("state") State state,
                        @Param("commercial") String commercial);

        @Query("""
        SELECT new com.optimize.elykia.tontine.web.dto.TontineMemberRespDto(
            tm.id,
            s,
            new com.optimize.elykia.client.dto.ClientRespDto(
                c.id, c.firstname, c.lastname, c.address, c.phone, c.cardID, 
                c.cardType, c.dateOfBirth, null, null, null, c.collector, 
                c.quarter, c.creditInProgress, c.businessCreditInProgress, c.businessCreditAuthorized,
                c.businessCreditAuthorizedBy, c.businessCreditAuthorizedAt, c.occupation, c.clientType, 
                null, null, null, null, c.code, c.profilPhotoUrl, 
                c.cardPhotoUrl, c.tontineCollector, c.createdDate, c.profilPhotoThumbUrl, c.cardPhotoThumbUrl, c.registrationSource
            ),
            CAST(tm.totalContribution AS Double),
            tm.deliveryStatus,
            tm.registrationDate,
            new com.optimize.elykia.tontine.web.dto.TontineDeliveryRespDto(
                d.id, null, d.deliveryDate, d.requestDate, CAST(d.totalAmount AS Double), 
                CAST(d.remainingBalance AS Double), d.commercialUsername, d.reference, null,
                d.operationConsentCode, d.syncConsentCode, d.authenticityCode, d.plannedDeliveryDate
            ),
            tm.frequency,
            CAST(tm.amount AS Double),
            tm.notes,
            CAST(tm.societyShare AS Double),
            CAST(tm.availableContribution AS Double),
            tm.validatedMonths,
            tm.currentMonthDays,
            tm.operationConsentCode,
            tm.syncConsentCode,
            null,
            tm.carnetVerified,
            tm.carnetVerifiedAt,
            tm.carnetVerifiedBy,
            tm.registrationSource,
            CASE WHEN tm.registrationSource = com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource.CUSTOMER_SPACE THEN true ELSE false END,
            false,
            null,
            CAST(tm.societyShareOverride AS Double),
            tm.societyShareStatus,
            tm.societyShareLocked,
            CAST(tm.societyShareComputed AS Double),
            tm.packNames
        )
        FROM TontineMember tm
        LEFT JOIN tm.tontineSession s
        LEFT JOIN tm.client c
        LEFT JOIN tm.deliveries d ON (d.orderStatus IS NULL OR d.orderStatus <> com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus.CANCELLED)
        WHERE ((:sessionId IS NULL AND s.year = :year) OR (:sessionId IS NOT NULL AND s.id = :sessionId))
        AND (:commercial IS NULL OR c.tontineCollector = :commercial)
        AND (:deliveryStatus IS NULL OR tm.deliveryStatus = :deliveryStatus)
        AND (:carnetVerified IS NULL OR tm.carnetVerified = :carnetVerified)
        AND (:registrationSource IS NULL OR tm.registrationSource = :registrationSource)
        AND (:excludeDelivered = false OR tm.deliveryStatus IS NULL
             OR tm.deliveryStatus <> com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.DELIVERED)
        """)
        Page<TontineMemberRespDto> findMembersDto(
                @Param("year") Integer year,
                @Param("commercial") String commercial,
                @Param("deliveryStatus") TontineMemberDeliveryStatus deliveryStatus,
                @Param("carnetVerified") Boolean carnetVerified,
                @Param("registrationSource") TontineMemberRegistrationSource registrationSource,
                @Param("sessionId") Long sessionId,
                @Param("excludeDelivered") boolean excludeDelivered,
                Pageable pageable);



        @Query("""
        SELECT new com.optimize.elykia.tontine.web.dto.TontineMemberRespDto(
            tm.id,
            s,
            new com.optimize.elykia.client.dto.ClientRespDto(
                c.id, c.firstname, c.lastname, c.address, c.phone, c.cardID, 
                c.cardType, c.dateOfBirth, null, null, null, c.collector, 
                c.quarter, c.creditInProgress, c.businessCreditInProgress, c.businessCreditAuthorized,
                c.businessCreditAuthorizedBy, c.businessCreditAuthorizedAt, c.occupation, c.clientType, 
                null, null, null, null, c.code, c.profilPhotoUrl, 
                c.cardPhotoUrl, c.tontineCollector, c.createdDate, c.profilPhotoThumbUrl, c.cardPhotoThumbUrl, c.registrationSource
            ),
            CAST(tm.totalContribution AS Double),
            tm.deliveryStatus,
            tm.registrationDate,
            new com.optimize.elykia.tontine.web.dto.TontineDeliveryRespDto(
                d.id, null, d.deliveryDate, d.requestDate, CAST(d.totalAmount AS Double), 
                CAST(d.remainingBalance AS Double), d.commercialUsername, d.reference, null,
                d.operationConsentCode, d.syncConsentCode, d.authenticityCode, d.plannedDeliveryDate
            ),
            tm.frequency,
            CAST(tm.amount AS Double),
            tm.notes,
            CAST(tm.societyShare AS Double),
            CAST(tm.availableContribution AS Double),
            tm.validatedMonths,
            tm.currentMonthDays,
            tm.operationConsentCode,
            tm.syncConsentCode,
            null,
            tm.carnetVerified,
            tm.carnetVerifiedAt,
            tm.carnetVerifiedBy,
            tm.registrationSource,
            CASE WHEN tm.registrationSource = com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource.CUSTOMER_SPACE THEN true ELSE false END,
            false,
            null,
            CAST(tm.societyShareOverride AS Double),
            tm.societyShareStatus,
            tm.societyShareLocked,
            CAST(tm.societyShareComputed AS Double),
            tm.packNames
        )
        FROM TontineMember tm
        LEFT JOIN tm.tontineSession s
        LEFT JOIN tm.client c
        LEFT JOIN tm.deliveries d ON (d.orderStatus IS NULL OR d.orderStatus <> com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus.CANCELLED)
        WHERE s.year = :year
        AND (:commercial IS NULL OR c.tontineCollector = :commercial)
        AND (
            COALESCE(:search, '') = ''
            OR LOWER(c.firstname) LIKE LOWER(CONCAT('%', COALESCE(:search, ''), '%'))
            OR LOWER(c.lastname) LIKE LOWER(CONCAT('%', COALESCE(:search, ''), '%'))
            OR LOWER(c.phone) LIKE LOWER(CONCAT('%', COALESCE(:search, ''), '%'))
            OR LOWER(c.code) LIKE LOWER(CONCAT('%', COALESCE(:search, ''), '%'))
        )     
        AND (:deliveryStatus IS NULL OR tm.deliveryStatus = :deliveryStatus)
        AND (:carnetVerified IS NULL OR tm.carnetVerified = :carnetVerified)
        AND (:registrationSource IS NULL OR tm.registrationSource = :registrationSource)
        AND (:excludeDelivered = false OR tm.deliveryStatus IS NULL
             OR tm.deliveryStatus <> com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.DELIVERED)
        """)
        Page<TontineMemberRespDto> findMembersDtoWithSearch(
                @Param("year") Integer year,
                @Param("commercial") String commercial,
                @Param("search") String search,
                @Param("deliveryStatus") TontineMemberDeliveryStatus deliveryStatus,
                @Param("carnetVerified") Boolean carnetVerified,
                @Param("registrationSource") TontineMemberRegistrationSource registrationSource,
                @Param("sessionId") Long sessionId,
                @Param("excludeDelivered") boolean excludeDelivered,
                Pageable pageable);

        @Query("""
                SELECT tm FROM TontineMember tm
                JOIN FETCH tm.client c
                JOIN tm.tontineSession s
                WHERE s.year = :year
                  AND tm.state = :state
                  AND tm.carnetVerified = :verified
                  AND (:commercial IS NULL OR c.tontineCollector = :commercial)
                """)
        List<TontineMember> findForCarnetVerificationExport(
                @Param("year") Integer year,
                @Param("verified") boolean verified,
                @Param("commercial") String commercial,
                @Param("state") State state);

        @Query("""
                SELECT DISTINCT c.tontineCollector FROM TontineMember tm
                JOIN tm.client c
                JOIN tm.tontineSession s
                WHERE s.year = :year
                  AND tm.state = :state
                  AND c.tontineCollector IS NOT NULL
                  AND TRIM(c.tontineCollector) <> ''
                """)
        List<String> findDistinctTontineCollectorsBySessionYear(
                @Param("year") Integer year,
                @Param("state") State state);

        @Query("""
                SELECT c.tontineCollector, COUNT(tm) FROM TontineMember tm
                JOIN tm.client c
                JOIN tm.tontineSession s
                WHERE s.year = :year
                  AND tm.state = :state
                  AND tm.deliveryStatus = :deliveryStatus
                  AND c.tontineCollector IS NOT NULL
                  AND TRIM(c.tontineCollector) <> ''
                GROUP BY c.tontineCollector
                """)
        List<Object[]> countInProgressByTontineCollector(
                @Param("year") Integer year,
                @Param("state") State state,
                @Param("deliveryStatus") TontineMemberDeliveryStatus deliveryStatus);

        @Query("""
                SELECT DISTINCT c.quarter FROM TontineMember tm
                JOIN tm.client c
                JOIN tm.tontineSession s
                WHERE s.year = :year
                  AND tm.state = :state
                  AND c.tontineCollector = :collector
                  AND c.quarter IS NOT NULL
                  AND TRIM(c.quarter) <> ''
                """)
        List<String> findDistinctQuartersBySessionYearAndTontineCollector(
                @Param("year") Integer year,
                @Param("collector") String collector,
                @Param("state") State state);

        @Query("""
                SELECT COUNT(tm) FROM TontineMember tm
                JOIN tm.tontineSession s
                JOIN tm.client c
                WHERE tm.state = com.optimize.common.entities.enums.State.ENABLED
                  AND s.year = :year
                  AND tm.deliveryStatus = com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus.SESSION_INPROGRESS
                  AND (CAST(:commercial AS String) IS NULL OR LOWER(c.tontineCollector) = LOWER(CAST(:commercial AS String)))
                """)
        long countInProgressForSession(
                @Param("year") int year,
                @Param("commercial") String commercial);

        @Query("""
                SELECT COUNT(tm) FROM TontineMember tm
                JOIN tm.client c
                WHERE tm.state = com.optimize.common.entities.enums.State.ENABLED
                  AND tm.carnetVerified = true
                  AND tm.carnetVerifiedBy IS NOT NULL
                  AND LOWER(tm.carnetVerifiedBy) = LOWER(:observer)
                  AND tm.carnetVerifiedAt >= :startAt
                  AND tm.carnetVerifiedAt < :endAt
                  AND (CAST(:commercial AS String) IS NULL OR LOWER(c.tontineCollector) = LOWER(CAST(:commercial AS String)))
                """)
        long countCarnetVerifiedByObserver(
                @Param("observer") String observer,
                @Param("startAt") java.time.LocalDateTime startAt,
                @Param("endAt") java.time.LocalDateTime endAt,
                @Param("commercial") String commercial);

        /** Tableau de bord Tontine : membres actifs des sessions dans un statut donné. */
        long countByTontineSession_StatusAndState(
                com.optimize.elykia.tontine.domain.TontineSessionStatus status,
                com.optimize.common.entities.enums.State state);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"client", "tontineSession"})
    java.util.List<TontineMember> findByTontineSession_IdAndState(Long sessionId, State state);

    java.util.List<TontineMember> findByAcknowledgementStatusInAndStateOrderByRegistrationDateAsc(
            java.util.Collection<com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus> statuses,
            com.optimize.common.entities.enums.State state);
}
