package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.LegacyStockMovementEvent;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.tontine.domain.StockTontineRequest;
import com.optimize.elykia.tontine.domain.StockTontineRequestItem;
import com.optimize.elykia.tontine.domain.StockTontineReturn;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineStock;
import com.optimize.elykia.sale.domain.StockOperation;
import com.optimize.elykia.tontine.domain.TontineStockMovementType;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineStockRepository;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices;
import com.optimize.elykia.shared.security.UserProfilConstant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @deprecated Remplacé par {@code com.optimize.elykia.commercialstock.application.CommercialStockLedgerService} (activité {@code TONTINE}).
 */
@Deprecated(since = "2.16.0", forRemoval = true)
@Service
@Transactional
public class TontineStockService extends GenericService<TontineStock, Long> {
    private final UserService userService;
    private final TontineStockMovementService tontineStockMovementService;
    private ApplicationEventPublisher eventPublisher;
    private com.optimize.elykia.commercialstock.api.CommercialStockFacade commercialStockFacade;
    private com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository articlesRepository;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Lome");
    private Clock clock = Clock.system(BUSINESS_ZONE);

    @Autowired
    public void setCommercialStockFacade(com.optimize.elykia.commercialstock.api.CommercialStockFacade commercialStockFacade) {
        this.commercialStockFacade = commercialStockFacade;
    }

    @Autowired
    public void setArticlesRepository(com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository articlesRepository) {
        this.articlesRepository = articlesRepository;
    }

    @Autowired(required = false)
    public void setEventPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Autowired
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    /** Double écriture vers le ledger continu `commercialstock` (traité après commit, sans effet sur ce flux). */
    private void publishShadow(LegacyStockMovementEvent.Kind kind, String collector, Long articleId, int quantity,
                               Double purchaseCost, Double salePrice, CommercialStockReferenceType refType,
                               Long refId, String refCode) {
        publishShadow(kind, collector, articleId, quantity, purchaseCost, salePrice, refType, refId, refCode, null);
    }

