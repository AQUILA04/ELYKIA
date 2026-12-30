package com.optimize.elykia.notification.infrastructure.persistence;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.repository.BaseRepository;
import com.optimize.elykia.notification.domain.AppNotification;
import com.optimize.elykia.notification.api.AppNotificationType;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AppNotificationRepository extends BaseRepository<AppNotification, Long, Long> {

    Optional<AppNotification> findByTypeAndEntityIdAndResolvedAtIsNull(
            AppNotificationType type, Long entityId);

    Optional<AppNotification> findByTypeAndEntityIdAndEntityReferenceAndResolvedAtIsNull(
            AppNotificationType type, Long entityId, String entityReference);

    Optional<AppNotification> findFirstByTypeAndEntityIdOrderByIdDesc(
            AppNotificationType type, Long entityId);

    @Query("""
            SELECT n FROM AppNotification n
            WHERE n.state = :state
              AND n.resolvedAt IS NULL
            ORDER BY n.operationDate DESC, n.id DESC
            """)
    List<AppNotification> findAllUnresolved(@Param("state") State state);

    /**
     * PROMOTER audience is type-scoped:
     * - PAYMENT_DECLARATION / CUSTOMER_ORDER → credit {@code targetCollector} only
     * - TONTINE_CATCHUP / TONTINE_PAYMENT_DECLARATION → {@code tontineCollector}
     *   (fallback {@code targetCollector}) only
     */
    @Query("""
            SELECT n FROM AppNotification n
            WHERE n.state = :state
              AND n.resolvedAt IS NULL
              AND (
                    (n.type IN (com.optimize.elykia.notification.api.AppNotificationType.PAYMENT_DECLARATION,
                                com.optimize.elykia.notification.api.AppNotificationType.CUSTOMER_ORDER)
                     AND UPPER(n.targetCollector) = UPPER(:username))
                 OR (n.type IN (com.optimize.elykia.notification.api.AppNotificationType.TONTINE_CATCHUP,
                                com.optimize.elykia.notification.api.AppNotificationType.TONTINE_PAYMENT_DECLARATION)
                     AND (
                          UPPER(n.tontineCollector) = UPPER(:username)
                          OR (n.tontineCollector IS NULL AND UPPER(n.targetCollector) = UPPER(:username))
                     ))
                 OR (n.type = com.optimize.elykia.notification.api.AppNotificationType.TONTINE_ENROLMENT
                     AND UPPER(n.tontineCollector) = UPPER(:username))
                 OR (n.type = com.optimize.elykia.notification.api.AppNotificationType.CARNET_ECART
                     AND UPPER(n.targetCollector) = UPPER(:username))
              )
            ORDER BY n.operationDate DESC, n.id DESC
            """)
    List<AppNotification> findUnresolvedForPromoter(
            @Param("username") String username, @Param("state") State state);

    @Query("""
            SELECT COUNT(n) FROM AppNotification n
            WHERE n.state = :state
              AND n.resolvedAt IS NULL
              AND n.id NOT IN (
                  SELECT r.notificationId FROM AppNotificationRead r
                  WHERE UPPER(r.username) = UPPER(:username)
              )
            """)
    long countUnreadUnresolvedForUser(@Param("username") String username, @Param("state") State state);

    @Query("""
            SELECT COUNT(n) FROM AppNotification n
            WHERE n.state = :state
              AND n.resolvedAt IS NULL
              AND (
                    (n.type IN (com.optimize.elykia.notification.api.AppNotificationType.PAYMENT_DECLARATION,
                                com.optimize.elykia.notification.api.AppNotificationType.CUSTOMER_ORDER)
                     AND UPPER(n.targetCollector) = UPPER(:username))
                 OR (n.type IN (com.optimize.elykia.notification.api.AppNotificationType.TONTINE_CATCHUP,
                                com.optimize.elykia.notification.api.AppNotificationType.TONTINE_PAYMENT_DECLARATION)
                     AND (
                          UPPER(n.tontineCollector) = UPPER(:username)
                          OR (n.tontineCollector IS NULL AND UPPER(n.targetCollector) = UPPER(:username))
                     ))
                 OR (n.type = com.optimize.elykia.notification.api.AppNotificationType.TONTINE_ENROLMENT
                     AND UPPER(n.tontineCollector) = UPPER(:username))
                 OR (n.type = com.optimize.elykia.notification.api.AppNotificationType.CARNET_ECART
                     AND UPPER(n.targetCollector) = UPPER(:username))
              )
              AND n.id NOT IN (
                  SELECT r.notificationId FROM AppNotificationRead r
                  WHERE UPPER(r.username) = UPPER(:username)
              )
            """)
    long countUnreadUnresolvedForPromoter(
            @Param("username") String username, @Param("state") State state);

    /**
     * Same as {@link #countUnreadUnresolvedForUser} but excludes {@code TONTINE_CATCHUP}
     * (used by the login toast — catchups alone must not trigger it).
     */
    @Query("""
            SELECT COUNT(n) FROM AppNotification n
            WHERE n.state = :state
              AND n.resolvedAt IS NULL
              AND n.type <> com.optimize.elykia.notification.api.AppNotificationType.TONTINE_CATCHUP
              AND n.id NOT IN (
                  SELECT r.notificationId FROM AppNotificationRead r
                  WHERE UPPER(r.username) = UPPER(:username)
              )
            """)
    long countUnreadUnresolvedExcludingCatchupForUser(
            @Param("username") String username, @Param("state") State state);

    /**
     * Same as {@link #countUnreadUnresolvedForPromoter} but excludes {@code TONTINE_CATCHUP}.
     */
    @Query("""
            SELECT COUNT(n) FROM AppNotification n
            WHERE n.state = :state
              AND n.resolvedAt IS NULL
              AND n.type <> com.optimize.elykia.notification.api.AppNotificationType.TONTINE_CATCHUP
              AND (
                    (n.type IN (com.optimize.elykia.notification.api.AppNotificationType.PAYMENT_DECLARATION,
                                com.optimize.elykia.notification.api.AppNotificationType.CUSTOMER_ORDER)
                     AND UPPER(n.targetCollector) = UPPER(:username))
                 OR (n.type = com.optimize.elykia.notification.api.AppNotificationType.TONTINE_PAYMENT_DECLARATION
                     AND (
                          UPPER(n.tontineCollector) = UPPER(:username)
                          OR (n.tontineCollector IS NULL AND UPPER(n.targetCollector) = UPPER(:username))
                     ))
                 OR (n.type = com.optimize.elykia.notification.api.AppNotificationType.TONTINE_ENROLMENT
                     AND UPPER(n.tontineCollector) = UPPER(:username))
                 OR (n.type = com.optimize.elykia.notification.api.AppNotificationType.CARNET_ECART
                     AND UPPER(n.targetCollector) = UPPER(:username))
              )
              AND n.id NOT IN (
                  SELECT r.notificationId FROM AppNotificationRead r
                  WHERE UPPER(r.username) = UPPER(:username)
              )
            """)
    long countUnreadUnresolvedExcludingCatchupForPromoter(
            @Param("username") String username, @Param("state") State state);

    @Modifying
    @Query("""
            UPDATE AppNotification n
            SET n.state = com.optimize.common.entities.enums.State.DELETED,
                n.resolvedAt = :now
            WHERE n.type = :type
              AND n.resolvedAt IS NULL
              AND n.entityId IN :ids
            """)
    int cancelUnresolvedByTypeAndEntityIds(
            @Param("type") AppNotificationType type,
            @Param("ids") Collection<Long> ids,
            @Param("now") LocalDateTime now);
}
