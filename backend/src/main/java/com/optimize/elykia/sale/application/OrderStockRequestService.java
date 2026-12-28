package com.optimize.elykia.sale.application;

import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.sale.web.dto.PendingOrderStockPreviewDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.domain.OrderItem;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.sale.domain.StockRequestOrderLink;
import com.optimize.elykia.sale.domain.OrderSource;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.sale.infrastructure.persistence.StockRequestOrderLinkRepository;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderStockRequestService {

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final CommercialStockRequestFacade commercialStockRequestFacade;
    private final StockRequestOrderLinkRepository linkRepository;
    private final UserService userService;

    public List<CommercialStockRequestFacade.CommercialStockRequestView> createFromOrders(List<Long> orderIds, boolean forNextMonth) {
        if (orderIds == null || orderIds.isEmpty()) {
            throw new CustomValidationException("Au moins une commande est requise.");
        }
        List<Long> distinctIds = orderIds.stream().distinct().toList();
        User currentUser = userService.getCurrentUser();
        assertCanRequestStock(currentUser);

        List<Order> orders = new ArrayList<>();
        for (Long orderId : distinctIds) {
            Order order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new CustomValidationException("Commande introuvable: " + orderId));
            Hibernate.initialize(order.getItems());
            orderService.assertOrderPortfolioAccess(currentUser, order);
            validateEligible(order);
            orders.add(order);
        }

        Map<String, List<Order>> byCollector = orders.stream()
                .collect(Collectors.groupingBy(
                        order -> order.getClient().getCollector().trim(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        List<CommercialStockRequestFacade.CommercialStockRequestView> created = new ArrayList<>();
        for (Map.Entry<String, List<Order>> entry : byCollector.entrySet()) {
            created.add(createForCollector(entry.getKey(), entry.getValue(), forNextMonth));
        }
        // La demande de stock réserve à son tour au magasin : la réservation de la commande est rendue.
        orders.forEach(order -> orderService.releaseWarehouseReservation(order, currentUser.getUsername()));
        return created;
    }

    public PendingOrderStockPreviewDto previewPending(OrderSource source) {
        List<PendingOrderStockPreviewDto.Group> groups = toPreviewGroups(loadEligiblePending(source));
        int orderCount = groups.stream().mapToInt(group -> group.getOrderIds().size()).sum();
        return PendingOrderStockPreviewDto.builder()
                .orderCount(orderCount)
                .groups(groups)
                .build();
    }

    public List<CommercialStockRequestFacade.CommercialStockRequestView> createFromPending(OrderSource source, boolean forNextMonth) {
        List<Order> orders = loadEligiblePending(source).stream()
                .filter(order -> order.getItems() != null && !order.getItems().isEmpty())
                .toList();
        if (orders.isEmpty()) {
            throw new CustomValidationException(
                    "Aucune commande en attente éligible pour une demande de stock.");
        }

        Map<String, List<Order>> byCollector = orders.stream()
                .collect(Collectors.groupingBy(
                        order -> order.getClient().getCollector().trim(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        List<CommercialStockRequestFacade.CommercialStockRequestView> created = new ArrayList<>();
        for (Map.Entry<String, List<Order>> entry : byCollector.entrySet()) {
            created.add(createForCollector(entry.getKey(), entry.getValue(), forNextMonth));
        }
        return created;
    }

    private List<Order> loadEligiblePending(OrderSource source) {
        User currentUser = userService.getCurrentUser();
        assertCanRequestStock(currentUser);
        String collector = "";
        if (CollectorAudienceSecurity.isPromoterOnly(currentUser)) {
            collector = currentUser.getUsername() == null ? "" : currentUser.getUsername().trim();
            if (!StringUtils.hasText(collector)) {
                throw new CustomValidationException("Commercial introuvable.");
            }
        }
        List<Order> found = orderRepository.findEligiblePendingForStockRequest(
                OrderStatus.PENDING,
                source,
                collector,
                OrderService.ACTIVE_STOCK_REQUEST_STATUSES);
        Map<Long, Order> unique = new LinkedHashMap<>();
        for (Order order : found) {
            if (order.getId() == null || order.getClient() == null
                    || !StringUtils.hasText(order.getClient().getCollector())) {
                continue;
            }
            if (StringUtils.hasText(collector)
                    && !collector.equalsIgnoreCase(order.getClient().getCollector().trim())) {
                continue;
            }
            if (order.getItems() != null) {
                Hibernate.initialize(order.getItems());
            }
            if (hasActiveUnifiedRequest(order.getId())) {
                continue;
            }
            unique.putIfAbsent(order.getId(), order);
        }
        return new ArrayList<>(unique.values());
    }

    private List<PendingOrderStockPreviewDto.Group> toPreviewGroups(List<Order> orders) {
        Map<String, List<Order>> byCollector = orders.stream()
                .filter(order -> order.getItems() != null && !order.getItems().isEmpty())
                .collect(Collectors.groupingBy(
                        order -> order.getClient().getCollector().trim(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        List<PendingOrderStockPreviewDto.Group> groups = new ArrayList<>();
        for (Map.Entry<String, List<Order>> entry : byCollector.entrySet()) {
            Map<String, Integer> quantities = new LinkedHashMap<>();
            List<Long> orderIds = new ArrayList<>();
            for (Order order : entry.getValue()) {
                orderIds.add(order.getId());
                for (OrderItem item : order.getItems()) {
                    Articles article = item.getArticle();
                    String name = article != null && StringUtils.hasText(article.getName())
                            ? article.getName().trim()
                            : "Article";
                    int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
                    quantities.merge(name, quantity, Integer::sum);
                }
            }
            orderIds.sort(Comparator.naturalOrder());
            List<PendingOrderStockPreviewDto.ArticleLine> articles = quantities.entrySet().stream()
                    .map(article -> PendingOrderStockPreviewDto.ArticleLine.builder()
                            .name(article.getKey())
                            .quantity(article.getValue())
                            .build())
                    .toList();
            groups.add(PendingOrderStockPreviewDto.Group.builder()
                    .collector(entry.getKey())
                    .orderIds(orderIds)
                    .articles(articles)
                    .build());
        }
        groups.sort(Comparator.comparing(PendingOrderStockPreviewDto.Group::getCollector, String.CASE_INSENSITIVE_ORDER));
        return groups;
    }

    private CommercialStockRequestFacade.CommercialStockRequestView createForCollector(
            String collector, List<Order> orders, boolean forNextMonth) {
        Map<Long, AggregatedItem> aggregated = new LinkedHashMap<>();
        for (Order order : orders) {
            if (order.getItems() == null) {
                continue;
            }
            for (OrderItem item : order.getItems()) {
                Articles article = item.getArticle();
                AggregatedItem agg = aggregated.computeIfAbsent(article.getId(), id -> new AggregatedItem(article));
                agg.quantity += item.getQuantity();
            }
        }
        if (aggregated.isEmpty()) {
            throw new CustomValidationException(
                    "Aucune ligne d'article à inclure dans la demande de stock pour " + collector + ".");
        }

        String note = "Commandes " + orders.stream()
                .map(o -> "CMD-" + o.getId())
                .collect(Collectors.joining(", "));
        if (forNextMonth) {
            note = note + " (mois suivant)";
        }

        List<CommercialStockRequestFacade.RequestLineInput> lines = aggregated.values().stream()
                .map(agg -> new CommercialStockRequestFacade.RequestLineInput(
                        agg.article.getId(), agg.quantity, agg.article.getCreditSalePrice(), agg.article.getPurchasePrice()))
                .toList();
        CommercialStockRequestFacade.CommercialStockRequestView saved = commercialStockRequestFacade.createRequest(
                new CommercialStockRequestFacade.CreateRequestCommand(
                        null, collector, StockActivityType.CREDIT, null,
                        note.length() > 500 ? note.substring(0, 497) + "..." : note,
                        null, null, lines));
        for (Order order : orders) {
            StockRequestOrderLink link = new StockRequestOrderLink();
            link.setCommercialStockRequestId(saved.id());
            link.setOrder(order);
            linkRepository.save(link);
        }
        return saved;
    }

    private void assertCanRequestStock(User user) {
        boolean allowed = user != null && user.getPermissions() != null && user.getPermissions().stream()
                .anyMatch(permission -> UserPermissionConstant.ORDER_STOCK_REQUEST.equals(permission.getName()));
        if (!allowed) {
            throw new CustomValidationException(
                    "Vous n'êtes pas autorisé à créer une demande de stock depuis une commande.");
        }
    }

    private void validateEligible(Order order) {
        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.ACCEPTED) {
            throw new CustomValidationException(
                    "Seules les commandes en attente ou validées peuvent générer une demande de stock (CMD-"
                            + order.getId() + ").");
        }
        Client client = order.getClient();
        if (client == null || !StringUtils.hasText(client.getCollector())) {
            throw new CustomValidationException(
                    "La commande CMD-" + order.getId() + " n'a pas de commercial associé.");
        }
        if (linkRepository.existsActiveForOrder(order.getId(), OrderService.ACTIVE_STOCK_REQUEST_STATUSES)
                || hasActiveUnifiedRequest(order.getId())) {
            throw new CustomValidationException(
                    "La commande CMD-" + order.getId()
                            + " est déjà liée à une demande de stock active.");
        }
    }

    private boolean hasActiveUnifiedRequest(Long orderId) {
        if (!linkRepository.existsUnifiedLinkForOrder(orderId)) {
            return false;
        }
        return linkRepository.findUnifiedRequestIdsByOrderId(orderId).stream()
                .map(commercialStockRequestFacade::getRequestById)
                .anyMatch(view -> view.status() == CommercialStockRequestStatus.CREATED
                        || view.status() == CommercialStockRequestStatus.VALIDATED
                        || view.status() == CommercialStockRequestStatus.PREPARED);
    }

    private static final class AggregatedItem {
        private final Articles article;
        private int quantity;

        private AggregatedItem(Articles article) {
            this.article = article;
        }
    }
}
