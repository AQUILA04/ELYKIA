package com.optimize.elykia.sale.application;

import com.optimize.elykia.sale.web.dto.ActiveStockRequestInfo;
import com.optimize.elykia.sale.web.dto.ArticleOrderSummaryDto;
import com.optimize.elykia.sale.web.dto.DashboardKpiDto;
import com.optimize.elykia.sale.web.dto.OrderDto;
import com.optimize.elykia.sale.web.dto.OrderItemDto;
import com.optimize.elykia.sale.web.dto.RestockNeededDto;
import com.optimize.elykia.sale.web.dto.UpdateOrderStatusDto;
import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.domain.OrderItem;
import com.optimize.common.securities.models.User;
import com.optimize.elykia.sale.domain.StockRequestOrderLink;
import com.optimize.elykia.notification.api.AppNotificationType;
import com.optimize.elykia.sale.domain.OrderSource;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.sale.infrastructure.persistence.OrderItemRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.sale.infrastructure.persistence.StockRequestOrderLinkRepository;
import com.optimize.elykia.sale.api.OrderCustomerNotificationPort;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.security.UserProfilConstant;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.optimize.elykia.sale.domain.Credit;

import com.optimize.elykia.sale.infrastructure.persistence.OrderStatusHistoryRepository;

@Service
@Transactional
public class OrderService extends GenericService<Order, Long> {

    public static final List<StockRequestStatus> ACTIVE_STOCK_REQUEST_STATUSES = List.of(
            StockRequestStatus.CREATED,
            StockRequestStatus.VALIDATED,
            StockRequestStatus.DELIVERED);

    private final OrderItemRepository orderItemRepository;
    private final ClientService clientService;
    private final ArticlesService articlesService;
    private final OrderStatusHistoryService historyService;
    private final UserService userService;
    private final CreditService creditService;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final AppNotificationFacade appNotificationService;
    private final OrderCustomerNotificationPort customerNotificationService;
    private final StockRequestOrderLinkRepository stockRequestOrderLinkRepository;
    private SaleSettings saleSettings;
    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;
    private com.optimize.elykia.commercialstock.api.CommercialStockFacade commercialStock;
    private com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade;
    private com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort;

