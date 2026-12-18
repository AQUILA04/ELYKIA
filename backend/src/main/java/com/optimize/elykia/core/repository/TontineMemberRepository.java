package com.optimize.elykia.core.repository;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.core.dto.sale.RmFieldTontineRowDto;
import com.optimize.elykia.core.dto.TontineCommercialMemberExportProjectionDto;
import com.optimize.elykia.core.dto.TontineMemberRespDto;
import com.optimize.elykia.core.dto.customer.CustomerTontineContributionSummaryDto;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberRegistrationSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TontineMemberRepository extends GenericRepository<TontineMember, Long> {

        Optional<TontineMember> findByTontineSession_YearAndClient_Id(Integer year, Long clientId);
        List<TontineMember> findByClient_IdAndStateOrderByRegistrationDateDesc(Long clientId, State state);

        Page<TontineMember> findByTontineSession_YearAndClient_Collector(Integer year, String collectorUsername,
                        Pageable pageable);

        Page<TontineMember> findByTontineSession_Year(Integer year, Pageable pageable);

        @Query("""
                SELECT new com.optimize.elykia.core.dto.TontineCommercialMemberExportProjectionDto(
                    tm.id,
                    c.code,
                    c.firstname,
                    c.lastname,
                    c.quarter,
                    tm.totalContribution,
                    tm.societyShare,
                    tm.availableContribution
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
                      com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus.SESSION_INPROGRESS,
                      com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus.PENDING,
                      com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus.VALIDATED
                  )
                  AND c.tontineCollector IN :collectors
                ORDER BY c.quarter ASC, c.lastname ASC, c.firstname ASC
                """)
        List<TontineMember> findActiveBySessionYearAndTontineCollectors(
                        @Param("year") Integer year,
                        @Param("collectors") List<String> collectors,
                        @Param("state") State state);

        @Query("""
        SELECT new com.optimize.elykia.core.dto.customer.CustomerTontineContributionSummaryDto(
            tm.id,
            tm.tontineSession.year,
            tm.deliveryStatus,
            tm.amount,
            tm.totalContribution,
            tm.societyShare,
            tm.availableContribution,
            tm.validatedMonths,
            tm.currentMonthDays,
            tm.registrationDate,
            tm.tontineSession.startDate,
            tm.tontineSession.endDate,
            tm.tontineSession.status
        )
        FROM TontineMember tm
        WHERE tm.client.id = :clientId
          AND tm.state = :state
        ORDER BY tm.registrationDate DESC
        """)
        List<CustomerTontineContributionSummaryDto> findCustomerContributionSummariesByClientId(
                @Param("clientId") Long clientId,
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
                "tm.societyShareStatus = com.optimize.elykia.core.enumaration.TontineSocietyShareStatus.AUTO, " +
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

        /**
         * Verrou de ligne sur {@code tontine_member} seulement.
         * Un {@code SELECT} de l'entité verrouillerait aussi la session et le client,
         * chargés en eager, et sérialiserait toutes les remises de la session.
         */
        @Query(value = "SELECT id FROM tontine_member WHERE id = :id FOR UPDATE", nativeQuery = true)
        List<Number> lockById(@Param("id") Long id);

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

        @Query("SELECT new com.optimize.elykia.core.dto.TopCommercialDto(tm.client.collector, COUNT(tm), SUM(tm.totalContribution)) "
                        +
                        "FROM TontineMember tm " +
                        "WHERE tm.tontineSession.id = :sessionId AND tm.state = :state AND tm.client.collector IS NOT NULL "
                        +
                        "GROUP BY tm.client.collector " +
                        "ORDER BY SUM(tm.totalContribution) DESC")
        List<com.optimize.elykia.core.dto.TopCommercialDto> findTopCommercials(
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
        SELECT new com.optimize.elykia.core.dto.TontineMemberRespDto(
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
            tm.totalContribution,
            tm.deliveryStatus,
            tm.registrationDate,
            new com.optimize.elykia.core.dto.TontineDeliveryRespDto(
                d.id, null, d.deliveryDate, d.requestDate, d.totalAmount, 
                d.remainingBalance, d.commercialUsername, d.reference, null,
                d.operationConsentCode, d.syncConsentCode, d.authenticityCode, d.plannedDeliveryDate
            ),
            tm.frequency,
            tm.amount,
            tm.notes,
            tm.societyShare,
            tm.availableContribution,
            tm.validatedMonths,
            tm.currentMonthDays,
            tm.operationConsentCode,
            tm.syncConsentCode,
            null,
            tm.carnetVerified,
            tm.carnetVerifiedAt,
            tm.carnetVerifiedBy,
            tm.registrationSource,
            CASE WHEN tm.registrationSource = com.optimize.elykia.core.enumaration.TontineMemberRegistrationSource.CUSTOMER_SPACE THEN true ELSE false END,
            false,
            null,
            tm.societyShareOverride,
            tm.societyShareStatus,
            tm.societyShareLocked,
            tm.societyShareComputed
        )
        FROM TontineMember tm
        LEFT JOIN tm.tontineSession s
        LEFT JOIN tm.client c
        LEFT JOIN tm.delivery d ON d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
        WHERE s.year = :year
        AND (:commercial IS NULL OR c.tontineCollector = :commercial)
        AND (:deliveryStatus IS NULL OR tm.deliveryStatus = :deliveryStatus)
        AND (:carnetVerified IS NULL OR tm.carnetVerified = :carnetVerified)
        AND (:registrationSource IS NULL OR tm.registrationSource = :registrationSource)
        AND (:excludeDelivered = false OR tm.deliveryStatus IS NULL
             OR tm.deliveryStatus <> com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus.DELIVERED)
        """)
        Page<TontineMemberRespDto> findMembersDto(
                @Param("year") Integer year,
                @Param("commercial") String commercial,
                @Param("deliveryStatus") TontineMemberDeliveryStatus deliveryStatus,
                @Param("carnetVerified") Boolean carnetVerified,
                @Param("registrationSource") TontineMemberRegistrationSource registrationSource,
                @Param("excludeDelivered") boolean excludeDelivered,
                Pageable pageable);



        @Query("""
        SELECT new com.optimize.elykia.core.dto.TontineMemberRespDto(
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
            tm.totalContribution,
            tm.deliveryStatus,
            tm.registrationDate,
            new com.optimize.elykia.core.dto.TontineDeliveryRespDto(
                d.id, null, d.deliveryDate, d.requestDate, d.totalAmount, 
                d.remainingBalance, d.commercialUsername, d.reference, null,
                d.operationConsentCode, d.syncConsentCode, d.authenticityCode, d.plannedDeliveryDate
            ),
            tm.frequency,
            tm.amount,
            tm.notes,
            tm.societyShare,
            tm.availableContribution,
            tm.validatedMonths,
            tm.currentMonthDays,
            tm.operationConsentCode,
            tm.syncConsentCode,
            null,
            tm.carnetVerified,
            tm.carnetVerifiedAt,
            tm.carnetVerifiedBy,
            tm.registrationSource,
            CASE WHEN tm.registrationSource = com.optimize.elykia.core.enumaration.TontineMemberRegistrationSource.CUSTOMER_SPACE THEN true ELSE false END,
            false,
            null,
            tm.societyShareOverride,
            tm.societyShareStatus,
            tm.societyShareLocked,
            tm.societyShareComputed
        )
        FROM TontineMember tm
        LEFT JOIN tm.tontineSession s
        LEFT JOIN tm.client c
        LEFT JOIN tm.delivery d ON d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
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
             OR tm.deliveryStatus <> com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus.DELIVERED)
        """)
        Page<TontineMemberRespDto> findMembersDtoWithSearch(
                @Param("year") Integer year,
                @Param("commercial") String commercial,
                @Param("search") String search,
                @Param("deliveryStatus") TontineMemberDeliveryStatus deliveryStatus,
                @Param("carnetVerified") Boolean carnetVerified,
                @Param("registrationSource") TontineMemberRegistrationSource registrationSource,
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

        /**
         * {@code searchPattern} et {@code digitsPattern} sont des motifs LIKE déjà construits
         * ({@code %terme%}), ou une chaîne vide pour ne pas filtrer. Un null est traité comme vide :
         * un paramètre String null est lié en bytea et Postgres refuse {@code LIKE}.
         */
        default Page<RmFieldTontineRowDto> pageFieldRows(
                Integer year,
                State state,
                String searchPattern,
                String digitsPattern,
                String progress,
                Pageable pageable) {
            return pageFieldRowsQuery(
                    year,
                    state,
                    searchPattern == null ? "" : searchPattern,
                    digitsPattern == null ? "" : digitsPattern,
                    progress,
                    pageable);
        }

        @Query(value = """
                SELECT new com.optimize.elykia.core.dto.sale.RmFieldTontineRowDto(
                    tm.id,
                    c.id,
                    trim(concat(coalesce(c.firstname, ''), ' ', coalesce(c.lastname, ''))),
                    c.phone,
                    c.quarter,
                    c.tontineCollector,
                    s.year,
                    tm.amount,
                    tm.totalContribution,
                    tm.carnetVerified
                )
                FROM TontineMember tm
                JOIN tm.tontineSession s
                JOIN tm.client c
                WHERE s.year = :year
                  AND tm.state = :state
                  AND (
                    :searchPattern = ''
                    OR cast(function('translate', lower(concat(coalesce(c.firstname, ''), ' ', coalesce(c.lastname, ''))),
                        'àâäéèêëïîôùûüç', 'aaaeeeeiioouuuc') as string) LIKE cast(:searchPattern as string)
                    OR cast(function('translate', lower(coalesce(c.quarter, '')),
                        'àâäéèêëïîôùûüç', 'aaaeeeeiioouuuc') as string) LIKE cast(:searchPattern as string)
                    OR cast(function('translate', lower(coalesce(c.tontineCollector, '')),
                        'àâäéèêëïîôùûüç', 'aaaeeeeiioouuuc') as string) LIKE cast(:searchPattern as string)
                    OR lower(coalesce(c.phone, '')) LIKE cast(:searchPattern as string)
                    OR (:digitsPattern <> '' AND lower(cast(function('replace', coalesce(c.phone, ''), ' ', '') as string)) LIKE cast(:digitsPattern as string))
                  )
                """ + RmFieldListProgressSql.TONTINE_JPQL + """
                ORDER BY c.lastname ASC, c.firstname ASC, tm.id ASC
                """,
                countQuery = """
                SELECT COUNT(tm.id)
                FROM TontineMember tm
                JOIN tm.tontineSession s
                JOIN tm.client c
                WHERE s.year = :year
                  AND tm.state = :state
                  AND (
                    :searchPattern = ''
                    OR cast(function('translate', lower(concat(coalesce(c.firstname, ''), ' ', coalesce(c.lastname, ''))),
                        'àâäéèêëïîôùûüç', 'aaaeeeeiioouuuc') as string) LIKE cast(:searchPattern as string)
                    OR cast(function('translate', lower(coalesce(c.quarter, '')),
                        'àâäéèêëïîôùûüç', 'aaaeeeeiioouuuc') as string) LIKE cast(:searchPattern as string)
                    OR cast(function('translate', lower(coalesce(c.tontineCollector, '')),
                        'àâäéèêëïîôùûüç', 'aaaeeeeiioouuuc') as string) LIKE cast(:searchPattern as string)
                    OR lower(coalesce(c.phone, '')) LIKE cast(:searchPattern as string)
                    OR (:digitsPattern <> '' AND lower(cast(function('replace', coalesce(c.phone, ''), ' ', '') as string)) LIKE cast(:digitsPattern as string))
                  )
                """ + RmFieldListProgressSql.TONTINE_JPQL)
        Page<RmFieldTontineRowDto> pageFieldRowsQuery(
                @Param("year") Integer year,
                @Param("state") State state,
                @Param("searchPattern") String searchPattern,
                @Param("digitsPattern") String digitsPattern,
                @Param("progress") String progress,
                Pageable pageable);

        @Query("""
                SELECT COUNT(tm) FROM TontineMember tm
                JOIN tm.tontineSession s
                JOIN tm.client c
                WHERE tm.state = com.optimize.common.entities.enums.State.ENABLED
                  AND s.year = :year
                  AND tm.deliveryStatus = com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus.SESSION_INPROGRESS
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

        @Query(value = """
                SELECT new com.optimize.elykia.core.dto.portfolio.FormerTontineMemberDto(
                    tm.id,
                    s.year,
                    c.id,
                    c.code,
                    c.firstname,
                    c.lastname,
                    c.phone,
                    c.quarter,
                    COALESCE((
                        SELECT SUM(tc.amount) FROM TontineCollection tc
                        WHERE tc.tontineMember = tm
                          AND tc.state = com.optimize.common.entities.enums.State.ENABLED
                          AND LOWER(tc.commercialUsername) = LOWER(:commercial)
                    ), 0.0),
                    (
                        SELECT COUNT(tc2.id) FROM TontineCollection tc2
                        WHERE tc2.tontineMember = tm
                          AND tc2.state = com.optimize.common.entities.enums.State.ENABLED
                          AND LOWER(tc2.commercialUsername) = LOWER(:commercial)
                    )
                )
                FROM TontineMember tm
                JOIN tm.client c
                JOIN tm.tontineSession s
                WHERE tm.state = com.optimize.common.entities.enums.State.ENABLED
                  AND (c.tontineCollector IS NULL OR LOWER(c.tontineCollector) <> LOWER(:commercial))
                  AND (
                    EXISTS (
                        SELECT 1 FROM TontineCollection tc3
                        WHERE tc3.tontineMember = tm
                          AND tc3.state = com.optimize.common.entities.enums.State.ENABLED
                          AND LOWER(tc3.commercialUsername) = LOWER(:commercial)
                    )
                    OR EXISTS (
                        SELECT 1 FROM com.optimize.elykia.client.entity.ClientCollectorHistory h
                        WHERE h.clientId = c.id
                          AND h.collectorType = com.optimize.elykia.client.enumeration.ClientCollectorType.TONTINE
                          AND h.state = com.optimize.common.entities.enums.State.ENABLED
                          AND h.oldCollector IS NOT NULL
                          AND LOWER(h.oldCollector) = LOWER(:commercial)
                    )
                  )
                ORDER BY c.lastname ASC, c.firstname ASC, s.year DESC, tm.id DESC
                """,
                countQuery = """
                SELECT COUNT(tm) FROM TontineMember tm
                JOIN tm.client c
                WHERE tm.state = com.optimize.common.entities.enums.State.ENABLED
                  AND (c.tontineCollector IS NULL OR LOWER(c.tontineCollector) <> LOWER(:commercial))
                  AND (
                    EXISTS (
                        SELECT 1 FROM TontineCollection tc3
                        WHERE tc3.tontineMember = tm
                          AND tc3.state = com.optimize.common.entities.enums.State.ENABLED
                          AND LOWER(tc3.commercialUsername) = LOWER(:commercial)
                    )
                    OR EXISTS (
                        SELECT 1 FROM com.optimize.elykia.client.entity.ClientCollectorHistory h
                        WHERE h.clientId = c.id
                          AND h.collectorType = com.optimize.elykia.client.enumeration.ClientCollectorType.TONTINE
                          AND h.state = com.optimize.common.entities.enums.State.ENABLED
                          AND h.oldCollector IS NOT NULL
                          AND LOWER(h.oldCollector) = LOWER(:commercial)
                    )
                  )
                """)
        Page<com.optimize.elykia.core.dto.portfolio.FormerTontineMemberDto> findFormerMembers(
                @Param("commercial") String commercial,
                Pageable pageable);

        /** Board de pilotage des livraisons : un membre de la session et sa commande éventuelle. */
        @Query("""
                SELECT new com.optimize.elykia.core.service.tontine.board.BoardMemberRow(
                    tm.id, c.id, c.code, c.firstname, c.lastname, c.phone, c.quarter, c.tontineCollector,
                    tm.deliveryStatus, tm.availableContribution, tm.societyShare,
                    d.id, d.totalAmount, d.plannedDeliveryDate, d.deliveryDate, d.reference
                )
                FROM TontineMember tm
                JOIN tm.client c
                JOIN tm.tontineSession s
                LEFT JOIN tm.delivery d ON d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
                WHERE s.year = :year
                  AND tm.state = :state
                """)
        List<com.optimize.elykia.core.service.tontine.board.BoardMemberRow> findBoardMemberRows(
                        @Param("year") Integer year,
                        @Param("state") State state);

        /** Board de pilotage des livraisons : articles de toutes les commandes de la session. */
        @Query("""
                SELECT new com.optimize.elykia.core.service.tontine.board.BoardItemRow(d.id, i.articleName, i.quantity)
                FROM TontineDeliveryItem i
                JOIN i.delivery d
                JOIN d.tontineMember tm
                JOIN tm.tontineSession s
                WHERE s.year = :year
                  AND tm.state = :state
                  AND d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
                """)
        List<com.optimize.elykia.core.service.tontine.board.BoardItemRow> findBoardItemRows(
                        @Param("year") Integer year,
                        @Param("state") State state);
}
