package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.finance.domain.CashRegisterPayment;
import com.optimize.elykia.finance.infrastructure.persistence.CashRegisterPaymentRepository;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.SaleDashboardView;
import com.optimize.elykia.sale.web.dto.SaleListItemView;
import com.optimize.elykia.sale.web.dto.SaleListSummaryView;
import com.optimize.elykia.sale.web.dto.SaleSheetView;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class SaleV2QueryService {

    private static final SortWhitelist SORTS = SortWhitelist.of("beginDate", "id", "totalAmount", "reference", "status");

    private final CreditRepository creditRepository;
    private final CashRegisterPaymentRepository paymentRepository;
    private final EntityManager entityManager;

    public SaleV2QueryService(CreditRepository creditRepository,
                              CashRegisterPaymentRepository paymentRepository,
                              EntityManager entityManager) {
        this.creditRepository = creditRepository;
        this.paymentRepository = paymentRepository;
        this.entityManager = entityManager;
    }

    public PageResponse<SaleListItemView> list(OperationType type, CreditStatus status, String commercial,
                                                LocalDate from, LocalDate to, Pageable pageable) {
        Pageable requested;
        if (pageable == null || pageable.isUnpaged()) {
            requested = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "beginDate"));
        } else if (pageable.getSort().isUnsorted()) {
            int size = pageable.getPageSize() <= 0 ? 20 : pageable.getPageSize();
            requested = PageRequest.of(pageable.getPageNumber(), size, Sort.by(Sort.Direction.DESC, "beginDate"));
        } else {
            requested = pageable;
        }
        Page<Credit> page = creditRepository.findAll(filter(type, status, commercial, from, to), SORTS.apply(requested));
        return PageResponse.of(page.map(this::toItem));
    }

    public SaleListSummaryView summary(OperationType type, CreditStatus status, String commercial,
                                       LocalDate from, LocalDate to) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> query = cb.createQuery(Object[].class);
        Root<Credit> root = query.from(Credit.class);
        query.multiselect(
                cb.count(root),
                cb.coalesce(cb.sum(root.get("totalAmount")), 0.0),
                cb.coalesce(cb.sum(root.get("totalAmountRemaining")), 0.0));
        query.where(filter(type, status, commercial, from, to).toPredicate(root, query, cb));
        Object[] row = entityManager.createQuery(query).getSingleResult();
        long count = row[0] instanceof Number number ? number.longValue() : 0L;
        double total = row[1] instanceof Number number ? number.doubleValue() : 0.0;
        double remaining = row[2] instanceof Number number ? number.doubleValue() : 0.0;
        return new SaleListSummaryView(count, total, remaining);
    }

    public SaleSheetView sheet(Long id) {
        Credit credit = creditRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId != null && credit.getAgencyId() != null && !agencyId.equals(credit.getAgencyId())) {
            throw new ResourceNotFoundException("resource.not.found");
        }
        List<SaleSheetView.Line> lines = new ArrayList<>();
        if (credit.getArticles() != null) {
            for (CreditArticles row : credit.getArticles()) {
                String name = row.getArticles() != null ? row.getArticles().getCommercialName() : "Article";
                double unit = row.getUnitPrice() != null ? row.getUnitPrice() : 0.0;
                int qty = row.getQuantity() != null ? row.getQuantity() : 0;
                Long articleId = row.getArticles() != null ? row.getArticles().getId() : null;
                lines.add(new SaleSheetView.Line(articleId, name, qty, unit, unit * qty));
            }
        }
        List<SaleSheetView.Payment> payments = paymentRepository.findBySaleIdOrderByIdAsc(id).stream()
                .map(this::toPayment)
                .toList();
        String clientName = StringUtils.hasText(credit.getCounterCustomerName())
                ? credit.getCounterCustomerName()
                : (credit.getClient() != null ? credit.getClient().getFullName() : null);
        return new SaleSheetView(
                credit.getId(),
                credit.getReference(),
                credit.getType() != null ? credit.getType().name() : null,
                credit.getSaleChannel() != null ? credit.getSaleChannel().name() : null,
                credit.getStatus() != null ? credit.getStatus().name() : null,
                clientName,
                credit.getCommercialUsername(),
                credit.getBeginDate(),
                credit.getTotalAmount() != null ? credit.getTotalAmount() : 0.0,
                credit.getTotalAmountPaid() != null ? credit.getTotalAmountPaid() : 0.0,
                credit.getTotalAmountRemaining() != null ? credit.getTotalAmountRemaining() : 0.0,
                credit.getDiscountAmount() != null ? credit.getDiscountAmount() : 0.0,
                credit.getAuthenticityCode(),
                credit.awaitingWarehouseDelivery(),
                lines,
                payments);
    }

    public SaleDashboardView dashboard(LocalDate from, LocalDate to) {
        LocalDate start = from != null ? from : LocalDate.now().withDayOfMonth(1);
        LocalDate end = to != null ? to : LocalDate.now();
        Long agencyId = AgencyContext.getCurrentAgencyId();
        List<SaleDashboardView.Bucket> buckets = new ArrayList<>();
        for (Object[] row : creditRepository.summarizeSalesByType(start, end, agencyId)) {
            String type = row[0] != null ? row[0].toString() : "INCONNU";
            long count = row[1] instanceof Number number ? number.longValue() : 0L;
            double amount = row[2] instanceof Number number ? number.doubleValue() : 0.0;
            buckets.add(new SaleDashboardView.Bucket(type, count, amount));
        }
        return new SaleDashboardView(start, end, buckets, creditRepository.countAwaitingWarehouseDelivery(agencyId));
    }

    private SaleSheetView.Payment toPayment(CashRegisterPayment payment) {
        return new SaleSheetView.Payment(
                payment.getMode() != null ? payment.getMode().name() : null,
                payment.getAmount() != null ? payment.getAmount() : 0.0,
                payment.getExternalReference());
    }

    private SaleListItemView toItem(Credit credit) {
        String clientName = StringUtils.hasText(credit.getCounterCustomerName())
                ? credit.getCounterCustomerName()
                : (credit.getClient() != null ? credit.getClient().getFullName() : null);
        return new SaleListItemView(
                credit.getId(),
                credit.getReference(),
                credit.getType() != null ? credit.getType().name() : null,
                credit.getSaleChannel() != null ? credit.getSaleChannel().name() : null,
                credit.getStatus() != null ? credit.getStatus().name() : null,
                clientName,
                credit.getCommercialUsername(),
                credit.getBeginDate(),
                credit.getTotalAmount() != null ? credit.getTotalAmount() : 0.0,
                credit.getTotalAmountRemaining() != null ? credit.getTotalAmountRemaining() : 0.0,
                credit.awaitingWarehouseDelivery());
    }

    private Specification<Credit> filter(OperationType type, CreditStatus status, String commercial,
                                         LocalDate from, LocalDate to) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (agencyId != null) {
                predicates.add(cb.equal(root.get("agencyId"), agencyId));
            }
            // Les ventes tontine restent au module Tontine ; le chiffre d'affaires tous canaux est au tableau de bord.
            predicates.add(cb.or(cb.isNull(root.get("type")), cb.notEqual(root.get("type"), OperationType.TONTINE)));
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (StringUtils.hasText(commercial)) {
                predicates.add(cb.equal(root.get("commercialUsername"), commercial));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("beginDate"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("beginDate"), to));
            }
            if (predicates.isEmpty()) {
                return cb.conjunction();
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
}