    @org.springframework.beans.factory.annotation.Autowired
    public void setPortfolioAccessPort(com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort) {
        this.portfolioAccessPort = portfolioAccessPort;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCommercialStockRequestFacade(
            com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade) {
        this.commercialStockRequestFacade = commercialStockRequestFacade;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSaleSettings(SaleSettings saleSettings) {
        this.saleSettings = saleSettings;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCommercialStock(com.optimize.elykia.commercialstock.api.CommercialStockFacade commercialStock) {
        this.commercialStock = commercialStock;
    }

    private com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSecretaryVerificationGuard(
            com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard) {
        this.secretaryVerificationGuard = secretaryVerificationGuard;
    }

    protected OrderService(OrderRepository repository,
            OrderItemRepository orderItemRepository,
            ClientService clientService,
            ArticlesService articlesService,
            OrderStatusHistoryService historyService,
            UserService userService,
            CreditService creditService,
            OrderStatusHistoryRepository orderStatusHistoryRepository,
            org.springframework.context.ApplicationEventPublisher eventPublisher,
            AppNotificationFacade appNotificationService,
            OrderCustomerNotificationPort customerNotificationService,
            StockRequestOrderLinkRepository stockRequestOrderLinkRepository) {
        super(repository);
        this.orderItemRepository = orderItemRepository;
        this.clientService = clientService;
        this.articlesService = articlesService;
        this.historyService = historyService;
        this.userService = userService;
        this.creditService = creditService;
        this.orderStatusHistoryRepository = orderStatusHistoryRepository;
        this.eventPublisher = eventPublisher;
        this.appNotificationService = appNotificationService;
        this.customerNotificationService = customerNotificationService;
        this.stockRequestOrderLinkRepository = stockRequestOrderLinkRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Order getById(Long id) {
        Order order = super.getById(id);
        if (order != null) {
            Hibernate.initialize(order.getItems());
            enrichActiveStockRequest(List.of(order));
        }
        return order;
    }

    public DashboardKpiDto getOrderKpis() {
        return getOrderKpis(null);
    }

    public DashboardKpiDto getOrderKpis(OrderSource source) {
        DashboardKpiDto dto = new DashboardKpiDto();
        LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);
        LocalDateTime now = LocalDateTime.now();

        long pendingOrdersCount = source == null
                ? getRepository().countByStatus(OrderStatus.PENDING)
                : getRepository().countByStatusAndSource(OrderStatus.PENDING, source);
        dto.setPendingOrders(pendingOrdersCount);

        double potentialValue = source == null
                ? getRepository().sumTotalAmountByStatus(OrderStatus.PENDING)
                : getRepository().sumTotalAmountByStatusAndSource(OrderStatus.PENDING, source);
        dto.setPotentialValue(potentialValue);

        double acceptedPipelineValue = source == null
                ? getRepository().sumTotalAmountByStatus(OrderStatus.ACCEPTED)
                : getRepository().sumTotalAmountByStatusAndSource(OrderStatus.ACCEPTED, source);
        dto.setAcceptedPipelineValue(acceptedPipelineValue);

        long acceptedInPeriod;
        long deniedInPeriod;
        long cancelledInPeriod;
        double soldValueLast30Days;
        if (source == null) {
            acceptedInPeriod = orderStatusHistoryRepository
                    .countByNewStatusAndChangeTimestampBetween(OrderStatus.ACCEPTED, thirtyDaysAgo, now);
            deniedInPeriod = orderStatusHistoryRepository
                    .countByNewStatusAndChangeTimestampBetween(OrderStatus.DENIED, thirtyDaysAgo, now);
            cancelledInPeriod = orderStatusHistoryRepository
                    .countByNewStatusAndChangeTimestampBetween(OrderStatus.CANCEL, thirtyDaysAgo, now);
            soldValueLast30Days = orderStatusHistoryRepository
                    .sumTotalAmountForNewStatusBetween(OrderStatus.SOLD, thirtyDaysAgo, now);
        } else {
            acceptedInPeriod = orderStatusHistoryRepository
                    .countByNewStatusAndSourceAndChangeTimestampBetween(
                            OrderStatus.ACCEPTED, source, thirtyDaysAgo, now);
            deniedInPeriod = orderStatusHistoryRepository
                    .countByNewStatusAndSourceAndChangeTimestampBetween(
                            OrderStatus.DENIED, source, thirtyDaysAgo, now);
            cancelledInPeriod = orderStatusHistoryRepository
                    .countByNewStatusAndSourceAndChangeTimestampBetween(
                            OrderStatus.CANCEL, source, thirtyDaysAgo, now);
            soldValueLast30Days = orderStatusHistoryRepository
                    .sumTotalAmountForNewStatusAndSourceBetween(
                            OrderStatus.SOLD, source, thirtyDaysAgo, now);
        }
        long totalProcessed = acceptedInPeriod + deniedInPeriod + cancelledInPeriod;

        if (totalProcessed > 0) {
            dto.setAcceptanceRate(((double) acceptedInPeriod / totalProcessed) * 100);
            dto.setDenialRate((((double) deniedInPeriod + cancelledInPeriod) / totalProcessed) * 100);
        } else {
            dto.setAcceptanceRate(0);
            dto.setDenialRate(0);
        }

        if (pendingOrdersCount > 0) {
            dto.setAverageOrderValue(potentialValue / pendingOrdersCount);
        } else {
            dto.setAverageOrderValue(0);
        }

        dto.setSoldValueLast30Days(soldValueLast30Days);

        double potentialPurchaseValue = source == null
                ? getRepository().sumTotalPurchasePriceByStatus(OrderStatus.PENDING)
                : getRepository().sumTotalPurchasePriceByStatusAndSource(OrderStatus.PENDING, source);
        dto.setPotentialProfit(potentialValue - potentialPurchaseValue);

        return dto;
    }

    @Transactional
    public Credit soldOrder(Long orderId) throws Exception {
        return soldOrder(orderId, null);
    }

    /** Même transformation que sur le web ; {@code trace} porte ce que le téléphone a imprimé. */
    @Transactional
    public Credit soldOrder(Long orderId, OrderSaleTrace trace) throws Exception {
        Order order = super.getById(orderId);
        String username = userService.getCurrentUser().getUsername();

        OrderStatus before = order.getStatus();
        if (before != OrderStatus.ACCEPTED && before != OrderStatus.READY) {
            throw new CustomValidationException("Seules les commandes acceptées ou prêtes peuvent être livrées.");
        }
        if (secretaryVerificationGuard != null) {
            secretaryVerificationGuard.assertCanValidateOrSell(order.getClient());
        }
        Long newCreditId = trace == null
                ? creditService.transformOrderToCredit(order)
                : creditService.transformOrderToCredit(order, trace);
        releaseWarehouseReservation(order, username);

        order.setStatus(OrderStatus.SOLD);
        super.update(order);
        historyService.createHistory(order, before, OrderStatus.SOLD, username);
        clientService.updateOrderStatus(order.getClient().getId(), Boolean.FALSE);
        customerNotificationService.notifyOrderStatusChanged(order, OrderStatus.SOLD);
        return creditService.getById(newCreditId);
    }

    public List<Order> updateOrderStatus(UpdateOrderStatusDto dto) {
        User currentUser = userService.getCurrentUser();
        String username = currentUser.getUsername();
        List<Order> updatedOrders = new ArrayList<>();

        for (Long orderId : dto.getOrderIds()) {
            Order order = super.getById(orderId);
            assertOrderPortfolioAccess(currentUser, order);
            OrderStatus oldStatus = order.getStatus();
            OrderStatus newStatus = dto.getNewStatus();

            validateStatusTransition(oldStatus, newStatus);
            assertStatusChangeAllowed(currentUser, order, newStatus);
            if ((newStatus == OrderStatus.ACCEPTED || newStatus == OrderStatus.READY)
                    && secretaryVerificationGuard != null) {
                secretaryVerificationGuard.assertCanValidateOrSell(order.getClient());
            }
            applyStockRules(order, oldStatus, newStatus, username);

            order.setStatus(newStatus);
            Order updatedOrder = super.update(order);
            updatedOrders.add(updatedOrder);

            historyService.createHistory(updatedOrder, oldStatus, newStatus, username);
            if (newStatus == OrderStatus.ACCEPTED && saleSettings != null
                    && saleSettings.orderReservation() == SaleSettings.OrderReservation.COMMERCIAL
                    && commercialHasStock(updatedOrder)) {
                updatedOrder.setStatus(OrderStatus.READY);
                updatedOrder = super.update(updatedOrder);
                updatedOrders.set(updatedOrders.size() - 1, updatedOrder);
                historyService.createHistory(updatedOrder, OrderStatus.ACCEPTED, OrderStatus.READY, username);
            }

            if (oldStatus == OrderStatus.PENDING && newStatus != OrderStatus.PENDING) {
                appNotificationService.resolveByTypeAndEntityId(AppNotificationType.CUSTOMER_ORDER, orderId);
            }
            if (oldStatus != newStatus) {
                customerNotificationService.notifyOrderStatusChanged(updatedOrder, newStatus);
            }
        }

        return updatedOrders;
    }

    /**
     * Accepte toutes les commandes en attente qui correspondent aux filtres de la liste.
     * Un promoteur est limité à son portefeuille, comme sur la liste.
     */
    public int acceptPendingOrders(OrderSource source, String commercial, String search) {
        String collector = resolveListCollector(commercial);
        String searchTerm = StringUtils.hasText(search) ? search.trim() : "";
        List<Long> orderIds = getRepository().searchOrders(
                        List.of(OrderStatus.PENDING),
                        source,
                        collector,
                        searchTerm,
                        Pageable.unpaged())
                .getContent()
                .stream()
                .map(Order::getId)
                .distinct()
                .toList();
        if (orderIds.isEmpty()) {
            return 0;
        }
        UpdateOrderStatusDto dto = new UpdateOrderStatusDto();
        dto.setOrderIds(orderIds);
        dto.setNewStatus(OrderStatus.ACCEPTED);
        return updateOrderStatus(dto).size();
    }

    private String resolveListCollector(String commercial) {
        User currentUser = userService.getCurrentUser();
        if (CollectorAudienceSecurity.isPromoterOnly(currentUser)) {
            return currentUser.getUsername() == null ? "" : currentUser.getUsername().trim();
        }
        return StringUtils.hasText(commercial) ? commercial.trim() : "";
    }

    void validateStatusTransition(OrderStatus oldStatus, OrderStatus newStatus) {
        switch (oldStatus) {
            case PENDING:
                if (newStatus != OrderStatus.ACCEPTED && newStatus != OrderStatus.DENIED
                        && newStatus != OrderStatus.CANCEL) {
                    throw new CustomValidationException(
                            "Une commande en attente ne peut être qu'acceptée, refusée ou annulée.");
                }
                break;
            case ACCEPTED:
                if (newStatus != OrderStatus.SOLD && newStatus != OrderStatus.READY && newStatus != OrderStatus.CANCEL) {
                    throw new CustomValidationException(
                            "Une commande acceptée ne peut que passer à « prête », « vendue » ou « annulée ».");
                }
                break;
            case READY:
                if (newStatus != OrderStatus.SOLD && newStatus != OrderStatus.CANCEL) {
                    throw new CustomValidationException("Une commande prête ne peut qu'être vendue ou annulée.");
                }
                break;
            case DENIED:
            case CANCEL:
                if (newStatus != OrderStatus.PENDING) {
                    throw new CustomValidationException(
                            "Une commande refusée ou annulée ne peut que repasser en attente.");
                }
                break;
            default:
                throw new CustomValidationException("Transition de statut non autorisée depuis " + oldStatus);
        }
    }

    /**
     * Règles de stock d'une commande (paramètre {@code ORDER_STOCK_RESERVATION}).
     * <ul>
     *   <li>NONE : rien n'est réservé ; le commercial demande son stock ensuite.</li>
     *   <li>WAREHOUSE : l'acceptation réserve au magasin de l'agence ; la réservation est rendue à la vente,
     *       à l'annulation ou quand la demande de stock du commercial est créée depuis la commande.</li>
     *   <li>COMMERCIAL : l'acceptation passe directement la commande à « prête » si le commercial a le stock.</li>
     * </ul>
     * Le passage à « prête » exige que le stock vendable du commercial couvre la commande.
     */
    private void applyStockRules(Order order, OrderStatus oldStatus, OrderStatus newStatus, String username) {
        if (oldStatus == OrderStatus.PENDING && newStatus == OrderStatus.ACCEPTED && saleSettings != null
                && saleSettings.orderReservation() == SaleSettings.OrderReservation.WAREHOUSE) {
            reserveAtWarehouse(order, username);
        }
        if (newStatus == OrderStatus.READY) {
            assertCommercialHasStock(order);
        }
        if ((oldStatus == OrderStatus.ACCEPTED || oldStatus == OrderStatus.READY)
                && (newStatus == OrderStatus.CANCEL || newStatus == OrderStatus.DENIED)) {
            releaseWarehouseReservation(order, username);
        }
    }

    /** Vrai si le stock vendable du commercial (hors retours en attente) couvre toutes les lignes. */
    public boolean commercialHasStock(Order order) {
        if (commercialStock == null || order.getClient() == null || !StringUtils.hasText(order.getClient().getCollector())
                || order.getItems() == null) {
            return false;
        }
        String collector = order.getClient().getCollector().trim();
        return order.getItems().stream().allMatch(item -> item.getArticle() != null && item.getQuantity() != null
                && commercialStock.availableForSale(collector, item.getArticle().getId(),
                com.optimize.elykia.commercialstock.api.StockActivityType.CREDIT) >= item.getQuantity());
    }

    private void assertCommercialHasStock(Order order) {
        if (!commercialHasStock(order)) {
            throw new CustomValidationException(
                    "Le stock du commercial ne couvre pas cette commande : demandez le stock puis marquez-la prête.");
        }
    }

    private void reserveAtWarehouse(Order order, String username) {
        if (warehouseStockPort == null || order.getItems() == null) {
            return;
        }
        String beneficiary = order.getClient() != null ? order.getClient().getFullName() : null;
        for (com.optimize.elykia.sale.domain.OrderItem item : order.getItems()) {
            if (item.getArticle() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                continue;
            }
            warehouseStockPort.reserveStock(order.getAgencyId(), item.getArticle().getId(),
                    com.optimize.elykia.inventory.domain.WarehouseReservationType.CUSTOMER_ORDER,
                    order.getId(), "CMD-" + order.getId(), beneficiary, item.getQuantity(), false, username);
        }
    }

    /** Rend au disponible ce que la commande réservait au magasin (sans effet si rien n'est réservé). */
    public void releaseWarehouseReservation(Order order, String username) {
        if (warehouseStockPort == null || order == null || order.getId() == null) {
            return;
        }
        warehouseStockPort.releaseReservationsForReference(
                com.optimize.elykia.inventory.domain.WarehouseReservationType.CUSTOMER_ORDER, order.getId(), username);
    }

    public Page<ArticleOrderSummaryDto> getAcceptedArticleSummary(String commercialUsername, Pageable pageable) {
        if (StringUtils.hasText(commercialUsername)) {
            return orderItemRepository.findAggregatedByArticleAndStatusAndCommercial(OrderStatus.ACCEPTED,
                    commercialUsername, pageable);
        } else {
            return orderItemRepository.findAggregatedByArticleAndStatus(OrderStatus.ACCEPTED, pageable);
        }
    }

    /**
     * Articles dont les commandes acceptées dépassent le stock magasin, lu sur les positions.
     * Ce que ces commandes ont déjà réservé leur reste compté : une réservation n'est pas un manque.
     */
    @Transactional(readOnly = true)
    public List<RestockNeededDto> getRestockNeededReportData() {
        if (warehouseStockPort == null) {
            throw new CustomValidationException("Le stock magasin est indisponible : réassort impossible à calculer.");
        }
        Long agencyId = AgencyContext.getCurrentAgencyId();
        Map<Long, Articles> articles = new java.util.LinkedHashMap<>();
        Map<Long, Long> ordered = new java.util.HashMap<>();
        Map<Long, Long> reservedForThem = new java.util.HashMap<>();
        Set<String> countedReservations = new HashSet<>();
        for (OrderItem line : orderItemRepository.findLinesByOrderStatus(OrderStatus.ACCEPTED)) {
            Order order = line.getOrder();
            if (line.getArticle() == null || line.getQuantity() == null
                    || (agencyId != null && order.getAgencyId() != null && !agencyId.equals(order.getAgencyId()))) {
                continue;
            }
            Long articleId = line.getArticle().getId();
            articles.putIfAbsent(articleId, line.getArticle());
            ordered.merge(articleId, line.getQuantity().longValue(), Long::sum);
            if (countedReservations.add(order.getId() + ":" + articleId)) {
                reservedForThem.merge(articleId, (long) warehouseStockPort.getOpenReservedQuantity(
                        com.optimize.elykia.inventory.domain.WarehouseReservationType.CUSTOMER_ORDER,
                        order.getId(), articleId), Long::sum);
            }
        }
        List<RestockNeededDto> shortages = new ArrayList<>();
        articles.forEach((articleId, article) -> {
            long available = (agencyId != null
                    ? warehouseStockPort.getAvailableQuantity(agencyId, articleId)
                    : warehouseStockPort.getTotalAvailableAcrossAgencies(articleId))
                    + reservedForThem.getOrDefault(articleId, 0L);
            long demand = ordered.get(articleId);
            if (demand > available) {
                shortages.add(new RestockNeededDto(article, demand, Math.toIntExact(available), demand - available));
            }
        });
        return shortages;
    }

    @Transactional(readOnly = true)
    public Page<Order> getAllOrders(OrderStatus status, Pageable pageable) {
        return getAllOrders(status, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Order> getAllOrders(OrderStatus status, OrderSource source, Pageable pageable) {
        return getAllOrders(status, null, source, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Order> getAllOrders(
            OrderStatus status,
            List<OrderStatus> statuses,
            OrderSource source,
            String commercial,
            String search,
            Pageable pageable) {
        List<OrderStatus> effectiveStatuses = resolveStatuses(status, statuses);
        // Chaîne vide, pas null : un paramètre String null est lié en bytea et Postgres refuse upper().
        String collector = resolveListCollector(commercial);
        String searchTerm = StringUtils.hasText(search) ? search.trim() : "";

        Page<Order> ordersPage = getRepository().searchOrders(
                effectiveStatuses, source, collector, searchTerm, pageable);
        ordersPage.getContent().forEach(order -> Hibernate.initialize(order.getItems()));
        enrichActiveStockRequest(ordersPage.getContent());
        return ordersPage;
    }

    private List<OrderStatus> resolveStatuses(OrderStatus status, List<OrderStatus> statuses) {
        if (statuses != null && !statuses.isEmpty()) {
            return statuses.stream().distinct().toList();
        }
        if (status != null) {
            return List.of(status);
        }
        return List.of(OrderStatus.PENDING);
    }

    @Override
    public boolean deleteSoft(Long id) throws ApplicationException {
        assertCanDeleteOrder(userService.getCurrentUser());
        return super.deleteSoft(id);
    }

    void assertStatusChangeAllowed(User user, Order order, OrderStatus newStatus) {
        if (newStatus == OrderStatus.DENIED) {
            assertCanDeny(user);
        }
        if (newStatus == OrderStatus.CANCEL) {
            assertCanCancel(user, order);
        }
    }

    private void assertCanDeny(User user) {
        boolean allowed = user != null && (
                user.is(UserProfilConstant.GESTIONNAIRE)
                        || user.is(UserProfilConstant.ADMIN)
                        || user.is(UserProfilConstant.SU));
        if (!allowed) {
            throw new CustomValidationException(
                    "Seuls le gestionnaire et l'administrateur peuvent refuser une commande.");
        }
    }

    private void assertCanCancel(User user, Order order) {
        String username = user != null ? user.getUsername() : null;
        if (!sameUser(username, order.getCreatedBy()) && !sameUser(username, orderCollector(order))) {
            throw new CustomValidationException(
                    "Seul le commercial qui a créé la commande, ou celui pour qui elle a été créée, peut l'annuler.");
        }
    }

    private void assertCanDeleteOrder(User user) {
        if (!hasPermission(user, UserPermissionConstant.DEL_ORDER)) {
            throw new CustomValidationException("Vous n'êtes pas autorisé à supprimer une commande.");
        }
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream().anyMatch(item -> permission.equals(item.getName()));
    }

    private static boolean sameUser(String username, String other) {
        return StringUtils.hasText(username) && StringUtils.hasText(other) && username.equalsIgnoreCase(other.trim());
    }

    private static String orderCollector(Order order) {
        Client client = order.getClient();
        return client != null ? client.getCollector() : null;
    }

    public Order createOrder(OrderDto dto) {
        return createOrder(dto, OrderSource.STAFF);
    }

    public Order createOrder(OrderDto dto, OrderSource source) {
        Client client = clientService.getById(dto.getClientId());
        boolean allowPendingCustomerSpace = source == OrderSource.CUSTOMER_SPACE
                && client.isActivationPending()
                && secretaryVerificationGuard != null
                && secretaryVerificationGuard.isVerificationRequired()
                && secretaryVerificationGuard.isOrderAllowedBeforeVerification()
                && !client.isSecretaryVerificationRejected();
        if (!allowPendingCustomerSpace) {
            client.requireActiveForNewOperation();
        }
        if (secretaryVerificationGuard != null) {
            secretaryVerificationGuard.assertCanCreateOrder(client);
        }
        if (source != OrderSource.CUSTOMER_SPACE) {
            com.optimize.elykia.client.api.CommercialWriteAccess.assertPromoterMayOperate(
                    userService.getCurrentUser(),
                    client.getId(),
                    com.optimize.elykia.client.api.PortfolioActivityType.CREDIT,
                    portfolioAccessPort);
        }

        Order order = new Order();
        order.setClient(client);
        order.setOrderDate(LocalDateTime.now());
        order.setStatus(OrderStatus.PENDING);
        order.setSource(source != null ? source : OrderSource.STAFF);
        order.setCreditPurpose(dto.getCreditPurpose() != null ? dto.getCreditPurpose() : com.optimize.elykia.sale.domain.CreditPurpose.PERSONAL);

        Set<OrderItem> items = new HashSet<>();
        double totalAmount = 0.0;
        double totalPurchasePrice = 0.0;

        for (OrderItemDto itemDto : dto.getItems()) {
            Articles article = articlesService.getById(itemDto.getArticleId());
            OrderItem item = new OrderItem();
            item.setArticle(article);
            item.setQuantity(itemDto.getQuantity());
            item.setUnitPrice(article.getCreditSalePrice());
            item.setSubstitutedFromArticleId(itemDto.getSubstitutedFromArticleId());
            item.setOrder(order);
            items.add(item);
            totalAmount += item.getUnitPrice() * item.getQuantity();
            totalPurchasePrice += article.getPurchasePrice() * item.getQuantity();
        }

        order.setItems(items);
        order.setTotalAmount(totalAmount);
        order.setTotalPurchasePrice(totalPurchasePrice);

        Order savedOrder = super.create(order);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new com.optimize.elykia.sale.event.OrderCreatedEvent(
                    this,
                    savedOrder.getTotalAmount(),
                    client.getCollector(),
                    savedOrder.getId()));
        }

        if (savedOrder.getSource() == OrderSource.CUSTOMER_SPACE) {
            appNotificationService.createCustomerOrder(new com.optimize.elykia.notification.api.CustomerOrderNotificationCommand(
                    savedOrder.getId(),
                    savedOrder.getOrderDate() != null ? savedOrder.getOrderDate().toLocalDate() : null,
                    savedOrder.getTotalAmount(),
                    client.getId(),
                    client.getFullName(),
                    client.getCollector(),
                    client.getTontineCollector()));
        }
        clientService.updateOrderStatus(client.getId(), Boolean.TRUE);

        return savedOrder;
    }

    void assertOrderPortfolioAccess(User user, Order order) {
        if (!CollectorAudienceSecurity.isPromoterOnly(user)) {
            return;
        }
        Client client = order.getClient();
        String collector = client != null ? client.getCollector() : null;
        if (!CollectorAudienceSecurity.matchesCreditCollector(user, collector)) {
            throw new CustomValidationException("Accès non autorisé à cette commande.");
        }
    }

    public Order updatePendingOrder(Long orderId, OrderDto dto) {
        Order order = getById(orderId);

        if (order.getStatus() != OrderStatus.PENDING) {
            throw new CustomValidationException("Seules les commandes en attente peuvent être modifiées.");
        }

        order.getItems().clear();

        Set<OrderItem> items = new HashSet<>();
        double totalAmount = 0.0;
        double totalPurchasePrice = 0.0;

        for (OrderItemDto itemDto : dto.getItems()) {
            Articles article = articlesService.getById(itemDto.getArticleId());
            OrderItem item = new OrderItem();
            item.setArticle(article);
            item.setQuantity(itemDto.getQuantity());
            item.setUnitPrice(article.getCreditSalePrice());
            item.setOrder(order);
            items.add(item);
            totalAmount += item.getUnitPrice() * item.getQuantity();
            totalPurchasePrice += article.getPurchasePrice() * item.getQuantity();
        }

        order.setItems(items);
        order.setTotalAmount(totalAmount);
        order.setTotalPurchasePrice(totalPurchasePrice);

        return super.update(order);
    }

    private void enrichActiveStockRequest(List<Order> orders) {
        if (orders == null || orders.isEmpty() || stockRequestOrderLinkRepository == null) {
            return;
        }
        List<Long> orderIds = orders.stream().map(Order::getId).filter(id -> id != null).toList();
        if (orderIds.isEmpty()) {
            return;
        }
        List<StockRequestOrderLink> links = stockRequestOrderLinkRepository
                .findActiveByOrderIds(orderIds, ACTIVE_STOCK_REQUEST_STATUSES);
        Map<Long, StockRequestOrderLink> byOrderId = links.stream()
                .collect(Collectors.toMap(
                        link -> link.getOrder().getId(),
                        link -> link,
                        (first, second) -> first));
        for (Order order : orders) {
            StockRequestOrderLink link = byOrderId.get(order.getId());
            if (link != null && link.getStockRequest() != null) {
                order.setActiveStockRequest(ActiveStockRequestInfo.builder()
                        .id(link.getStockRequest().getId())
                        .reference(link.getStockRequest().getReference())
                        .status(link.getStockRequest().getStatus())
                        .build());
            } else if (link != null && link.getCommercialStockRequestId() != null && commercialStockRequestFacade != null) {
                var view = commercialStockRequestFacade.getRequestById(link.getCommercialStockRequestId());
                if (view.status() == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.CREATED
                        || view.status() == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.VALIDATED
                        || view.status() == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.PREPARED
                        || view.status() == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.DELIVERED) {
                    order.setActiveStockRequest(ActiveStockRequestInfo.builder()
                            .id(view.id())
                            .reference(view.reference())
                            .status(mapUnifiedStatus(view.status()))
                            .build());
                }
            }
        }
    }

    private static StockRequestStatus mapUnifiedStatus(
            com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus status) {
        if (status == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.DELIVERED) {
            return StockRequestStatus.DELIVERED;
        }
        if (status == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.CREATED) {
            return StockRequestStatus.CREATED;
        }
        return StockRequestStatus.VALIDATED;
    }

    @Override
    public OrderRepository getRepository() {
        return (OrderRepository) repository;
    }
}
