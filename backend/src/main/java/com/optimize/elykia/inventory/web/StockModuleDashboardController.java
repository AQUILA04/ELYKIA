package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.inventory.domain.WarehouseTransferStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockTransferRepository;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.EnumSet;

/**
 * Tableau de bord Stock & Logistique : ruptures, positions sous le seuil de réapprovisionnement,
 * transferts inter-agences en cours et reçus sur la période. Les demandes de sortie et retours
 * à traiter arrivent par les points d'attention (module stock commercial).
 */
@RestController
@RequestMapping("/api/v1/stock")
@RequiredArgsConstructor
public class StockModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_EDIT_ARTICLE',"
            + "'ROLE_INTER_AGENCY_STOCK_TRANSFER',"
            + "'ROLE_REPORT',"
            + "'ROLE_STOCK_MANAGEMENT',"
            + "'ROLE_STOREKEEPER',"
            + "'ROLE_STOREKEEPER_MANAGER')";

    private static final EnumSet<WarehouseTransferStatus> OPEN_TRANSFERS = EnumSet.of(
            WarehouseTransferStatus.CREATED, WarehouseTransferStatus.VALIDATED, WarehouseTransferStatus.SHIPPED);

    private final WarehouseStockPositionRepository positionRepository;
    private final WarehouseStockTransferRepository transferRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        long outOfStock = positionRepository.countOutOfStock();
        long belowReorder = positionRepository.countAtOrBelowReorderPoint();
        long positions = positionRepository.count();
        long openTransfers = transferRepository.countByStatusIn(OPEN_TRANSFERS);
        long received = transferRepository.countByStatusAndReceivedAtGreaterThanEqual(
                WarehouseTransferStatus.RECEIVED, dashboardPeriod.startDateTime(ModuleDashboardBuilder.today()));

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("stock", dashboardPeriod)
                .kpi("out-of-stock", "Ruptures", ModuleDashboardBuilder.count(outOfStock),
                        "Positions magasin à zéro", outOfStock > 0 ? "late" : "ok", null)
                .kpi("below-reorder", "Sous le seuil", ModuleDashboardBuilder.count(belowReorder),
                        "À réapprovisionner", belowReorder > 0 ? "late" : "ok", null)
                .kpi("open-transfers", "Transferts en cours", ModuleDashboardBuilder.count(openTransfers),
                        "Créés, validés ou expédiés", "primary", null)
                .kpi("received", "Transferts reçus", ModuleDashboardBuilder.count(received),
                        "Réceptionnés " + dashboardPeriod.label(), "accent", null)
                .attentionIfAny("out-of-stock", NavigationContracts.AttentionSeverity.LATE, "Articles en rupture",
                        outOfStock + " position(s) magasin à zéro.", outOfStock, "/stock/lot-traceability", "Voir le stock")
                .attentionIfAny("below-reorder", NavigationContracts.AttentionSeverity.WARN, "Stock sous le seuil",
                        belowReorder + " position(s) à réapprovisionner.", belowReorder, "/stock/receptions", "Réapprovisionner")
                .panel("État des positions magasin")
                .panelRow("En rupture", outOfStock, positions, "late")
                .panelRow("Sous le seuil", belowReorder, positions, "warn")
                .panelRow("Stock suffisant", Math.max(0, positions - outOfStock - belowReorder), positions, "ok")
                .table("Accès rapides")
                .link("requests", "Demandes de sortie", "Sorties vers le stock commercial", "/stock/request")
                .link("receptions", "Historique entrées", "Réceptions magasin", "/stock/receptions")
                .link("lots", "Traçabilité des lots", "Réception, FIFO et liquidation", "/stock/lot-traceability")
                .link("transfers", "Transferts inter-agences", "Rééquilibrage entre agences", "/stock/transfers")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
