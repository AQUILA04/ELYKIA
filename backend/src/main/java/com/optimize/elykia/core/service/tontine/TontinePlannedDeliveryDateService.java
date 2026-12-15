package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.dto.TontineDeliveryDto;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryPlannedDateChange;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.repository.TontineDeliveryPlannedDateChangeRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.util.UserPermissionConstant;
import com.optimize.elykia.core.util.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Change uniquement la date de livraison prévue. Les lignes, les montants
 * et les demandes de stock ne sont pas relus.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TontinePlannedDeliveryDateService {

    private final TontineDeliveryRepository deliveryRepository;
    private final TontineDeliveryPlannedDateChangeRepository changeRepository;
    private final TontineDeliveryService deliveryService;
    private final UserService userService;
    private final BusinessCalendar businessCalendar;

    @Transactional
    public TontineDeliveryDto change(Long deliveryId, LocalDate plannedDeliveryDate) {
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        assertAllowed(delivery);
        TontineMember member = delivery.getTontineMember();
        TontinePlannedDateRules.assertEditable(
                delivery.getOrderStatus(),
                member != null ? member.getDeliveryStatus() : null);
        TontineDeliveryDates.requireOrderDate(plannedDeliveryDate, businessCalendar.today());
        LocalDate previous = delivery.getPlannedDeliveryDate();
        if (Objects.equals(previous, plannedDeliveryDate)) {
            return deliveryService.toDto(delivery);
        }
        User user = userService.getCurrentUser();
        String username = user != null && user.getUsername() != null ? user.getUsername() : "system";
        delivery.setPlannedDeliveryDate(plannedDeliveryDate);
        TontineDeliveryPlannedDateChange change = new TontineDeliveryPlannedDateChange();
        change.setDeliveryId(delivery.getId());
        change.setPreviousDate(previous);
        change.setNewDate(plannedDeliveryDate);
        change.setChangedBy(username);
        changeRepository.save(change);
        log.info("Planned delivery date of {} changed from {} to {} by {}.",
                delivery.getReference(), previous, plannedDeliveryDate, username);
        return deliveryService.toDto(deliveryRepository.save(delivery));
    }

    private void assertAllowed(TontineDelivery delivery) {
        User user = userService.getCurrentUser();
        boolean allowed = hasPermission(user, UserPermissionConstant.CHANGE_TONTINE_PLANNED_DATE)
                || (user != null && (user.is(UserProfilConstant.ADMIN) || user.is(UserProfilConstant.SU)));
        if (!allowed) {
            throw new CustomValidationException("Vous n'avez pas le droit de modifier cette date de livraison.");
        }
        if (user != null && user.is(UserProfilConstant.PROMOTER)
                && !user.is(UserProfilConstant.GESTIONNAIRE)
                && !user.is(UserProfilConstant.SECRETARY)
                && !user.is(UserProfilConstant.ADMIN)
                && !user.is(UserProfilConstant.SU)) {
            String commercial = delivery.getCommercialUsername();
            if (commercial == null || !commercial.trim().equalsIgnoreCase(user.getUsername())) {
                throw new CustomValidationException("Cette commande n'est pas dans votre portefeuille tontine.");
            }
        }
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream().map(UserPermission::getName).anyMatch(permission::equals);
    }
}
