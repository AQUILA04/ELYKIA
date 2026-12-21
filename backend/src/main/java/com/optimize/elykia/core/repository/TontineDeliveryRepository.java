package com.optimize.elykia.core.repository;

import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TontineDeliveryRepository extends JpaRepository<TontineDelivery, Long>, JpaSpecificationExecutor<TontineDelivery> {

    /**
     * Identifiant du membre, sans charger l'entité. La remise verrouille ensuite
     * la ligne du membre : charger le membre avant ce verrou garderait un statut périmé.
     */
    @Query(value = "SELECT tontine_member_id FROM tontine_delivery WHERE id = :id", nativeQuery = true)
    List<Number> findMemberIdById(@Param("id") Long id);

    @Query("""
            SELECT d FROM TontineDelivery d LEFT JOIN FETCH d.items
            WHERE d.tontineMember.id = :memberId
              AND d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
            """)
    Optional<TontineDelivery> findByTontineMemberId(@Param("memberId") Long memberId);

    @Query("""
            SELECT d FROM TontineDelivery d
            WHERE d.tontineMember.id = :memberId
              AND d.reference = :reference
              AND d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
            """)
    Optional<TontineDelivery> findOpenByMemberAndReference(@Param("memberId") Long memberId,
                                                           @Param("reference") String reference);

    @Query("""
            SELECT DISTINCT d FROM TontineDelivery d
            LEFT JOIN FETCH d.items item
            LEFT JOIN FETCH item.articles
            JOIN FETCH d.tontineMember
            WHERE d.id IN :ids
            """)
    List<TontineDelivery> findAllWithItemsByIdIn(@Param("ids") Collection<Long> ids);

    /**
     * Verrou de ligne sur {@code tontine_delivery} seulement, dans l'ordre des identifiants
     * pour éviter les interblocages. À prendre avant de tester un lien de demande actif.
     */
    @Query(value = "SELECT id FROM tontine_delivery WHERE id IN (:ids) ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Number> lockByIdsOrdered(@Param("ids") Collection<Long> ids);

    boolean existsByTontineMemberId(Long memberId);

    /**
     * Quantités commandées par article (articleId, quantité, nombre de commandes) pour les commandes
     * d'un commercial dont le membre n'est pas encore livré, hors sessions terminées.
     */
    @Query("""
            SELECT item.articles.id, SUM(item.quantity), COUNT(DISTINCT d.id)
            FROM TontineDeliveryItem item
            JOIN item.delivery d
            JOIN d.tontineMember tm
            JOIN tm.tontineSession s
            WHERE d.commercialUsername = :commercial
              AND d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
              AND tm.deliveryStatus IN :statuses
              AND s.status <> com.optimize.elykia.core.enumaration.TontineSessionStatus.ENDED
            GROUP BY item.articles.id
            """)
    List<Object[]> reservedQuantitiesByArticle(@Param("commercial") String commercial,
                                               @Param("statuses") Collection<com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus> statuses);
    /** Commandes prévues à une date et pas encore remises (PDF des membres à livrer). */
    @Query("""
            SELECT DISTINCT d FROM TontineDelivery d
            JOIN FETCH d.tontineMember tm
            JOIN FETCH tm.client c
            LEFT JOIN FETCH d.items item
            LEFT JOIN FETCH item.articles
            WHERE d.plannedDeliveryDate = :date
              AND d.orderStatus = com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN
              AND tm.deliveryStatus IN :statuses
              AND (:commercial IS NULL OR d.commercialUsername = :commercial)
            """)
    List<TontineDelivery> findPlannedForDate(@Param("date") java.time.LocalDate date,
                                             @Param("statuses") Collection<com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus> statuses,
                                             @Param("commercial") String commercial);

    boolean existsByReference(String reference);

    boolean existsByAuthenticityCode(String authenticityCode);

    @Query("""
            SELECT DISTINCT d FROM TontineDelivery d
            LEFT JOIN FETCH d.items item
            LEFT JOIN FETCH item.articles
            JOIN FETCH d.tontineMember member
            JOIN FETCH member.client
            WHERE d.authenticityCode = :code
            """)
    Optional<TontineDelivery> findByAuthenticityCode(@Param("code") String code);

    default Page<TontineDelivery> findWithFilters(String commercial, LocalDateTime dateFrom, LocalDateTime dateTo,
            String search, Pageable pageable) {
        return findWithFilters(commercial, dateFrom, dateTo, null, null, search, pageable);
    }

    default Page<TontineDelivery> findWithFilters(String commercial, LocalDateTime dateFrom, LocalDateTime dateTo,
            java.time.LocalDate plannedFrom, java.time.LocalDate plannedTo, String search, Pageable pageable) {
        return findAll(getFilterCriteria(commercial, dateFrom, dateTo, plannedFrom, plannedTo, search), pageable);
    }

    default Page<TontineDelivery> elasticsearch(String keyword, String commercial, LocalDateTime dateFrom,
            LocalDateTime dateTo, Pageable pageable) {
        return elasticsearch(keyword, commercial, dateFrom, dateTo, null, null, pageable);
    }

    default Page<TontineDelivery> elasticsearch(String keyword, String commercial, LocalDateTime dateFrom,
            LocalDateTime dateTo, java.time.LocalDate plannedFrom, java.time.LocalDate plannedTo, Pageable pageable) {
        return findAll(getFilterCriteria(commercial, dateFrom, dateTo, plannedFrom, plannedTo, keyword), pageable);
    }

    default Specification<TontineDelivery> getFilterCriteria(String commercial, LocalDateTime dateFrom,
            LocalDateTime dateTo, String search) {
        return getFilterCriteria(commercial, dateFrom, dateTo, null, null, search);
    }

    /** Filtres de la liste ; {@code plannedFrom} / {@code plannedTo} bornent la date de livraison prévue (inclus). */
    default Specification<TontineDelivery> getFilterCriteria(String commercial, LocalDateTime dateFrom,
            LocalDateTime dateTo, java.time.LocalDate plannedFrom, java.time.LocalDate plannedTo, String search) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("orderStatus"),
                    com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus.OPEN));

            Join<Object, Object> memberJoin = root.join("tontineMember", JoinType.INNER);
            Join<Object, Object> clientJoin = memberJoin.join("client", JoinType.INNER);

            if (StringUtils.hasText(commercial) && !"all".equalsIgnoreCase(commercial)) {
                predicates.add(cb.equal(root.get("commercialUsername"), commercial));
            }

            if (dateFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("deliveryDate"), dateFrom));
            }
            if (dateTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("deliveryDate"), dateTo));
            }
            if (plannedFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<java.time.LocalDate>get("plannedDeliveryDate"), plannedFrom));
            }
            if (plannedTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<java.time.LocalDate>get("plannedDeliveryDate"), plannedTo));
            }

            if (StringUtils.hasText(search)) {
                final String searchKeyword = String.format("%%%s%%", search.toLowerCase());
                boolean isNumeric = StringUtils.hasText(search) && search.chars().allMatch(Character::isDigit);

                Predicate searchPredicate = cb.or(
                        cb.like(cb.lower(clientJoin.get("firstname")), searchKeyword),
                        cb.like(cb.lower(clientJoin.get("lastname")), searchKeyword),
                        cb.like(cb.lower(clientJoin.get("phone")), searchKeyword),
                        cb.like(cb.lower(clientJoin.get("code")), searchKeyword),
                        cb.like(cb.lower(clientJoin.get("address")), searchKeyword),
                        cb.like(cb.lower(clientJoin.get("quarter")), searchKeyword),
                        cb.like(cb.lower(root.get("reference")), searchKeyword),
                        cb.like(cb.lower(root.get("commercialUsername")), searchKeyword),
                        cb.like(cb.lower(memberJoin.get("deliveryStatus").as(String.class)), searchKeyword));

                if (isNumeric) {
                    try {
                        searchPredicate = cb.or(searchPredicate,
                                cb.equal(root.get("totalAmount"), Double.valueOf(search)));
                        searchPredicate = cb.or(searchPredicate,
                                cb.equal(root.get("remainingBalance"), Double.valueOf(search)));
                    } catch (NumberFormatException ignored) {
                        // ignore invalid numeric conversion
                    }
                }

                predicates.add(searchPredicate);
            }

            query.distinct(true);
            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
