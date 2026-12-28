package com.optimize.elykia.tontine.application.gap;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.tontine.web.dto.gap.TontineOpenRequestDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineStockGapCreatedDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineStockGapDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineStockGapLineDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineStockGapMembersDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineWarehouseGapDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineWarehouseGapLineDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.tontine.domain.StockTontineRequest;
import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.inventory.domain.SalePackMode;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import java.time.Clock;
import com.optimize.elykia.tontine.application.gap.TontineStockGapCalculator.Allocation;
import com.optimize.elykia.tontine.application.gap.TontineStockGapCalculator.Contribution;
import com.optimize.elykia.tontine.application.gap.TontineStockGapCalculator.Line;
import com.optimize.elykia.tontine.application.gap.TontineStockGapCalculator.OrderArticleLine;
import com.optimize.elykia.tontine.application.gap.TontineStockGapCalculator.ShortOrder;
import com.optimize.elykia.tontine.application.gap.TontineStockGapCalculator.Report;
import com.optimize.elykia.tontine.application.gap.TontineStockGapQuery.Agg;
import com.optimize.elykia.tontine.application.gap.TontineStockGapQuery.ArticleQty;
import com.optimize.elykia.tontine.application.gap.TontineStockGapQuery.StatusQty;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices.Draft;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices.SourceDraft;
import com.optimize.elykia.shared.security.UserProfilConstant;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TontineStockGapService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TontineStockGapQuery query;
    private final Clock clock;
    private final UserService userService;
    private final CommercialStockRequestFacade commercialStockRequestFacade;
    private final ArticlesRepository articlesRepository;
    private final StockTontineRequestDeliveryLinkRepository linkRepository;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public TontineStockGapDto gap(LocalDate date, boolean unplanned, String commercial, String statuses) {
        Scope scope = scope(date, unplanned, commercial, statuses);
        Report report = report(scope, false);
        List<TontineStockGapLineDto> lines = toLines(report);
        int requestable = lines.stream().mapToInt(TontineStockGapLineDto::requestable).sum();
        List<TontineOpenRequestDto> open = openRequests(scope.commercial);
        return new TontineStockGapDto(scope.date, scope.unplanned, scope.commercialLabel, scope.statusList,
                scope.year, report.truncated(), report.totalGap(), requestable, lines, open, openMessage(open));
    }

    @Transactional(readOnly = true)
    public TontineWarehouseGapDto warehouse(LocalDate date, boolean unplanned, String statuses) {
        Scope scope = scope(date, unplanned, "", statuses);
        Map<Long, ArticleQty> toShip = merge(query.toShip(scope.date, scope.unplanned, scope.statuses));
        Report preventive = report(scope, true);
        Map<Long, Integer> preventiveQty = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (ArticleQty row : toShip.values()) {
            names.put(row.articleId(), row.articleName());
        }
        for (Line line : preventive.lines()) {
            if (line.gap() <= 0) {
                continue;
            }
            preventiveQty.merge(line.articleId(), line.gap(), Integer::sum);
            if (line.articleName() != null && !line.articleName().isBlank()) {
                names.putIfAbsent(line.articleId(), line.articleName());
            }
        }
        Set<Long> ids = new LinkedHashSet<>();
        ids.addAll(toShip.keySet());
        ids.addAll(preventiveQty.keySet());
        Map<Long, ArticleQty> warehouse = index(query.warehouse(ids));
        List<TontineWarehouseGapLineDto> requested = new ArrayList<>();
        for (ArticleQty row : toShip.values()) {
            int onHand = qty(warehouse, row.articleId());
            requested.add(new TontineWarehouseGapLineDto(row.articleId(), label(names, row.articleId(), row.articleName()),
                    row.quantity(), onHand, TontineStockGapCalculator.warehouseShortage(row.quantity(), onHand)));
        }
        requested.sort(Comparator.comparing(TontineWarehouseGapLineDto::articleName, String.CASE_INSENSITIVE_ORDER));
        List<TontineWarehouseGapLineDto> alert = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : preventiveQty.entrySet()) {
            int onHand = qty(warehouse, entry.getKey());
            alert.add(new TontineWarehouseGapLineDto(entry.getKey(), label(names, entry.getKey(), null),
                    entry.getValue(), onHand, TontineStockGapCalculator.warehouseShortage(entry.getValue(), onHand)));
        }
        alert.sort(Comparator.comparing(TontineWarehouseGapLineDto::articleName, String.CASE_INSENSITIVE_ORDER));
        alert.removeIf(line -> line.shortage() <= 0);
        boolean truncated = requested.size() > TontineStockGapCalculator.MAX_ROWS
                || alert.size() > TontineStockGapCalculator.MAX_ROWS
                || preventive.truncated();
        if (requested.size() > TontineStockGapCalculator.MAX_ROWS) {
            requested = new ArrayList<>(requested.subList(0, TontineStockGapCalculator.MAX_ROWS));
        }
        if (alert.size() > TontineStockGapCalculator.MAX_ROWS) {
            alert = new ArrayList<>(alert.subList(0, TontineStockGapCalculator.MAX_ROWS));
        }
        int requestedQuantity = requested.stream().mapToInt(TontineWarehouseGapLineDto::quantity).sum();
        int requestedShortage = requested.stream().mapToInt(TontineWarehouseGapLineDto::shortage).sum();
        int preventiveShortage = alert.stream().mapToInt(TontineWarehouseGapLineDto::shortage).sum();
        return new TontineWarehouseGapDto(scope.date, scope.unplanned, scope.statusList, truncated,
                requestedQuantity, requestedShortage, preventiveShortage,
                List.copyOf(requested), List.copyOf(alert), openRequests(null));
    }

    @Transactional(readOnly = true)
    public TontineStockGapMembersDto shortMembers(LocalDate date, boolean unplanned, String commercial,
                                                  String statuses, int page, int size) {
        Scope scope = scope(date, unplanned, commercial, statuses);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        BuiltShortMembers built = buildShortMembers(scope);
        int from = Math.min(safePage * safeSize, built.orders().size());
        int to = Math.min(from + safeSize, built.orders().size());
        return new TontineStockGapMembersDto(scope.date, scope.unplanned, safePage, safeSize,
                built.orders().size(), built.truncated(), built.orders().subList(from, to), built.available());
    }

    @Transactional(readOnly = true)
    public TontineStockGapMembersDto shortMembersAll(LocalDate date, boolean unplanned, String commercial, String statuses) {
        Scope scope = scope(date, unplanned, commercial, statuses);
        BuiltShortMembers built = buildShortMembers(scope);
        List<TontineStockGapMembersDto.Order> orders = built.orders();
        boolean truncated = built.truncated() || orders.size() > TontineStockGapCalculator.MAX_ROWS;
        if (orders.size() > TontineStockGapCalculator.MAX_ROWS) {
            orders = orders.subList(0, TontineStockGapCalculator.MAX_ROWS);
        }
        return new TontineStockGapMembersDto(scope.date, scope.unplanned, 0, orders.size(),
                built.orders().size(), truncated, orders, built.available());
    }

    @Transactional
    public List<TontineStockGapCreatedDto> create(LocalDate date, boolean unplanned, String commercial, String statuses) {
        Scope scope = scope(date, unplanned, commercial, statuses);
        query.lock(scope.unplanned, scope.date);
        Report report = report(scope, false);
        if (report.truncated()) {
            throw new CustomValidationException(
                    "Trop d'articles pour créer la demande d'un coup. Choisissez un commercial.");
        }
        Map<String, Map<Long, Integer>> byCommercial = new LinkedHashMap<>();
        for (Line line : report.lines()) {
            int quantity = TontineStockGapCalculator.requestable(line.gap(), line.pending(), line.validated());
            if (quantity <= 0) {
                continue;
            }
            byCommercial.computeIfAbsent(line.commercial(), key -> new LinkedHashMap<>()).put(line.articleId(), quantity);
        }
        if (byCommercial.isEmpty()) {
            throw new CustomValidationException(report.totalGap() > 0
                    ? "Aucun reste à demander : faites-vous livrer les demandes en attente ou validées, sinon il manquera des articles à la livraison."
                    : "Aucun manque à demander pour ce jour.");
        }
        List<TontineStockGapCreatedDto> created = new ArrayList<>();
        for (Map.Entry<String, Map<Long, Integer>> entry : byCommercial.entrySet()) {
            created.add(createOne(scope, entry.getKey(), entry.getValue()));
        }
        return created;
    }

    private TontineStockGapCreatedDto createOne(Scope scope, String commercial, Map<Long, Integer> gapByArticle) {
        List<Contribution> lines = new ArrayList<>(
                query.contributions(scope.date, scope.unplanned, commercial, scope.statuses));
        Set<Long> alreadyRequested = activeRequests(lines.stream().map(Contribution::deliveryId).distinct().toList());
        lines.sort(Comparator.comparingInt(line -> alreadyRequested.contains(line.deliveryId()) ? 1 : 0));
        if (lines.size() > TontineStockGapQuery.CONTRIBUTION_CAP) {
            throw new CustomValidationException(
                    "Trop de lignes de commande pour " + commercial + ". Affinez le jour ou le commercial.");
        }
        List<Allocation> allocations = TontineStockGapCalculator.allocate(gapByArticle, lines);
        Map<Long, Allocation> byArticle = new HashMap<>();
        for (Allocation allocation : allocations) {
            byArticle.put(allocation.articleId(), allocation);
        }
        for (Map.Entry<Long, Integer> expected : gapByArticle.entrySet()) {
            Allocation allocation = byArticle.get(expected.getKey());
            int got = allocation == null ? 0 : allocation.quantity();
            if (got != expected.getValue()) {
                throw new CustomValidationException(
                        "Le détail des commandes ne couvre pas le manque calculé. Actualisez l'écran.");
            }
        }
        int units = 0;
        List<CommercialStockRequestFacade.RequestLineInput> linesInput = new ArrayList<>();
        for (Allocation allocation : allocations) {
            Articles article = articlesRepository.findById(allocation.articleId())
                    .orElseThrow(() -> new CustomValidationException("Article introuvable : " + allocation.articleId()));
            linesInput.add(new CommercialStockRequestFacade.RequestLineInput(
                    article.getId(),
                    allocation.quantity(),
                    allocation.unitPrice(),
                    article.getPurchasePrice()));
            units += allocation.quantity();
        }
        CommercialStockRequestFacade.CommercialStockRequestView saved = commercialStockRequestFacade.createRequest(
                new CommercialStockRequestFacade.CreateRequestCommand(
                        null, commercial, StockActivityType.TONTINE, null, note(scope, commercial),
                        null, null, linesInput));
        Set<Long> deliveries = new LinkedHashSet<>();
        for (Allocation allocation : allocations) {
            for (TontineStockGapCalculator.SliceAllocation slice : allocation.slices()) {
                if (slice.quantity() > 0) {
                    deliveries.add(slice.deliveryId());
                }
            }
        }
        for (Long deliveryId : deliveries) {
            if (alreadyRequested.contains(deliveryId)) {
                continue;
            }
            StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
            link.setCommercialStockRequestId(saved.id());
            link.setDelivery(entityManager.getReference(TontineDelivery.class, deliveryId));
            linkRepository.save(link);
        }
        return new TontineStockGapCreatedDto(saved.id(), saved.reference(), commercial, allocations.size(), units);
    }

    private Report report(Scope scope, boolean onlyUnlinked) {
        List<Agg> need = query.need(scope.date, scope.unplanned, scope.commercial, scope.statuses,
                onlyUnlinked, TontineStockGapCalculator.MAX_ROWS + 1);
        Map<String, Agg> promised = indexAgg(query.promisedBefore(scope.date, scope.unplanned, scope.commercial, scope.statuses));
        Map<String, Agg> stock = indexAgg(query.stock(scope.year, scope.commercial));
        Map<String, Integer> pending = new HashMap<>();
        Map<String, Integer> validated = new HashMap<>();
        List<StatusQty> openQty = query.openByStatus(scope.commercial);
        for (StatusQty row : openQty == null ? List.<StatusQty>of() : openQty) {
            String key = key(row.commercial(), row.articleId());
            if (TontineStockGapCalculator.countsAsPending(row.status())) {
                pending.merge(key, row.quantity(), Integer::sum);
            } else if (TontineStockGapCalculator.countsAsValidated(row.status())) {
                validated.merge(key, row.quantity(), Integer::sum);
            }
        }
        List<Line> rows = new ArrayList<>();
        for (Agg row : need) {
            String key = key(row.commercial(), row.articleId());
            rows.add(new Line(row.commercial(), row.articleId(), row.articleName() == null ? "" : row.articleName(),
                    row.quantity(), qty(stock, key), qty(promised, key),
                    pending.getOrDefault(key, 0), validated.getOrDefault(key, 0), 0));
        }
        return TontineStockGapCalculator.fromAggregates(rows);
    }

    private Scope scope(LocalDate date, boolean unplanned, String commercial, String statuses) {
        Set<String> parsed;
        try {
            parsed = TontineStockGapCalculator.normalizeStatuses(statuses);
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException(ex.getMessage());
        }
        if (!unplanned && date == null) {
            throw new CustomValidationException("Choisissez une date de livraison, ou le jour Non planifié.");
        }
        String resolved = resolveCommercial(commercial);
        int year = (unplanned || date == null ? java.time.LocalDate.now(clock.withZone(java.time.ZoneId.of("Africa/Lome"))) : date).getYear();
        List<String> statusList = parsed.stream().sorted().toList();
        return new Scope(unplanned ? null : date, unplanned, resolved, blankToNull(resolved), statusList, parsed, year);
    }

    /** Un commercial ne prépare que son propre stock. */
    private String resolveCommercial(String commercial) {
        User current = userService.getCurrentUser();
        if (current != null && current.is(UserProfilConstant.PROMOTER)) {
            return current.getUsername();
        }
        if (!StringUtils.hasText(commercial) || "all".equalsIgnoreCase(commercial.trim())) {
            return "";
        }
        return commercial.trim();
    }

    private static String note(Scope scope, String commercial) {
        String day = scope.unplanned ? "Non planifié" : scope.date.format(DAY);
        String text = "Manque " + day + " · " + commercial;
        return text.length() > 255 ? text.substring(0, 255) : text;
    }

    private List<TontineStockGapLineDto> toLines(Report report) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Line line : report.lines()) {
            ids.add(line.articleId());
        }
        Map<Long, Integer> warehouse = new HashMap<>();
        List<ArticleQty> stockRows = ids.isEmpty() ? List.of() : query.warehouse(ids);
        for (ArticleQty row : stockRows == null ? List.<ArticleQty>of() : stockRows) {
            warehouse.put(row.articleId(), row.quantity());
        }
        List<TontineStockGapLineDto> lines = new ArrayList<>();
        for (Line line : report.lines()) {
            int ask = TontineStockGapCalculator.requestable(line.gap(), line.pending(), line.validated());
            lines.add(new TontineStockGapLineDto(line.commercial(), line.articleId(), line.articleName(),
                    line.need(), line.available(), line.promisedBefore(), line.pending(), line.validated(),
                    line.gap(), ask, warehouse.getOrDefault(line.articleId(), 0)));
        }
        return lines;
    }

    private List<TontineOpenRequestDto> openRequests(String commercial) {
        LocalDate today = java.time.LocalDate.now(clock.withZone(java.time.ZoneId.of("Africa/Lome")));
        List<TontineOpenRequestDto> rows = new ArrayList<>();
        List<TontineStockGapQuery.OpenRequest> found = query.openRequests(commercial);
        for (TontineStockGapQuery.OpenRequest row : found == null ? List.<TontineStockGapQuery.OpenRequest>of() : found) {
            int age = row.requestDate() == null || today == null
                    ? 0
                    : (int) Math.max(0, ChronoUnit.DAYS.between(row.requestDate(), today));
            rows.add(new TontineOpenRequestDto(row.id(),
                    row.reference() == null || row.reference().isBlank() ? "TRQ-" + row.id() : row.reference(),
                    row.status(), row.requestDate(), age, TontineStockGapCalculator.staleOpenRequest(age)));
        }
        return rows;
    }

    private static String openMessage(List<TontineOpenRequestDto> open) {
        if (open == null || open.isEmpty()) {
            return "";
        }
        return "Ces demandes sont encore en attente ou validées. Faites-vous les livrer, sinon il manquera des articles à la livraison.";
    }

    private BuiltShortMembers buildShortMembers(Scope scope) {
        List<OrderArticleLine> lines = query.orderLines(scope.date, scope.unplanned, scope.commercial, scope.statuses);
        boolean truncated = lines.size() >= TontineStockGapQuery.CONTRIBUTION_CAP;
        Set<Long> articleIds = new LinkedHashSet<>();
        for (OrderArticleLine line : lines) {
            articleIds.add(line.articleId());
        }
        Map<Long, Integer> warehouse = new HashMap<>();
        for (TontineStockGapQuery.ArticleQty row : query.warehouse(articleIds)) {
            warehouse.put(row.articleId(), row.quantity());
        }
        List<ShortOrder> shorts = TontineStockGapCalculator.warehouseShortOrders(warehouse, lines);
        List<ShortOrder> shown = shorts;
        if (scope.unplanned) {
            Set<Long> deliveryIds = new LinkedHashSet<>();
            for (OrderArticleLine line : lines) {
                deliveryIds.add(line.deliveryId());
            }
            shown = TontineStockGapCalculator.unplannedOrders(shorts, lines, activeRequests(new ArrayList<>(deliveryIds)));
        }
        List<TontineStockGapMembersDto.Order> orders = new ArrayList<>();
        for (ShortOrder order : shown) {
            List<TontineStockGapMembersDto.Article> articles = new ArrayList<>();
            for (TontineStockGapCalculator.ShortArticle article : order.articles()) {
                articles.add(new TontineStockGapMembersDto.Article(
                        article.articleId(),
                        article.name() == null || article.name().isBlank() ? "Article " + article.articleId() : article.name(),
                        article.ordered(),
                        article.missing()));
            }
            orders.add(new TontineStockGapMembersDto.Order(
                    order.deliveryId(),
                    order.reference() == null || order.reference().isBlank() ? "LIV-" + order.deliveryId() : order.reference(),
                    order.memberId(),
                    order.memberName() == null || order.memberName().isBlank() ? "Membre " + order.memberId() : order.memberName().trim(),
                    order.commercial(),
                    statusLabel(order.status()),
                    order.planned(),
                    order.missingArticleCount(),
                    articles));
        }
        List<TontineStockGapMembersDto.Available> available = query.warehouseSubstitutes().stream()
                .map(row -> new TontineStockGapMembersDto.Available(row.articleId(),
                        row.articleName() == null ? "Article " + row.articleId() : row.articleName(),
                        row.quantity()))
                .toList();
        return new BuiltShortMembers(List.copyOf(orders), available, truncated);
    }

    private Set<Long> activeRequests(List<Long> deliveryIds) {
        if (deliveryIds == null || deliveryIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> active = new HashSet<>(linkRepository.findActiveDeliveryIds(deliveryIds, List.of(
                StockRequestStatus.CREATED, StockRequestStatus.VALIDATED, StockRequestStatus.DELIVERED)));
        for (StockTontineRequestDeliveryLink link : linkRepository.findUnifiedLinksByDeliveryIds(deliveryIds)) {
            if (link.getDelivery() == null || link.getCommercialStockRequestId() == null) {
                continue;
            }
            CommercialStockRequestStatus status = commercialStockRequestFacade
                    .getRequestById(link.getCommercialStockRequestId()).status();
            if (status == CommercialStockRequestStatus.CREATED
                    || status == CommercialStockRequestStatus.VALIDATED
                    || status == CommercialStockRequestStatus.PREPARED
                    || status == CommercialStockRequestStatus.DELIVERED) {
                active.add(link.getDelivery().getId());
            } else {
                active.remove(link.getDelivery().getId());
            }
        }
        return active;
    }

    private static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "En attente";
            case "VALIDATED" -> "Validée";
            case "DELIVERED" -> "Livrée";
            default -> status == null ? "" : status;
        };
    }

    private record BuiltShortMembers(List<TontineStockGapMembersDto.Order> orders,
                                     List<TontineStockGapMembersDto.Available> available,
                                     boolean truncated) {
    }

    private static Map<String, Agg> indexAgg(List<Agg> rows) {
        Map<String, Agg> map = new HashMap<>();
        for (Agg row : rows) {
            map.put(key(row.commercial(), row.articleId()), row);
        }
        return map;
    }

    private static int qty(Map<String, Agg> map, String key) {
        Agg row = map.get(key);
        return row == null ? 0 : row.quantity();
    }

    private static Map<Long, ArticleQty> merge(List<ArticleQty> rows) {
        Map<Long, ArticleQty> map = new LinkedHashMap<>();
        for (ArticleQty row : rows) {
            map.merge(row.articleId(), row, (left, right) -> new ArticleQty(left.articleId(),
                    StringUtils.hasText(left.articleName()) ? left.articleName() : right.articleName(),
                    left.quantity() + right.quantity()));
        }
        return map;
    }

    private static Map<Long, ArticleQty> index(List<ArticleQty> rows) {
        Map<Long, ArticleQty> map = new HashMap<>();
        for (ArticleQty row : rows) {
            map.put(row.articleId(), row);
        }
        return map;
    }

    private static int qty(Map<Long, ArticleQty> map, long articleId) {
        ArticleQty row = map.get(articleId);
        return row == null ? 0 : row.quantity();
    }

    private static String label(Map<Long, String> names, long articleId, String fallback) {
        String name = names.get(articleId);
        if (StringUtils.hasText(name)) {
            return name;
        }
        return StringUtils.hasText(fallback) ? fallback : "Article " + articleId;
    }

    private static String key(String commercial, long articleId) {
        return (commercial == null ? "" : commercial) + "#" + articleId;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private record Scope(LocalDate date, boolean unplanned, String commercial, String commercialLabel,
                         List<String> statusList, Collection<String> statuses, int year) {
    }
}
