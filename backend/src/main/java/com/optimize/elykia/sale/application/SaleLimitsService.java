package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.CommercialSaleLimit;
import com.optimize.elykia.sale.infrastructure.persistence.CommercialSaleLimitRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Plafond d'encours par commercial (configuration par commercial) et règle « distribution par commande uniquement ».
 * Le plafond client reste celui de l'adhésion ({@code AdhesionCreditPort}).
 */
@Service
public class SaleLimitsService {

    public record CommercialLimitView(String commercialUsername, double maxOutstanding, double outstanding,
                                      String note, String updatedBy, LocalDateTime updatedAt) {
    }

    private final CommercialSaleLimitRepository limits;
    private final CreditRepository credits;
    private final UserService users;

    public SaleLimitsService(CommercialSaleLimitRepository limits, CreditRepository credits, UserService users) {
        this.limits = limits;
        this.credits = credits;
        this.users = users;
    }

    /** Refuse une vente qui ferait dépasser au commercial son plafond d'encours (s'il en a un). */
    @Transactional(readOnly = true)
    public void assertWithinCommercialLimit(String commercial, double newSaleRemaining) {
        if (!StringUtils.hasText(commercial) || newSaleRemaining <= 0) {
            return;
        }
        limits.findByCommercialUsernameIgnoreCase(commercial).ifPresent(limit -> {
            double outstanding = outstanding(commercial);
            double max = limit.getMaxOutstanding() != null ? limit.getMaxOutstanding() : 0.0;
            if (outstanding + newSaleRemaining > max + 0.5) {
                throw new CustomValidationException(String.format(
                        "Plafond d'encours du commercial dépassé : %,.0f F en cours + %,.0f F demandés > %,.0f F autorisés.",
                        outstanding, newSaleRemaining, max));
            }
        });
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.SALE_SETTINGS + "')")
    public List<CommercialLimitView> list() {
        return limits.findAllByOrderByCommercialUsernameAsc().stream().map(this::toView).toList();
    }

    @Transactional
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.SALE_SETTINGS + "')")
    public CommercialLimitView upsert(String commercial, Double maxOutstanding, String note) {
        if (!StringUtils.hasText(commercial)) {
            throw new CustomValidationException("Indiquez le commercial.");
        }
        if (maxOutstanding == null || maxOutstanding <= 0) {
            throw new CustomValidationException("Le plafond doit être supérieur à zéro.");
        }
        CommercialSaleLimit limit = limits.findByCommercialUsernameIgnoreCase(commercial.trim())
                .orElseGet(CommercialSaleLimit::new);
        limit.setCommercialUsername(commercial.trim());
        limit.setMaxOutstanding(maxOutstanding);
        limit.setNote(StringUtils.hasText(note) ? note.trim() : null);
        limit.setUpdatedBy(currentUsername());
        limit.setUpdatedAt(LocalDateTime.now());
        return toView(limits.save(limit));
    }

    @Transactional
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.SALE_SETTINGS + "')")
    public void remove(String commercial) {
        limits.findByCommercialUsernameIgnoreCase(commercial).ifPresent(limits::delete);
    }

    private CommercialLimitView toView(CommercialSaleLimit limit) {
        return new CommercialLimitView(limit.getCommercialUsername(),
                limit.getMaxOutstanding() != null ? limit.getMaxOutstanding() : 0.0,
                outstanding(limit.getCommercialUsername()), limit.getNote(), limit.getUpdatedBy(), limit.getUpdatedAt());
    }

    private double outstanding(String commercial) {
        Double value = credits.sumOutstandingByCollector(commercial);
        return value != null ? value : 0.0;
    }

    private String currentUsername() {
        User user = users.getCurrentUser();
        return user != null ? user.getUsername() : null;
    }
}
