package com.optimize.elykia.bi.application;

import com.optimize.elykia.bi.web.dto.StockAlertDto;
import com.optimize.elykia.inventory.api.WarehouseStockPort;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseStockPosition;
import com.optimize.elykia.inventory.application.ArticlesService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class BiStockAnalyticsService {

    private final ArticlesService articlesService;
    private WarehouseStockPort warehouseStockPort;

    @Autowired(required = false)
    public void setWarehouseStockPort(WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    /**
     * Alertes de stock (ruptures et stock faible) basées sur les positions magasin de l'agence courante.
     */
    public List<StockAlertDto> getStockAlerts() {
        List<Articles> allArticles = articlesService.getAll();
        Map<Long, WarehouseStockPosition> positionsByArticle = warehouseStockPort != null
                ? warehouseStockPort.getPositionsByAgency(null).stream()
                        .collect(Collectors.toMap(WarehouseStockPosition::getArticleId, p -> p, (a, b) -> a))
                : Map.of();

        return allArticles.stream()
            .map(article -> {
                WarehouseStockPosition pos = positionsByArticle.get(article.getId());
                int currentStock = pos != null && pos.getOnHandQuantity() != null ? pos.getOnHandQuantity() : 0;
                Integer reorderPoint = pos != null && pos.getReorderPoint() != null
                        ? pos.getReorderPoint() : article.getReorderPoint();
                Integer optimalLevel = pos != null && pos.getOptimalStockLevel() != null
                        ? pos.getOptimalStockLevel() : article.getOptimalStockLevel();
                return new Object[]{article, currentStock, reorderPoint, optimalLevel};
            })
            .filter(arr -> {
                int currentStock = (int) arr[1];
                Integer reorderPoint = (Integer) arr[2];
                return currentStock == 0 || (reorderPoint != null && currentStock <= reorderPoint);
            })
            .map(arr -> {
                Articles article = (Articles) arr[0];
                int currentStock = (int) arr[1];
                Integer reorderPoint = (Integer) arr[2];
                Integer optimalLevel = (Integer) arr[3];
                String urgency;
                Integer recommendedQty;
                Integer daysRemaining;

                if (currentStock == 0) {
                    urgency = "CRITICAL";
                    recommendedQty = optimalLevel != null ? optimalLevel : 20;
                    daysRemaining = 0;
                } else if (currentStock <= (reorderPoint != null ? reorderPoint / 2 : 5)) {
                    urgency = "HIGH";
                    recommendedQty = Math.max(0, (optimalLevel != null ? optimalLevel : 20) - currentStock);
                    daysRemaining = article.getAverageMonthlySales() != null && article.getAverageMonthlySales() > 0 ?
                        (int) ((currentStock / article.getAverageMonthlySales()) * 30) : 0;
                } else {
                    urgency = "MEDIUM";
                    recommendedQty = Math.max(0, (optimalLevel != null ? optimalLevel : 20) - currentStock);
                    daysRemaining = article.getAverageMonthlySales() != null && article.getAverageMonthlySales() > 0 ?
                        (int) ((currentStock / article.getAverageMonthlySales()) * 30) : 0;
                }

                return new StockAlertDto(
                    article.getId(),
                    article.getCommercialName(),
                    article.getCategory(),
                    currentStock,
                    reorderPoint,
                    recommendedQty,
                    urgency,
                    article.getAverageMonthlySales(),
                    daysRemaining
                );
            })
            .sorted(Comparator.comparing(StockAlertDto::getUrgency)
                .thenComparing(StockAlertDto::getCurrentStock))
            .collect(Collectors.toList());
    }
    
    /**
     * Articles en rupture de stock
     */
    public List<StockAlertDto> getOutOfStockItems() {
        return getStockAlerts().stream()
            .filter(alert -> alert.getCurrentStock() == 0)
            .collect(Collectors.toList());
    }
    
    /**
     * Articles en stock faible
     */
    public List<StockAlertDto> getLowStockItems() {
        return getStockAlerts().stream()
            .filter(alert -> alert.getCurrentStock() > 0)
            .collect(Collectors.toList());
    }
}
