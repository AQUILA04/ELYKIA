package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.application.SaleLimitsService;
import com.optimize.elykia.sale.application.SaleSettings;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;

/**
 * Paramètres des ventes en lecture (écran Paramètres, instantané mobile) et plafonds d'encours par commercial.
 * La modification des paramètres passe par l'administration des paramètres.
 */
@RestController
@RequestMapping("/api/v2/sales/settings")
@CrossOrigin
public class SaleSettingsController {

    public record SaleSettingsView(boolean distributionOrderOnly, String orderStockReservation,
                                   boolean mixedPaymentAllowed, Set<String> paymentModes,
                                   double discountMaxPercent, boolean allowBelowCost,
                                   boolean customerExchangeEnabled, LocalTime dayCloseTime,
                                   int maxRecoveryDays) {
    }

    public record LimitBody(Double maxOutstanding, String note) {
    }

    private final SaleSettings settings;
    private final SaleLimitsService limits;

    public SaleSettingsController(SaleSettings settings, SaleLimitsService limits) {
        this.settings = settings;
        this.limits = limits;
    }

    @GetMapping
    public ResponseEntity<SaleSettingsView> read() {
        return ResponseEntity.ok(new SaleSettingsView(
                settings.distributionOrderOnly(),
                settings.orderReservation().name(),
                settings.mixedPaymentAllowed(),
                settings.paymentModes(),
                settings.discountMaxPercent(),
                settings.allowBelowCost(),
                settings.customerExchangeEnabled(),
                settings.dayCloseTime(),
                com.optimize.elykia.sale.application.DistributionTerms.MAX_RECOVERY_DAYS));
    }

    @GetMapping("/commercial-limits")
    public ResponseEntity<List<SaleLimitsService.CommercialLimitView>> commercialLimits() {
        return ResponseEntity.ok(limits.list());
    }

    @PutMapping("/commercial-limits/{commercial}")
    public ResponseEntity<SaleLimitsService.CommercialLimitView> saveLimit(
            @PathVariable String commercial, @RequestBody LimitBody body) {
        return ResponseEntity.ok(limits.upsert(commercial, body != null ? body.maxOutstanding() : null,
                body != null ? body.note() : null));
    }

    @DeleteMapping("/commercial-limits/{commercial}")
    public ResponseEntity<Void> removeLimit(@PathVariable String commercial) {
        limits.remove(commercial);
        return ResponseEntity.noContent().build();
    }
}
