package com.optimize.elykia.client.repository;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.client.dto.ClientPhotoDto;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientRegistrationSource;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.spec.ClientCommercialPredicates;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static com.optimize.common.entities.repository.spec.BaseSpecifications.from;

public interface ClientRepository extends GenericRepository<Client, Long> {

    List<Client> findByCreditCommercialUsernameAndCreditInProgressIsTrueAndStateOrderByQuarterAsc(String username, State state);

    Page<Client> findByCreditCommercialUsernameAndCreditInProgressIsTrueAndStateOrderByQuarterAsc(String username, State state,
            Pageable pageable);

    default Page<Client> elasticsearch(String keyword, String username, Boolean tontine, Pageable pageable) {
        return elasticsearch(keyword, username, tontine, null, null, null, pageable);
    }

    default Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            Pageable pageable) {
        return elasticsearch(keyword, username, tontine, collectorType, null, null, pageable);
    }

    default Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            ClientRegistrationSource registrationSource, Pageable pageable) {
        return elasticsearch(keyword, username, tontine, collectorType, registrationSource, null, pageable);
    }

    default Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            ClientRegistrationSource registrationSource, Boolean activeOnly, Pageable pageable) {
        return elasticsearch(keyword, username, tontine, collectorType, registrationSource, activeOnly, null, pageable);
    }

    default Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            ClientRegistrationSource registrationSource, Boolean activeOnly,
            ClientActivationStatus activationStatus, Pageable pageable) {
        return findAll(getElasticsearchCriteria(keyword, username, Boolean.TRUE.equals(tontine), collectorType,
                registrationSource, activeOnly, activationStatus), pageable);
    }

    default Specification<Client> getElasticsearchCriteria(String keyword, String username, boolean tontine) {
        return getElasticsearchCriteria(keyword, username, tontine, null, null, null, null);
    }

    default Specification<Client> getElasticsearchCriteria(String keyword, String username, boolean tontine,
            String collectorType) {
        return getElasticsearchCriteria(keyword, username, tontine, collectorType, null, null, null);
    }

    default Specification<Client> getElasticsearchCriteria(String keyword, String username, boolean tontine,
            String collectorType, ClientRegistrationSource registrationSource) {
        return getElasticsearchCriteria(keyword, username, tontine, collectorType, registrationSource, null, null);
    }

    default Specification<Client> getElasticsearchCriteria(String keyword, String username, boolean tontine,
            String collectorType, ClientRegistrationSource registrationSource, Boolean activeOnly) {
        return getElasticsearchCriteria(keyword, username, tontine, collectorType, registrationSource, activeOnly, null);
    }

    default Specification<Client> getElasticsearchCriteria(String keyword, String username, boolean tontine,
            String collectorType, ClientRegistrationSource registrationSource, Boolean activeOnly,
            ClientActivationStatus activationStatus) {
        final String searchKeyword = String.format("%%%s%%", keyword.toLowerCase());

        return (root, query, cb) -> {
            jakarta.persistence.criteria.Predicate p = cb.or(
                    cb.like(cb.lower(root.get("firstname")), searchKeyword),
                    cb.like(cb.lower(root.get("lastname")), searchKeyword),
                    cb.like(cb.lower(root.get("address")), searchKeyword),
                    cb.like(cb.lower(root.get("phone")), searchKeyword),
                    cb.like(cb.lower(root.get("cardID")), searchKeyword),
                    cb.like(cb.lower(root.get("contactPersonName")), searchKeyword),
                    cb.like(cb.lower(root.get("contactPersonPhone")), searchKeyword),
                    cb.like(cb.lower(root.get("contactPersonAddress")), searchKeyword),
                    cb.like(cb.lower(root.get("collector")), searchKeyword),
                    cb.like(cb.lower(root.get("tontineCollector")), searchKeyword),
                    cb.like(cb.lower(root.get("agencyCollector")), searchKeyword),
                    cb.like(cb.lower(root.get("recoveryCollector")), searchKeyword),
                    cb.like(cb.lower(root.get("quarter")), searchKeyword),
                    cb.like(cb.lower(root.get("cardType")), searchKeyword));
            if (registrationSource != null) {
                p = cb.and(p, cb.equal(root.get("registrationSource"), registrationSource));
            }
            if (activationStatus != null) {
                p = cb.and(p, cb.equal(root.get("activationStatus"), activationStatus));
            } else if (Boolean.TRUE.equals(activeOnly)) {
                p = cb.and(p, cb.equal(root.get("activationStatus"), ClientActivationStatus.ACTIVE));
            }
            if (Objects.nonNull(username) && username.startsWith("COM")) {
                if (tontine) {
                    jakarta.persistence.criteria.Predicate p2 = cb.and(p,
                            cb.equal(root.get("tontineCollector"), username));
                    return cb.and(p2, cb.notEqual(root.get("state"), State.DELETED));
                }
                jakarta.persistence.criteria.Predicate p2 = cb.and(p,
                        ClientCommercialPredicates.collectorEquals(root, cb, username, collectorType));
                return cb.and(p2, cb.notEqual(root.get("state"), State.DELETED));
            }

            return cb.and(p, cb.notEqual(root.get("state"), State.DELETED));
        };
    }

    @Query(value = """
                SELECT new com.optimize.elykia.client.dto.ClientRespDto(c.id,
                c.firstname, c.lastname, c.address, c.phone, c.cardID, c.cardType, c.dateOfBirth,
                c.contactPersonName, c.contactPersonPhone, c.contactPersonAddress, c.collector,
                c.quarter, c.creditInProgress, c.businessCreditInProgress, c.businessCreditAuthorized, c.businessCreditAuthorizedBy, c.businessCreditAuthorizedAt, c.occupation, c.clientType, c.latitude, c.longitude,
                c.mll, c.syncDate, c.code, c.profilPhotoUrl, c.cardPhotoUrl, c.tontineCollector, c.createdDate, c.profilPhotoThumbUrl, c.cardPhotoThumbUrl, c.registrationSource,
                c.activationStatus, c.capturedAt, c.lastRenewedAt, c.phoneVerifiedWithClient, c.activeCycleYear)
                FROM Client c
                WHERE (c.creditCommercialUsername = :collector OR c.tontineCommercialUsername = :collector OR c.agencyCommercialUsername = :collector OR c.recoveryCommercialUsername = :collector)
                  AND c.clientType = :clientType AND c.state = :state
                  AND c.activationStatus <> com.optimize.elykia.client.enumeration.ClientActivationStatus.ARCHIVED
                  AND (:activeOnly <> true OR c.activationStatus = com.optimize.elykia.client.enumeration.ClientActivationStatus.ACTIVE)
            """)
    Page<ClientRespDto> findByCollectorAndClientTypeAndState(
            @Param("collector") String collector,
            @Param("clientType") ClientType clientType,
            @Param("state") State state,
            @Param("activeOnly") Boolean activeOnly,
            Pageable pageable);

    default Page<ClientRespDto> findByCollectorAndClientTypeAndState(String collector, ClientType clientType,
            State state, Pageable pageable) {
        return findByCollectorAndClientTypeAndState(collector, clientType, state, false, pageable);
    }

    @Query(value = """
                SELECT new com.optimize.elykia.client.dto.ClientRespDto(c.id,
                c.firstname, c.lastname, c.address, c.phone, c.cardID, c.cardType, c.dateOfBirth,
                c.contactPersonName, c.contactPersonPhone, c.contactPersonAddress, c.tontineCollector,
                c.quarter, c.creditInProgress, c.businessCreditInProgress, c.businessCreditAuthorized, c.businessCreditAuthorizedBy, c.businessCreditAuthorizedAt, c.occupation, c.clientType, c.latitude, c.longitude,
                c.mll, c.syncDate, c.code, c.profilPhotoUrl, c.cardPhotoUrl, c.tontineCollector, c.createdDate, c.profilPhotoThumbUrl, c.cardPhotoThumbUrl, c.registrationSource,
                c.activationStatus, c.capturedAt, c.lastRenewedAt, c.phoneVerifiedWithClient, c.activeCycleYear)
                FROM Client c
                WHERE c.tontineCommercialUsername = :collector AND c.clientType = :clientType AND c.state = :state
            """)
    Page<ClientRespDto> findByTontineCollectorAndClientTypeAndState(String collector, ClientType clientType,
            State state, Pageable pageable);

    @Query(value = """
                SELECT new com.optimize.elykia.client.dto.ClientRespDto(c.id,
                c.firstname, c.lastname, c.address, c.phone, c.cardID, c.cardType, c.dateOfBirth,
                c.contactPersonName, c.contactPersonPhone, c.contactPersonAddress, c.collector,
                c.quarter, c.creditInProgress, c.businessCreditInProgress, c.businessCreditAuthorized, c.businessCreditAuthorizedBy, c.businessCreditAuthorizedAt, c.occupation, c.clientType, c.latitude, c.longitude,
                c.mll, c.syncDate, c.code, c.profilPhotoUrl, c.cardPhotoUrl, c.tontineCollector, c.createdDate, c.profilPhotoThumbUrl, c.cardPhotoThumbUrl, c.registrationSource,
                c.activationStatus, c.capturedAt, c.lastRenewedAt, c.phoneVerifiedWithClient, c.activeCycleYear)
                FROM Client c
                WHERE (c.creditCommercialUsername = :collector OR c.tontineCommercialUsername = :collector OR c.agencyCommercialUsername = :collector OR c.recoveryCommercialUsername = :collector) AND c.clientType = :clientType AND c.state = :state
            """)
    Page<ClientRespDto> findByCollectorAndTontineCollectorAndClientTypeAndState(String collector, ClientType clientType,
            State state, Pageable pageable);

    @Query(value = """
                SELECT new com.optimize.elykia.client.dto.ClientRespDto(c.id,
                c.firstname, c.lastname, c.address, c.phone, c.cardID, c.cardType, c.dateOfBirth,
                c.contactPersonName, c.contactPersonPhone, c.contactPersonAddress, c.collector,
                c.quarter, c.creditInProgress, c.businessCreditInProgress, c.businessCreditAuthorized, c.businessCreditAuthorizedBy, c.businessCreditAuthorizedAt, c.occupation, c.clientType, c.latitude, c.longitude,
                c.mll, c.syncDate, c.code, c.profilPhotoUrl, c.cardPhotoUrl, c.tontineCollector, c.createdDate, c.profilPhotoThumbUrl, c.cardPhotoThumbUrl, c.registrationSource,
                c.activationStatus, c.capturedAt, c.lastRenewedAt, c.phoneVerifiedWithClient, c.activeCycleYear)
                FROM Client c
                WHERE c.state <> :state

            """)
    Page<ClientRespDto> getByStateNot(State state, Pageable pageable);

    @Query(value = "SELECT c.profilPhoto FROM Client c WHERE c.id = :id")
    byte[] getProfilPhoto(Long id);

    @Query(value = "SELECT c.IDDoc FROM Client c WHERE c.id = :id")
    byte[] getCardPhoto(Long id);

    @Query(value = "SELECT new com.optimize.elykia.client.dto.ClientPhotoDto(c.id, c.profilPhoto) FROM Client c WHERE c.id IN :ids")
    List<ClientPhotoDto> getProfilPhotos(List<Long> ids);

    @Query(value = "SELECT new com.optimize.elykia.client.dto.ClientPhotoDto(c.id, c.IDDoc) FROM Client c WHERE c.id IN :ids")
    List<ClientPhotoDto> getCardPhotos(List<Long> ids);

    @Query(value = "SELECT c FROM Client c WHERE c.id IN :ids")
    List<Client> findAllByIds(List<Long> ids);

    boolean existsByFirstnameAndLastname(String firstname, String lastname);

    // AJOUTÉ : Méthodes pour la vérification de l'unicité
    boolean existsByPhoneAndIdNot(String phone, Long id);
    
    boolean existsByPhoneAndFirstnameAndLastname(String phone, String firstname, String lastname);
    
    Optional<Client> findByPhoneAndFirstnameAndLastname(String phone, String firstname, String lastname);

    boolean existsByCardIDAndIdNot(String cardID, Long id);

    boolean existsByCardIDAndFirstnameAndLastname(String cardID, String firstname, String lastname);
    
    Optional<Client> findByCardIDAndFirstnameAndLastname(String cardID, String firstname, String lastname);

    Optional<Client> findByPhoneAndIdNot(String phone, Long id);

    Optional<Client> findByCardIDAndIdNot(String cardID, Long id);

    /**
     * Retrouve un autre client dont le téléphone, une fois réduit aux chiffres,
     * vaut {@code digits} ou le même numéro préfixé 228 / 00228.
     */
    @Query(value = """
            SELECT c.id FROM client c
            WHERE c.id <> :excludeId
              AND c.visibility <> 'DELETED'
              AND (
                    regexp_replace(coalesce(c.phone, ''), '[^0-9]', '', 'g') = :digits
                    OR regexp_replace(coalesce(c.phone, ''), '[^0-9]', '', 'g') = ('228' || :digits)
                    OR regexp_replace(coalesce(c.phone, ''), '[^0-9]', '', 'g') = ('00228' || :digits)
                  )
            LIMIT 1
            """, nativeQuery = true)
    List<Long> findIdByNormalizedPhone(@Param("excludeId") long excludeId, @Param("digits") String digits);

    @Query(value = """
            SELECT c.id FROM client c
            WHERE c.id <> :excludeId
              AND c.visibility <> 'DELETED'
              AND upper(regexp_replace(coalesce(c.cardid, ''), '[^A-Za-z0-9]', '', 'g')) = :cardKey
            LIMIT 1
            """, nativeQuery = true)
    List<Long> findIdByNormalizedCard(@Param("excludeId") long excludeId, @Param("cardKey") String cardKey);

    List<Client> findByClientTypeAndState(ClientType clientType, State state);

    Optional<Client> findFirstByPhoneAndClientTypeAndState(String phone, ClientType clientType, State state);

    Page<Client> findByActivationStatusAndClientTypeAndState(
            ClientActivationStatus activationStatus, ClientType clientType, State state, Pageable pageable);

    List<Client> findByActivationStatusAndClientTypeAndState(
            ClientActivationStatus activationStatus, ClientType clientType, State state);

    List<Client> findByActivationStatusAndStateNot(ClientActivationStatus activationStatus, State state);

    long countByActivationStatusAndStateNot(ClientActivationStatus activationStatus, State state);

    List<Client> findByActivationStatusAndAgencyIdAndStateNotOrderByLastnameAscFirstnameAsc(
            ClientActivationStatus activationStatus, Long agencyId, State state);

    long countByActivationStatusAndLastRenewedAtIsNotNullAndStateNot(
            ClientActivationStatus activationStatus, State state);

    long countByActivationStatusAndLastRenewedAtIsNullAndStateNot(
            ClientActivationStatus activationStatus, State state);

    long countByActivationStatusAndActiveCycleYearAndLastRenewedAtIsNullAndStateNot(
            ClientActivationStatus activationStatus, Integer activeCycleYear, State state);

    long countByActivationStatusAndActiveCycleYearAndLastRenewedAtIsNotNullAndStateNot(
            ClientActivationStatus activationStatus, Integer activeCycleYear, State state);

    long countByActivationStatusAndCreditInProgressTrueAndStateNot(
            ClientActivationStatus activationStatus, State state);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Client c WHERE c.id = :id")
    Optional<Client> findByIdForUpdate(@Param("id") Long id);

    /** Renouvellements enregistrés depuis {@code since}, regroupés par utilisateur (RG-39). */
    @Query("""
            SELECT c.lastRenewedBy, COUNT(c) FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
            AND c.lastRenewedAt >= :since AND c.lastRenewedBy IS NOT NULL
            GROUP BY c.lastRenewedBy ORDER BY COUNT(c) DESC
            """)
    List<Object[]> countRenewalsSinceGroupedByUser(@Param("since") java.time.LocalDateTime since);

    boolean existsByPhone(String phone);

    boolean existsByCardID(String cardID);

    @Query("SELECT new com.optimize.elykia.client.dto.ClientRespDto(c.id, c.firstname, c.lastname, c.address, c.phone, c.cardID, c.cardType, c.dateOfBirth, c.contactPersonName, c.contactPersonPhone, c.contactPersonAddress, c.collector, c.quarter, c.creditInProgress, c.businessCreditInProgress, c.businessCreditAuthorized, c.businessCreditAuthorizedBy, c.businessCreditAuthorizedAt, c.occupation, c.clientType, c.latitude, c.longitude, c.mll, c.syncDate, c.code, c.profilPhotoUrl, c.cardPhotoUrl, c.tontineCollector, c.createdDate, c.profilPhotoThumbUrl, c.cardPhotoThumbUrl, c.registrationSource, c.activationStatus, c.capturedAt, c.lastRenewedAt, c.phoneVerifiedWithClient, c.activeCycleYear) " +
       "FROM Client c " +
       "WHERE c.state <> com.optimize.common.entities.enums.State.DELETED " +
       "AND (:#{#mobile != true} = true OR c.activationStatus <> com.optimize.elykia.client.enumeration.ClientActivationStatus.ARCHIVED) " +
       "AND (:#{#username == null} = true OR ( " +
       "    (:#{#tontine == true} = true AND c.tontineCommercialUsername = :username) OR " +
       "    (:#{#mobile == true} = true AND " + ClientCommercialPredicates.ANY_EQUALS_C_USERNAME + ") OR " +
       "    (:#{#tontine != true AND #mobile != true} = true AND (" +
       "        (:#{#collectorType == 'CREDIT'} = true AND c.creditCommercialUsername = :username) OR " +
       "        (:#{#collectorType == 'TONTINE'} = true AND c.tontineCommercialUsername = :username) OR " +
       "        (:#{#collectorType != 'CREDIT' AND #collectorType != 'TONTINE'} = true AND " + ClientCommercialPredicates.ANY_EQUALS_C_USERNAME + ")" +
       "    ))" +
       ")) " +
       "AND (:#{#registrationSource == null} = true OR c.registrationSource = :registrationSource) " +
       "AND (:#{#activationStatus == null} = true OR c.activationStatus = :activationStatus) " +
       "AND (:#{#activationStatus != null OR #activeOnly != true} = true OR c.activationStatus = com.optimize.elykia.client.enumeration.ClientActivationStatus.ACTIVE)")
    Page<ClientRespDto> findClientsDto(
            @Param("username") String username,
            @Param("tontine") Boolean tontine,
            @Param("mobile") Boolean mobile,
            @Param("collectorType") String collectorType,
            @Param("registrationSource") ClientRegistrationSource registrationSource,
            @Param("activeOnly") Boolean activeOnly,
            @Param("activationStatus") ClientActivationStatus activationStatus,
            Pageable pageable);

    default Page<ClientRespDto> findClientsDto(String username, Boolean tontine, Boolean mobile,
            String collectorType, ClientRegistrationSource registrationSource, Boolean activeOnly, Pageable pageable) {
        return findClientsDto(username, tontine, mobile, collectorType, registrationSource, activeOnly, null, pageable);
    }

    default Page<ClientRespDto> findClientsDto(String username, Boolean tontine, Boolean mobile,
            String collectorType, ClientRegistrationSource registrationSource, Pageable pageable) {
        return findClientsDto(username, tontine, mobile, collectorType, registrationSource, null, null, pageable);
    }

    default Page<ClientRespDto> findClientsDto(String username, Boolean tontine, Boolean mobile,
            String collectorType, Pageable pageable) {
        return findClientsDto(username, tontine, mobile, collectorType, null, null, null, pageable);
    }

    default Page<ClientRespDto> findClientsDto(String username, Boolean tontine, Boolean mobile, Pageable pageable) {
        return findClientsDto(username, tontine, mobile, null, null, null, null, pageable);
    }

    @Query("""
            SELECT COUNT(c) FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
            AND c.activationStatus = :status
            AND (:#{#username == null} = true OR (
                (:#{#collectorType == 'CREDIT'} = true AND c.creditCommercialUsername = :username) OR
                (:#{#collectorType == 'TONTINE'} = true AND c.tontineCommercialUsername = :username) OR
                (:#{#collectorType != 'CREDIT' AND #collectorType != 'TONTINE'} = true AND (c.creditCommercialUsername = :username OR c.tontineCommercialUsername = :username OR c.agencyCommercialUsername = :username OR c.recoveryCommercialUsername = :username))
            ))
            """)
    long countClientsByActivationStatus(
            @Param("username") String username,
            @Param("collectorType") String collectorType,
            @Param("status") ClientActivationStatus status);

    @Query("""
            SELECT COUNT(c) FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
            AND c.activationStatus = com.optimize.elykia.client.enumeration.ClientActivationStatus.ACTIVE
            AND (:#{#username == null} = true OR (
                (:#{#collectorType == 'CREDIT'} = true AND c.creditCommercialUsername = :username) OR
                (:#{#collectorType == 'TONTINE'} = true AND c.tontineCommercialUsername = :username) OR
                (:#{#collectorType != 'CREDIT' AND #collectorType != 'TONTINE'} = true AND (c.creditCommercialUsername = :username OR c.tontineCommercialUsername = :username OR c.agencyCommercialUsername = :username OR c.recoveryCommercialUsername = :username))
            ))
            """)
    long countActiveClients(@Param("username") String username, @Param("collectorType") String collectorType);

    default long countActiveClients(String username) {
        return countActiveClients(username, null);
    }

    @Query("""
            SELECT COUNT(c) FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
            AND c.creditInProgress = true
            AND (:#{#username == null} = true OR (
                (:#{#collectorType == 'CREDIT'} = true AND c.creditCommercialUsername = :username) OR
                (:#{#collectorType == 'TONTINE'} = true AND c.tontineCommercialUsername = :username) OR
                (:#{#collectorType != 'CREDIT' AND #collectorType != 'TONTINE'} = true AND (c.creditCommercialUsername = :username OR c.tontineCommercialUsername = :username OR c.agencyCommercialUsername = :username OR c.recoveryCommercialUsername = :username))
            ))
            """)
    long countClientsWithCreditInProgress(@Param("username") String username, @Param("collectorType") String collectorType);

    default long countClientsWithCreditInProgress(String username) {
        return countClientsWithCreditInProgress(username, null);
    }

    @Query("""
            SELECT COUNT(c) FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
            AND c.isTontineMember = true
            AND (:#{#username == null} = true OR (
                (:#{#collectorType == 'CREDIT'} = true AND c.creditCommercialUsername = :username) OR
                (:#{#collectorType == 'TONTINE'} = true AND c.tontineCommercialUsername = :username) OR
                (:#{#collectorType != 'CREDIT' AND #collectorType != 'TONTINE'} = true AND (c.creditCommercialUsername = :username OR c.tontineCommercialUsername = :username OR c.agencyCommercialUsername = :username OR c.recoveryCommercialUsername = :username))
            ))
            """)
    long countTontineMembers(@Param("username") String username, @Param("collectorType") String collectorType);

    default long countTontineMembers(String username) {
        return countTontineMembers(username, null);
    }

    @Query("""
            SELECT COUNT(c) FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
            AND (c.creditInProgress IS NULL OR c.creditInProgress = false)
            AND c.isTontineMember = false
            AND (:#{#username == null} = true OR (
                (:#{#collectorType == 'CREDIT'} = true AND c.creditCommercialUsername = :username) OR
                (:#{#collectorType == 'TONTINE'} = true AND c.tontineCommercialUsername = :username) OR
                (:#{#collectorType != 'CREDIT' AND #collectorType != 'TONTINE'} = true AND (c.creditCommercialUsername = :username OR c.tontineCommercialUsername = :username OR c.agencyCommercialUsername = :username OR c.recoveryCommercialUsername = :username))
            ))
            """)
    long countClientsWithoutCreditNorTontine(@Param("username") String username, @Param("collectorType") String collectorType);

    default long countClientsWithoutCreditNorTontine(String username) {
        return countClientsWithoutCreditNorTontine(username, null);
    }

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Client c SET c.collector = :collector
            WHERE c.id IN :clientIds AND c.state <> com.optimize.common.entities.enums.State.DELETED
            """)
    int bulkUpdateCollector(@Param("clientIds") List<Long> clientIds, @Param("collector") String collector);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Client c SET c.tontineCollector = :tontineCollector
            WHERE c.id IN :clientIds AND c.state <> com.optimize.common.entities.enums.State.DELETED
            """)
    int bulkUpdateTontineCollector(@Param("clientIds") List<Long> clientIds,
            @Param("tontineCollector") String tontineCollector);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Client c SET c.recoveryCollector = :recoveryCollector
            WHERE c.id IN :clientIds AND c.state <> com.optimize.common.entities.enums.State.DELETED
            """)
    int bulkUpdateRecoveryCollector(@Param("clientIds") List<Long> clientIds,
            @Param("recoveryCollector") String recoveryCollector);

    @Query("""
            SELECT c.id as id, c.collector as collector, c.tontineCollector as tontineCollector
            FROM Client c
            WHERE c.id IN :clientIds AND c.state <> com.optimize.common.entities.enums.State.DELETED
            """)
    List<ClientCollectorSnapshot> findCollectorSnapshotsByIds(@Param("clientIds") List<Long> clientIds);

    @Query("""
            SELECT c FROM Client c
            WHERE (c.creditCommercialUsername = :collector OR c.tontineCommercialUsername = :collector OR c.agencyCommercialUsername = :collector OR c.recoveryCommercialUsername = :collector)
              AND c.clientType = :clientType
              AND c.state = :state
            ORDER BY c.quarter ASC, c.lastname ASC, c.firstname ASC
            """)
    List<Client> findAllEnabledClientsForCommercialExport(
            @Param("collector") String collector,
            @Param("clientType") ClientType clientType,
            @Param("state") State state);

    /** Tableau de bord Clients. */
    long countByState(State state);

    long countByStateAndCreatedDateGreaterThanEqual(State state, java.time.LocalDateTime since);

    long countByStateAndCreditInProgressTrue(State state);

    /**
     * Compteurs de pilotage par agence / commercial / statut d'activation :
     * [agencyId, commercialUsername, activationStatus, total, renouvelés depuis {@code renewedSince}].
     * Seuls les clients (hors promoteurs) non supprimés sont comptés.
     */
    @Query("""
            SELECT c.agencyId, c.commercialUsername, c.activationStatus, COUNT(c),
                   SUM(CASE WHEN c.lastRenewedAt >= :renewedSince THEN 1 ELSE 0 END)
            FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
              AND c.clientType = com.optimize.elykia.client.enumeration.ClientType.CLIENT
              AND (:agencyId IS NULL OR c.agencyId = :agencyId)
            GROUP BY c.agencyId, c.commercialUsername, c.activationStatus
            """)
    List<Object[]> countByActivationStatusGrouped(
            @Param("agencyId") Long agencyId,
            @Param("renewedSince") java.time.LocalDateTime renewedSince);

    @Query("""
            SELECT c FROM Client c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
              AND c.clientType = com.optimize.elykia.client.enumeration.ClientType.CLIENT
              AND (:agencyId IS NULL OR c.agencyId = :agencyId)
              AND (:status IS NULL OR c.secretaryVerificationStatus = :status)
              AND (CAST(:search AS String) IS NULL OR CAST(:search AS String) = ''
                   OR LOWER(c.firstname) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(c.lastname) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(c.phone) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(c.code) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
            ORDER BY c.createdDate DESC, c.id DESC
            """)
    Page<Client> findForSecretaryVerification(
            @Param("agencyId") Long agencyId,
            @Param("status") com.optimize.elykia.client.enumeration.SecretaryVerificationStatus status,
            @Param("search") String search,
            Pageable pageable);

    long countByAgencyIdAndSecretaryVerificationStatusAndStateNot(
            Long agencyId,
            com.optimize.elykia.client.enumeration.SecretaryVerificationStatus status,
            State excludedState);
}
