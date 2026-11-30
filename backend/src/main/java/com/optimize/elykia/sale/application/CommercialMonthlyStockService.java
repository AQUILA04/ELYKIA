package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.web.dto.StockLinkedSalesResponseDto;
import com.optimize.elykia.sale.web.dto.StockRecoverySummaryDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.CommercialMonthlyStock;
import com.optimize.elykia.sale.domain.CommercialMonthlyStockItem;
import com.optimize.elykia.sale.domain.DebtDocument;
import com.optimize.elykia.sale.domain.DebtStatus;
import com.optimize.elykia.sale.domain.DebtType;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CashDepositRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CommercialMonthlyStockRepository;
import com.optimize.elykia.sale.infrastructure.persistence.DebtDocumentRepository;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.shared.util.MonthEndCalculator;
import com.optimize.elykia.sale.domain.StockStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * @deprecated Remplacé par le stock continu. La table {@code commercial_monthly_stock} reste
 * jusqu'à la migration des données en production : ne pas la supprimer avant.
 */
@Deprecated(since = "2.16.0", forRemoval = true)
@Service
@Transactional(readOnly = true)
public class CommercialMonthlyStockService extends GenericService<CommercialMonthlyStock, Long> {

    private final UserService userService;
    private final CommercialMonthlyStockRecoveryService recoveryService;
    private final ArticlesRepository articlesRepository;
    private final CashDepositRepository cashDepositRepository;
    private final DebtDocumentRepository debtDocumentRepository;

    protected CommercialMonthlyStockService(
            CommercialMonthlyStockRepository repository,
            UserService userService,
            CommercialMonthlyStockRecoveryService recoveryService,
            ArticlesRepository articlesRepository,
            CashDepositRepository cashDepositRepository,
            DebtDocumentRepository debtDocumentRepository) {
        super(repository);
        this.userService = userService;
        this.recoveryService = recoveryService;
        this.articlesRepository = articlesRepository;
        this.cashDepositRepository = cashDepositRepository;
        this.debtDocumentRepository = debtDocumentRepository;
    }

    public long getDaysUntilMonthEnd() {
        return MonthEndCalculator.getDaysUntilMonthEnd();
    }

    @Transactional
    public void closeCurrentMonthStock(String collector) {
        LocalDate now = LocalDate.now();
        closeMonthStock(collector, now.getYear(), now.getMonthValue());
    }

    /** Clôture le stock d'un mois donné (traitement de fin de mois : le mois rapporté, pas le mois courant). */
    @Transactional
    public void closeMonthStock(String collector, int year, int month) {
        CommercialMonthlyStock currentStock = ((CommercialMonthlyStockRepository) repository)
                .findByCollectorAndMonthAndYear(collector, month, year)
                .orElseThrow(() -> new CustomValidationException(
                        "Stock introuvable pour le commercial " + collector + " — " + month + "/" + year));

        if (currentStock.getStatus() == StockStatus.CLOSED) {
            throw new CustomValidationException(
                    "Le stock de ce mois est déjà clôturé.");
        }

        currentStock.setStatus(StockStatus.CLOSED);
        repository.save(currentStock);
    }

    public Page<CommercialMonthlyStock> getAll(String collector, Pageable pageable, Boolean historic) {
        return enrichPage(queryStocks(collector, pageable, historic));
    }

    private Page<CommercialMonthlyStock> queryStocks(String collector, Pageable pageable, Boolean historic) {
        LocalDate now = LocalDate.now();
        User currentUser = userService.getCurrentUser();
        CommercialMonthlyStockRepository stockRepository = (CommercialMonthlyStockRepository) repository;

        if (Objects.nonNull(historic) && historic) {
            if (collector != null) {
                return stockRepository.findByCollectorAndMonthNotAndYearNotOrderByIdDesc(
                        collector, now.getMonthValue(), now.getYear(), pageable);
            }
            if (currentUser.is(UserProfilConstant.PROMOTER)) {
                return stockRepository.findByCollectorAndMonthNotAndYearNotOrderByIdDesc(
                        currentUser.getUsername(), now.getMonthValue(), now.getYear(), pageable);
            }
            return stockRepository.findByMonthNotAndYearNotOrderByIdDesc(
                    now.getMonthValue(), now.getYear(), pageable);
        }

        if (collector != null) {
            return stockRepository.findByCollectorAndMonthAndYearOrderByIdDesc(
                    collector, now.getMonthValue(), now.getYear(), pageable);
        }
        if (currentUser.is(UserProfilConstant.PROMOTER)) {
            return stockRepository.findByCollectorAndMonthAndYearOrderByIdDesc(
                    currentUser.getUsername(), now.getMonthValue(), now.getYear(), pageable);
        }
        return stockRepository.findByMonthAndYearOrderByIdDesc(now.getMonthValue(), now.getYear(), pageable);
    }

    public Optional<CommercialMonthlyStock> findEnrichedByCollectorAndMonthAndYear(
            String collector, int month, int year) {
        return ((CommercialMonthlyStockRepository) repository)
                .findByCollectorAndMonthAndYear(collector, month, year)
                .map(this::enrichWithRecovery);
    }

