package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockTransferRepository;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/stock")
@RequiredArgsConstructor
public class StockModuleDashboardController {

    private final ArticlesRepository articlesRepository;
    private final WarehouseStockPositionRepository positionRepository;
    private final WarehouseStockTransferRepository transferRepository;

    @GetMapping("/dashboard")
    public ResponseEntity<Response> getDashboard(@RequestParam(defaultValue = "MONTH") String period) {
        long articlesCount = articlesRepository.count();
        long positionsCount = positionRepository.count();
        long transfersCount = transferRepository.count();

        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "stock",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("stock.articles", "Catalogue articles", String.valueOf(articlesCount), "Références globales", "primary", "ROLE_STOREKEEPER"),
                        new NavigationContracts.DashboardKpiDto("stock.positions", "Positions magasin", String.valueOf(positionsCount), "Positions par agence", "accent", "ROLE_STOREKEEPER"),
                        new NavigationContracts.DashboardKpiDto("stock.transfers", "Transferts inter-agences", String.valueOf(transfersCount), "Mouvements enregistrés", "ok", "ROLE_STOREKEEPER_MANAGER")
                ),
                List.of(),
                "Couverture stock magasin",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Catalogue articles", String.valueOf(articlesCount), 100, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Positions magasin actives", String.valueOf(positionsCount), articlesCount > 0 ? (int) Math.min(100, (positionsCount * 100) / articlesCount) : 0, "accent")
                ),
                "Flux logistiques",
                List.of("Fonctionnalité", "Rôle", "Statut"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("requests", "Demandes de sortie", "Sorties vers stock commercial", "Flux", "Actif", "primary", "/stock/request"),
                        new NavigationContracts.DashboardTableRowDto("lots", "Traçabilité des lots", "Suivi Réception → FIFO → Liquidation", "Audit", "Actif", "ok", "/stock/lot-traceability"),
                        new NavigationContracts.DashboardTableRowDto("transfers", "Transferts inter-agences", "Rééquilibrage multi-agences", "Logistique", "Actif", "accent", "/stock/transfers")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(dto));
    }
}
