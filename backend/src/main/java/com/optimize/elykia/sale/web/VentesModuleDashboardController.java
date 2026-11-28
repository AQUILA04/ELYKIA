package com.optimize.elykia.sale.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.sale.application.CreditLateService;
import com.optimize.elykia.sale.application.SaleNavigationProvider;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRecoveryQueryRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.CreditLateSummaryDTO;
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

import java.time.LocalDate;
import java.util.List;

/**
 * Tableau de bord Ventes & Recouvrement : ventes de la période, retards, portefeuille en cours.
 * Un commercial ne voit que son portefeuille ; un profil à vue globale voit toutes les ventes.
 */
@RestController
@RequestMapping("/api/v1/ventes")
@RequiredArgsConstructor
public class VentesModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_CONSULT_CREDIT',"
            + "'ROLE_DEBT_MANAGEMENT',"
            + "'ROLE_GESTIONNAIRE',"
            + "'ROLE_PROMOTER',"
            + "'ROLE_RATTRAPAGE',"
            + "'ROLE_RECOVERY_MANAGER',"
            + "'ROLE_STOREKEEPER')";

    private static final String CREDIT = "ROLE_CONSULT_CREDIT";
    private static final List<String> SOLD_STATUSES = List.of("INPROGRESS", "SETTLED");

    private final CreditRepository creditRepository;
    private final CreditRecoveryQueryRepository creditRecoveryQueryRepository;
    private final CreditLateService creditLateService;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        NavigationContracts.NavigationUserContext context = ModuleDashboardAccess.contextOf(authentication);
        String commercial = SaleNavigationProvider.resolveCommercialScope(context);

        LocalDate today = ModuleDashboardBuilder.today();
        LocalDate start = dashboardPeriod.startDate(today);
        Double sold = commercial == null
                ? creditRepository.sumByBeginDateGreaterThanEqualAndBeginDateLessThanEqual(start, today, SOLD_STATUSES)
                : creditRepository.sumByBeginDateGreaterThanEqualAndBeginDateLessThanEqualAndCollector(start, today, commercial, SOLD_STATUSES);
        long inProgress = creditRecoveryQueryRepository.countEnabledInProgress(commercial);
        CreditLateSummaryDTO late = creditLateService.getSummary(commercial, null, null);
        long lateCount = late.getTotalLate();

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("ventes", dashboardPeriod)
                .kpi("sold", "Ventes " + dashboardPeriod.label(), ModuleDashboardBuilder.amount(sold),
                        "Crédits démarrés sur la période", "primary", CREDIT)
                .kpi("late", "Crédits en retard", ModuleDashboardBuilder.count(lateCount),
                        ModuleDashboardBuilder.amount(late.getTotalAmountRemaining()) + " à recouvrer",
                        lateCount > 0 ? "late" : "ok", CREDIT)
                .kpi("in-progress", "Crédits en cours", ModuleDashboardBuilder.count(inProgress),
                        commercial == null ? "Tout le portefeuille" : "Votre portefeuille", "accent", CREDIT)
                .kpi("late-rate", "Part en retard", ModuleDashboardBuilder.ratio(lateCount, inProgress) + " %",
                        "Retards / crédits en cours", lateCount > 0 ? "late" : "ok", CREDIT)
                .attentionIfAny("late", NavigationContracts.AttentionSeverity.LATE, "Crédits en retard",
                        lateCount + " dossier(s), " + ModuleDashboardBuilder.amount(late.getTotalAmountRemaining())
                                + " restant à recouvrer.",
                        lateCount, "/credit/late", "Voir les retards")
                .panel("Retards par type")
                .panelRow("Retard de délai", late.getTotalDelai(), lateCount, "late")
                .panelRow("Retard d'échéance", late.getTotalEcheance(), lateCount, "warn")
                .table("Accès rapides")
                .link("late", "Retards", "Dossiers en retard de recouvrement", "/credit/late")
                .link("echeance", "Échéances", "Échéances du jour et à venir", "/credit/echeance")
                .link("recouvrements", "Recouvrements", "Encaissements et historique", "/credit/recouvrements")
                .link("carnet", "Écarts de carnet", "Contrôles et décisions d'écarts", "/carnet-ecarts")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(
                ModuleDashboardAccess.restrictToCaller(dto, authentication, commercial != null)));
    }
}