    public CommercialMonthlyStock enrichWithRecovery(CommercialMonthlyStock stock) {
        StockRecoverySummaryDto summary = recoveryService.aggregate(stock);
        LocalDate start = LocalDate.of(stock.getYear(), stock.getMonth(), 1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        double creditDeposited = cashDepositRepository.sumCreditDepositsForPeriod(
                stock.getCollector(), start, end);

        Optional<DebtDocument> merchandiseDebt = debtDocumentRepository
                .findByMonthlyStockIdAndDebtTypeAndStatusNot(
                        stock.getId(), DebtType.MERCHANDISE, DebtStatus.CANCELLED);
        RecoveryTotals totals = recoveryTotals(summary, merchandiseDebt.orElse(null));
        double debtSettled = totals.debtSettled();
        double debtRemaining = totals.debtRemaining();
        Long merchandiseDebtId = merchandiseDebt.map(DebtDocument::getId).orElse(null);
        double totalRecovered = totals.recovered();
        double totalRemaining = totals.remaining();
        double recoveryRate = totals.ratePercent();

        stock.setRecoverySummary(StockRecoverySummaryDto.builder()
                .totalDueAmount(summary.getTotalDueAmount())
                .totalRecoveredAmount(Math.ceil(totalRecovered))
                .totalRemainingAmount(Math.ceil(totalRemaining))
                .recoveryRatePercent(Math.ceil(recoveryRate))
                .remainingFromPhysicalStock(summary.getRemainingFromPhysicalStock())
                .recoveredFromSales(summary.getRecoveredFromSales())
                .remainingFromCredits(summary.getRemainingFromCredits())
                .totalCreditDepositedAmount(Math.ceil(creditDeposited))
                .debtValueAmount(summary.getDebtValueAmount())
                .debtSettledAmount(debtSettled)
                .debtRemainingAmount(Math.ceil(debtRemaining))
                .merchandiseDebtId(merchandiseDebtId)
                .build());
        return stock;
    }

    /** Recouvrement d'un stock : ventes recouvrées + dette marchandise réglée. */
    public record RecoveryTotals(double debtSettled, double debtRemaining, double recovered, double remaining,
            double ratePercent) {
    }

    /**
     * Règle unique du recouvrement d'un stock (écran stock, vue équipe) :
     * recouvré = ventes recouvrées + dette réglée (payée ou compensée) ; reste = dû − recouvré.
     */
    public static RecoveryTotals recoveryTotals(StockRecoverySummaryDto summary, DebtDocument merchandiseDebt) {
        double debtSettled = 0D;
        double debtRemaining = summary.getDebtValueAmount();
        if (merchandiseDebt != null) {
            debtSettled = Math.ceil(
                    (merchandiseDebt.getPaidAmount() != null ? merchandiseDebt.getPaidAmount() : 0D)
                            + (merchandiseDebt.getOffsetAmount() != null ? merchandiseDebt.getOffsetAmount() : 0D));
            debtRemaining = merchandiseDebt.getRemainingAmount() != null ? merchandiseDebt.getRemainingAmount() : 0D;
        }
        double recovered = summary.getRecoveredFromSales() + debtSettled;
        double remaining = Math.max(0D, summary.getTotalDueAmount() - recovered);
        double rate = summary.getTotalDueAmount() > 0D
                ? Math.min(100D, (recovered / summary.getTotalDueAmount()) * 100D)
                : 0D;
        return new RecoveryTotals(debtSettled, debtRemaining, recovered, remaining, rate);
    }

    public StockLinkedSalesResponseDto getLinkedSales(Long stockId) {
        CommercialMonthlyStock stock = ((CommercialMonthlyStockRepository) repository)
                .findByIdWithItems(stockId)
                .orElseThrow(() -> new ResourceNotFoundException("Stock mensuel introuvable : " + stockId));
        return recoveryService.listLinkedSales(stock);
    }

    private Page<CommercialMonthlyStock> enrichPage(Page<CommercialMonthlyStock> page) {
        page.getContent().forEach(this::enrichWithRecovery);
        return page;
    }

    /**
     * Prépare un stock résiduel du mois précédent pour les tests E2E (rattrapage crédit).
     * Idempotent : complète la quantité restante si l'article existe déjà sur ce mois.
     */
    @Transactional
    public CommercialMonthlyStock seedResidualStockForE2e(
            String collector, Long articleId, int quantity, Double unitPrice) {
        LocalDate previousMonth = LocalDate.now().minusMonths(1);
        int month = previousMonth.getMonthValue();
        int year = previousMonth.getYear();

        Articles article = articlesRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));

        double price = unitPrice != null && unitPrice > 0
                ? unitPrice
                : Math.ceil(article.getSellingPrice());

        CommercialMonthlyStockRepository stockRepository = (CommercialMonthlyStockRepository) repository;
        CommercialMonthlyStock stock = stockRepository
                .findByCollectorAndMonthAndYear(collector, month, year)
                .orElseGet(() -> {
                    CommercialMonthlyStock newStock = new CommercialMonthlyStock();
                    newStock.setCollector(collector);
                    newStock.setMonth(month);
                    newStock.setYear(year);
                    newStock.setStatus(StockStatus.CLOSED);
                    return stockRepository.save(newStock);
                });

        Optional<CommercialMonthlyStockItem> existingItem = stock.getItems().stream()
                .filter(item -> item.getArticle().getId().equals(articleId))
                .findFirst();

        if (existingItem.isPresent()) {
            CommercialMonthlyStockItem item = existingItem.get();
            if (item.getQuantityRemaining() < quantity) {
                int delta = quantity - item.getQuantityRemaining();
                item.setQuantityTaken(item.getQuantityTaken() + delta);
                item.updateRemaining();
            }
        } else {
            CommercialMonthlyStockItem item = new CommercialMonthlyStockItem();
            item.setArticle(article);
            item.setQuantityTaken(quantity);
            item.setQuantitySold(0);
            item.setQuantityReturned(0);
            item.setWeightedAverageUnitPrice(price);
            item.setWeightedAveragePurchasePrice(price);
            item.setLastUnitPrice(price);
            item.setLastPurchasePrice(price);
            item.updateRemaining();
            stock.addItem(item);
        }

        return stockRepository.save(stock);
    }
}
