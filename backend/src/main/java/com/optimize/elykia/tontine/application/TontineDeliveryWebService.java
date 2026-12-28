package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.tontine.web.dto.TontineDeliveryKpiDto;
import com.optimize.elykia.tontine.web.dto.TontineDeliveryListDto;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.shared.security.UserProfilConstant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class TontineDeliveryWebService {

    private final TontineDeliveryRepository deliveryRepository;
    private final UserService userService;

    @PersistenceContext
    private EntityManager entityManager;

    public Page<TontineDeliveryListDto> getDeliveriesForWeb(LocalDateTime dateFrom, LocalDateTime dateTo,
            String commercial, String search, Pageable pageable) {
        return getDeliveriesForWeb(dateFrom, dateTo, null, null, commercial, search, pageable);
    }

    public Page<TontineDeliveryListDto> getDeliveriesForWeb(LocalDateTime dateFrom, LocalDateTime dateTo,
            LocalDate plannedFrom, LocalDate plannedTo, String commercial, String search, Pageable pageable) {
        return getDeliveriesForWeb(dateFrom, dateTo, plannedFrom, plannedTo, false, commercial, search, pageable);
    }

    public Page<TontineDeliveryListDto> getDeliveriesForWeb(LocalDateTime dateFrom, LocalDateTime dateTo,
            LocalDate plannedFrom, LocalDate plannedTo, boolean plannedMissing, String commercial, String search, Pageable pageable) {
        log.info("Fetching Tontine Deliveries between {} and {} for commercial: {}, search: {}",
                dateFrom, dateTo, commercial != null ? commercial : "ALL", search);

        return deliveryRepository.findWithFilters(
                        resolveCommercialFilter(commercial),
                        dateFrom,
                        dateTo,
                        plannedFrom,
                        plannedTo,
                        plannedMissing,
                        normalizeSearch(search),
                        pageable)
                .map(this::mapToListDto);
    }

    public Page<TontineDeliveryListDto> elasticsearch(String keyword, LocalDateTime dateFrom, LocalDateTime dateTo,
            String commercial, Pageable pageable) {
        return elasticsearch(keyword, dateFrom, dateTo, null, null, commercial, pageable);
    }

    public Page<TontineDeliveryListDto> elasticsearch(String keyword, LocalDateTime dateFrom, LocalDateTime dateTo,
            LocalDate plannedFrom, LocalDate plannedTo, String commercial, Pageable pageable) {
        log.info("Elasticsearch Tontine Deliveries keyword: {}, commercial: {}", keyword, commercial);

        return deliveryRepository.elasticsearch(
                        normalizeSearch(keyword),
                        resolveCommercialFilter(commercial),
                        dateFrom,
                        dateTo,
                        plannedFrom,
                        plannedTo,
                        pageable)
                .map(this::mapToListDto);
    }

    public long countPending(LocalDateTime dateFrom, LocalDateTime dateTo, String commercial, String search) {
        return countPending(dateFrom, dateTo, null, null, commercial, search);
    }

    public long countPending(LocalDateTime dateFrom, LocalDateTime dateTo, LocalDate plannedFrom, LocalDate plannedTo,
            String commercial, String search) {
        return countByStatuses(
                java.util.List.of(TontineMemberDeliveryStatus.PENDING, TontineMemberDeliveryStatus.ORDER_AWAITING),
                buildFilterSpec(commercial, dateFrom, dateTo, plannedFrom, plannedTo, search));
    }

    public List<TontineDelivery> findPending(LocalDateTime dateFrom, LocalDateTime dateTo, String commercial,
            String search) {
        return findPending(dateFrom, dateTo, null, null, commercial, search);
    }

    public List<TontineDelivery> findPending(LocalDateTime dateFrom, LocalDateTime dateTo, LocalDate plannedFrom,
            LocalDate plannedTo, String commercial, String search) {
        Specification<TontineDelivery> spec = buildFilterSpec(commercial, dateFrom, dateTo, plannedFrom, plannedTo, search)
                .and((root, query, cb) -> root.get("tontineMember").get("deliveryStatus").in(
                        TontineMemberDeliveryStatus.PENDING, TontineMemberDeliveryStatus.ORDER_AWAITING));
        return deliveryRepository.findAll(spec);
    }

    public TontineDeliveryKpiDto getKpiSummary(LocalDateTime dateFrom, LocalDateTime dateTo, String commercial,
            String search) {
        return getKpiSummary(dateFrom, dateTo, null, null, commercial, search);
    }

    public TontineDeliveryKpiDto getKpiSummary(LocalDateTime dateFrom, LocalDateTime dateTo, LocalDate plannedFrom,
            LocalDate plannedTo, String commercial, String search) {
        log.info("Fetching Tontine Delivery KPIs between {} and {} for commercial: {}, search: {}",
                dateFrom, dateTo, commercial != null ? commercial : "ALL", search);

        Specification<TontineDelivery> baseSpec = buildFilterSpec(commercial, dateFrom, dateTo, plannedFrom, plannedTo, search);

        long totalCount = deliveryRepository.count(baseSpec);
        double totalAmount = sumField("totalAmount", baseSpec);
        double totalRemainingBalance = sumField("remainingBalance", baseSpec);
        long pendingCount = countByStatuses(
                java.util.List.of(TontineMemberDeliveryStatus.PENDING, TontineMemberDeliveryStatus.ORDER_AWAITING), baseSpec);
        long validatedCount = countByStatuses(
                java.util.List.of(TontineMemberDeliveryStatus.VALIDATED, TontineMemberDeliveryStatus.READY), baseSpec);
        long deliveredCount = countByStatus(TontineMemberDeliveryStatus.DELIVERED, baseSpec);

        return TontineDeliveryKpiDto.builder()
                .totalCount(totalCount)
                .totalAmount(totalAmount)
                .totalRemainingBalance(totalRemainingBalance)
                .pendingCount(pendingCount)
                .validatedCount(validatedCount)
                .deliveredCount(deliveredCount)
                .build();
    }

    private Specification<TontineDelivery> buildFilterSpec(String commercial, LocalDateTime dateFrom,
            LocalDateTime dateTo, LocalDate plannedFrom, LocalDate plannedTo, String search) {
        return deliveryRepository.getFilterCriteria(
                resolveCommercialFilter(commercial),
                dateFrom,
                dateTo,
                plannedFrom,
                plannedTo,
                normalizeSearch(search));
    }

    private long countByStatus(TontineMemberDeliveryStatus status, Specification<TontineDelivery> baseSpec) {
        Specification<TontineDelivery> spec = baseSpec.and((root, query, cb) ->
                cb.equal(root.get("tontineMember").get("deliveryStatus"), status));
        return deliveryRepository.count(spec);
    }

    private long countByStatuses(java.util.Collection<TontineMemberDeliveryStatus> statuses,
            Specification<TontineDelivery> baseSpec) {
        Specification<TontineDelivery> spec = baseSpec.and((root, query, cb) ->
                root.get("tontineMember").get("deliveryStatus").in(statuses));
        return deliveryRepository.count(spec);
    }

    private double sumField(String fieldName, Specification<TontineDelivery> spec) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Double> cq = cb.createQuery(Double.class);
        Root<TontineDelivery> root = cq.from(TontineDelivery.class);
        Predicate predicate = spec.toPredicate(root, cq, cb);
        if (predicate != null) {
            cq.where(predicate);
        }
        cq.select(cb.coalesce(cb.sum(root.get(fieldName)), 0.0));
        Double result = entityManager.createQuery(cq).getSingleResult();
        return result != null ? result : 0.0;
    }

    private String normalizeSearch(String search) {
        return StringUtils.hasText(search) ? search.trim() : null;
    }

    private String resolveCommercialFilter(String commercial) {
        User currentUser = userService.getCurrentUser();
        if (currentUser.is(UserProfilConstant.PROMOTER)) {
            return currentUser.getUsername();
        }
        return normalizeCommercial(commercial);
    }

    private String normalizeCommercial(String commercial) {
        if (!StringUtils.hasText(commercial) || "all".equalsIgnoreCase(commercial)) {
            return null;
        }
        return commercial.trim();
    }

    private TontineDeliveryListDto mapToListDto(TontineDelivery delivery) {
        return TontineDeliveryListDto.builder()
                .id(delivery.getId())
                .tontineMemberId(delivery.getTontineMember().getId())
                .clientId(delivery.getTontineMember().getClient().getId())
                .clientFirstname(delivery.getTontineMember().getClient().getFirstname())
                .clientLastname(delivery.getTontineMember().getClient().getLastname())
                .clientPhone(delivery.getTontineMember().getClient().getPhone())
                .reference(delivery.getReference())
                .authenticityCode(delivery.getAuthenticityCode())
                .deliveryDate(delivery.getDeliveryDate())
                .requestDate(delivery.getRequestDate())
                .plannedDeliveryDate(delivery.getPlannedDeliveryDate())
                .totalAmount(TontineMoney.toNullableDouble(delivery.getTotalAmount()))
                .remainingBalance(TontineMoney.toNullableDouble(delivery.getRemainingBalance()))
                .commercialUsername(delivery.getCommercialUsername())
                .deliveryStatus(delivery.getTontineMember().getDeliveryStatus())
                .itemCount(delivery.getItems() != null ? delivery.getItems().size() : 0)
                .build();
    }
}