    private void publishShadow(LegacyStockMovementEvent.Kind kind, String collector, Long articleId, int quantity,
                               Double purchaseCost, Double salePrice, CommercialStockReferenceType refType,
                               Long refId, String refCode, Long tontineSessionId) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new LegacyStockMovementEvent(kind, StockActivityType.TONTINE, collector,
                    articleId, quantity, purchaseCost, salePrice, refType, refId, refCode, tontineSessionId,
                    LocalDate.now(clock.withZone(BUSINESS_ZONE)), null));
        }
    }

    protected TontineStockService(TontineStockRepository repository,
                                  UserService userService,
                                  TontineStockMovementService tontineStockMovementService) {
        super(repository);
        this.userService = userService;
        this.tontineStockMovementService = tontineStockMovementService;
    }

    public void validateTontineStockAvailability(Collection<CreditArticles> creditArticles, String commercial) {
        List<String> unAvailableStock = new ArrayList<>();
        creditArticles.forEach(creditArticle -> {
            TontineStock tontineStock = getRepository().getArticleForCommercial(creditArticle.getArticlesId(), commercial);
            if (Objects.isNull(tontineStock) || tontineStock.getAvailableQuantity() < creditArticle.getQuantity()) {
                unAvailableStock.add(creditArticle.getArticles().getCommercialName());
            }
        });

        if (!unAvailableStock.isEmpty()) {
            throw new CustomValidationException(String.format(
                    "Stock tontine insuffisant pour l'article %s — faites une demande de stock tontine avant la remise",
                    String.join(", ", unAvailableStock)));
        }
    }

    @Transactional
    public void deductTontineStockForDelivery(
            Collection<CreditArticles> creditArticles,
            String commercial,
            Long creditId,
            String creditReference,
            TontineDelivery delivery) {
        Long tontineDeliveryId = delivery != null ? delivery.getId() : null;
        Long tontineSessionId = delivery != null
                && delivery.getTontineMember() != null
                && delivery.getTontineMember().getTontineSession() != null
                ? delivery.getTontineMember().getTontineSession().getId()
                : null;
        String tontineDeliveryReference = buildTontineDeliveryReference(delivery);

        creditArticles.forEach(creditArticle -> {
            TontineStock tontineStock = getRepository().getArticleForCommercial(creditArticle.getArticlesId(), commercial);
            if (Objects.isNull(tontineStock)) {
                throw new CustomValidationException("Stock tontine introuvable pour l'article : "
                        + creditArticle.getArticles().getCommercialName());
            }

            int quantityBefore = tontineStock.getAvailableQuantity();
            tontineStock.removeQuantity(creditArticle.getQuantity());
            int quantityAfter = tontineStock.getAvailableQuantity();
            TontineStock saved = update(tontineStock);
            creditArticle.setTontineItemId(saved.getId());

            recordMovement(
                    saved,
                    quantityBefore,
                    creditArticle.getQuantity(),
                    quantityAfter,
                    TontineStockMovementType.TONTINE_DELIVERY,
                    creditId,
                    creditReference,
                    null,
                    null,
                    null,
                    tontineDeliveryId,
                    tontineDeliveryReference);
            publishShadow(LegacyStockMovementEvent.Kind.SALE, commercial, saved.getArticleId(),
                    creditArticle.getQuantity(), null, null, CommercialStockReferenceType.CREDIT, creditId,
                    creditReference, tontineSessionId);
        });
    }

    private String buildTontineDeliveryReference(TontineDelivery delivery) {
        if (delivery == null) {
            return null;
        }
        if (StringUtils.hasText(delivery.getReference())) {
            return delivery.getReference();
        }
        if (delivery.getTontineMember() != null
                && delivery.getTontineMember().getClient() != null) {
            return delivery.getTontineMember().getClient().getFullName() + " (#" + delivery.getId() + ")";
        }
        return "LIV-" + delivery.getId();
    }

    public TontineStock updateArticleStock(CreditArticles creditArticles, String commercial, StockOperation stockOperation) {
        TontineStock tontineStock = getRepository().getArticleForCommercial(creditArticles.getArticlesId(), commercial);
        if (Objects.nonNull(tontineStock)) {
            if (StockOperation.ADD.equals(stockOperation)) {
                tontineStock.addQuantity(creditArticles.getQuantity());
            } else {
                tontineStock.removeQuantity(creditArticles.getQuantity());
            }
            return update(tontineStock);
        }
        return null;
    }

    /**
     * Entrée en stock tontine d'une demande livrée. Un article peut occuper plusieurs lignes
     * (unité, gros, demi-gros, offre) : le stock reste suivi par article, en unités, avec une seule
     * ligne de stock et un seul mouvement par article. Le prix unitaire est la moyenne pondérée
     * du stock, quel que soit l'ordre des lignes.
     */
    public void processStockDelivery(StockTontineRequest request) {
        int year = request.getDeliveryDate().getYear();
        Map<Long, List<StockTontineRequestItem>> byArticle = new LinkedHashMap<>();
        request.getItems().stream()
                .filter(item -> item.getArticle() != null && item.getQuantity() != null && item.getQuantity() > 0)
                .sorted(Comparator.comparing((StockTontineRequestItem item) -> item.getArticle().getId())
                        .thenComparing(item -> item.getSaleLine() != null && item.getSaleLine().getSalePackMode() != null
                                ? item.getSaleLine().getSalePackMode().ordinal() : 0)
                        .thenComparing(item -> item.getQuantity()))
                .forEach(item -> byArticle.computeIfAbsent(item.getArticle().getId(), id -> new ArrayList<>()).add(item));

        byArticle.values().forEach(lines -> {
            StockTontineRequestItem first = lines.get(0);
            int incomingQuantity = lines.stream().mapToInt(StockTontineRequestItem::getQuantity).sum();
            double incomingValue = lines.stream().mapToDouble(TontineStockRequestSlices::saleAmount).sum();

            TontineStock stock = getRepository().findByArticleIdAndCommercialAndYear(
                    first.getArticle().getId(),
                    request.getCollector(),
                    year
            ).orElseGet(() -> {
                TontineStock newStock = new TontineStock();
                newStock.setCommercial(request.getCollector());
                newStock.setArticleId(first.getArticle().getId());
                newStock.setArticleName(first.getArticle().getCommercialName());
                newStock.setYear(year);
                newStock.setTotalQuantity(0);
                newStock.setAvailableQuantity(0);
                newStock.setDistributedQuantity(0);
                newStock.setQuantityReturned(0);
                newStock.setUnitPrice(0.0);
                newStock.setWeightedAverageUnitPrice(0.0);
                return newStock;
            });

            int quantityBefore = stock.getAvailableQuantity();
            double currentUnit = stock.getWeightedAverageUnitPrice() == null ? 0.0 : stock.getWeightedAverageUnitPrice();
            double currentTotalValue = stock.getAvailableQuantity() * currentUnit;
            int newTotalQuantity = stock.getAvailableQuantity() + incomingQuantity;
            double weighted = newTotalQuantity > 0
                    ? (currentTotalValue + incomingValue) / newTotalQuantity
                    : incomingValue / incomingQuantity;
            stock.setWeightedAverageUnitPrice(weighted);
            stock.addQuantity(incomingQuantity);
            stock.setUnitPrice(weighted);

            TontineStock saved = create(stock);

            recordMovement(
                    saved,
                    quantityBefore,
                    incomingQuantity,
                    saved.getAvailableQuantity(),
                    TontineStockMovementType.STOCK_IN,
                    null,
                    null,
                    request.getId(),
                    request.getReference(),
                    null,
                    null,
                    null);
            publishShadow(LegacyStockMovementEvent.Kind.STOCK_IN, request.getCollector(), saved.getArticleId(),
                    incomingQuantity, first.getPurchasePrice(), weighted,
                    CommercialStockReferenceType.STOCK_REQUEST, request.getId(), request.getReference());
        });
    }

    public void processStockReturn(StockTontineReturn returnRequest) {
        int year = returnRequest.getReturnDate().getYear();
        returnRequest.getItems().forEach(item -> {
            TontineStock stock = getRepository().findByArticleIdAndCommercialAndYear(
                    item.getArticle().getId(),
                    returnRequest.getCollector(),
                    year
            ).orElseThrow(() -> new CustomValidationException(
                    "Stock introuvable pour le retour de l'article " + item.getArticle().getCommercialName()));

            int quantityBefore = stock.getAvailableQuantity();
            stock.returnQuantity(item.getQuantity());
            int quantityAfter = stock.getAvailableQuantity();
            TontineStock saved = create(stock);
            item.setTontineItemId(saved.getId());

            recordMovement(
                    saved,
                    quantityBefore,
                    item.getQuantity(),
                    quantityAfter,
                    TontineStockMovementType.RETURN,
                    null,
                    null,
                    null,
                    null,
                    returnRequest.getId(),
                    null,
                    null);
            publishShadow(LegacyStockMovementEvent.Kind.RETURN, returnRequest.getCollector(), saved.getArticleId(),
                    item.getQuantity(), null, null, CommercialStockReferenceType.STOCK_RETURN, returnRequest.getId(),
                    null);
        });
    }

    private void recordMovement(
            TontineStock stock,
            int quantityBefore,
            int quantityMoved,
            int quantityAfter,
            TontineStockMovementType movementType,
            Long creditId,
            String creditReference,
            Long stockTontineRequestId,
            String stockTontineRequestReference,
            Long stockTontineReturnId,
            Long tontineDeliveryId,
            String tontineDeliveryReference) {
        if (tontineStockMovementService != null) {
            tontineStockMovementService.record(
                    stock.getId(),
                    creditId,
                    creditReference,
                    stockTontineRequestId,
                    stockTontineRequestReference,
                    stockTontineReturnId,
                    tontineDeliveryId,
                    tontineDeliveryReference,
                    stock.getCommercial(),
                    stock.getArticleId(),
                    stock.getArticleName(),
                    movementType,
                    quantityBefore,
                    quantityMoved,
                    quantityAfter);
        }
    }

    public List<TontineStock> getStock(String commercial) {
        if (commercialStockFacade == null) {
            throw new CustomValidationException("Le stock commercial continu est indisponible.");
        }
        return commercialStockFacade.getPositions(commercial, StockActivityType.TONTINE, true).stream()
                .map(position -> toLegacyView(commercial, position))
                .filter(stock -> stock.getAvailableQuantity() != null && stock.getAvailableQuantity() > 0)
                .toList();
    }

    public List<TontineStock> getStock() {
        return getStock(userService.getCurrentUser().getUsername());
    }

    public Page<TontineStock> getAll(String collector, Pageable pageable, Boolean historic) {
        if (commercialStockFacade == null) {
            throw new CustomValidationException("Le stock commercial continu est indisponible.");
        }
        User currentUser = userService.getCurrentUser();
        String targetCollector = collector;
        if (targetCollector == null && currentUser.is(UserProfilConstant.PROMOTER)) {
            targetCollector = currentUser.getUsername();
        }
        if (Boolean.TRUE.equals(historic) || targetCollector == null) {
            return Page.empty(pageable);
        }
        final String commercial = targetCollector;
        List<TontineStock> rows = commercialStockFacade.getPositions(
                        commercial, StockActivityType.TONTINE, true)
                .stream()
                .map(position -> toLegacyView(commercial, position))
                .toList();
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), rows.size());
        List<TontineStock> slice = start >= rows.size() ? List.of() : rows.subList(start, end);
        return new org.springframework.data.domain.PageImpl<>(slice, pageable, rows.size());
    }

    private TontineStock toLegacyView(String collector,
            com.optimize.elykia.commercialstock.api.CommercialStockPositionView position) {
        TontineStock stock = new TontineStock();
        stock.setId(position.positionId());
        stock.setCommercialUsername(collector);
        stock.setArticleId(position.articleId());
        stock.setAvailableQuantity(commercialStockFacade.availableForSale(
                collector, position.articleId(), StockActivityType.TONTINE));
        stock.setTotalQuantity(position.quantityOnHand());
        stock.setDistributedQuantity(Math.max(0, position.quantityOnHand() - stock.getAvailableQuantity()));
        stock.setUnitPrice(position.currentSaleUnitPrice());
        stock.setYear(LocalDate.now(clock.withZone(BUSINESS_ZONE)).getYear());
        if (articlesRepository != null) {
            articlesRepository.findById(position.articleId()).ifPresent(article ->
                    stock.setArticleName(article.getCommercialName()));
        }
        return stock;
    }

    @Override
    public TontineStockRepository getRepository() {
        return (TontineStockRepository) super.getRepository();
    }
}
