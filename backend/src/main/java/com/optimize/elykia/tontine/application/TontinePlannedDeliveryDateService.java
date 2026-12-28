package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus;
import com.optimize.elykia.tontine.domain.TontineDeliveryPlannedDateChange;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryPlannedDateChangeRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.web.dto.TontineDeliveryDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** Change uniquement la date de livraison prévue. Les lignes et les montants restent inchangés. */
@Service
@RequiredArgsConstructor
@Slf4j
public class TontinePlannedDeliveryDateService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Lome");

    private final TontineDeliveryRepository deliveryRepository;
    private final TontineDeliveryPlannedDateChangeRepository changeRepository;
    private final TontineDeliveryService deliveryService;
    private final UserService userService;
    private final Clock clock;

    @Transactional
    public TontineDeliveryDto change(Long deliveryId, LocalDate plannedDeliveryDate) {
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        assertAllowed(delivery);
        if (delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException("Cette commande est annulée : la date ne peut plus changer.");
        }
        TontineMember member = delivery.getTontineMember();
        if (member != null && member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED) {
            throw new CustomValidationException("Une commande déjà remise ne change plus de date prévue.");
        }
        if (plannedDeliveryDate == null) {
            throw new CustomValidationException("La date de livraison prévue est obligatoire.");
        }
        LocalDate today = LocalDate.now(clock.withZone(BUSINESS_ZONE));
        if (plannedDeliveryDate.isBefore(today)) {
            throw new CustomValidationException("La date de livraison prévue ne peut pas être dans le passé.");
        }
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
        log.info("Date prévue de {} changée de {} à {} par {}.",
                delivery.getReference(), previous, plannedDeliveryDate, username);
        return deliveryService.toDto(deliveryRepository.save(delivery));
    }

    private void assertAllowed(TontineDelivery delivery) {
        User user = userService.getCurrentUser();
        boolean allowed = hasPermission(user, UserPermissionConstant.CHANGE_TONTINE_PLANNED_DATE)
                || hasPermission(user, UserPermissionConstant.ADMIN);
        if (!allowed) {
            throw new CustomValidationException("Vous n'avez pas le droit de modifier cette date de livraison.");
        }
        if (user != null && hasPermission(user, "ROLE_PROMOTER")
                && !hasPermission(user, UserPermissionConstant.ADMIN)
                && !hasPermission(user, "ROLE_GESTIONNAIRE")
                && !hasPermission(user, "ROLE_SECRETARY")) {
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
