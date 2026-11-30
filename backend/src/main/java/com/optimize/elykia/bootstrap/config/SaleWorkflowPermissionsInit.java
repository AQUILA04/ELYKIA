package com.optimize.elykia.bootstrap.config;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Accorde les décisions de vente et les promesses de paiement aux profils qui les portent déjà :
 * gestionnaire et administrateurs décident ; le chef de recouvrement enregistre les promesses.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SaleWorkflowPermissionsInit implements ApplicationListener<ApplicationReadyEvent> {

    private static final List<String> MANAGERS = List.of("GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");
    private static final List<String> REQUESTERS = List.of("CASHIER", "SECRETARY", "GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");
    private static final List<String> RECOVERY = List.of("RECOVERY_MANAGER", "GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");

    private final UserService userService;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                grant(MANAGERS, UserPermissionConstant.SALE_DISCOUNT_APPROVE);
                grant(MANAGERS, UserPermissionConstant.SALE_CANCEL_APPROVE);
                grant(MANAGERS, UserPermissionConstant.SALE_SYNC_DISPUTE);
                grant(REQUESTERS, UserPermissionConstant.SALE_CANCEL_REQUEST);
                grant(RECOVERY, UserPermissionConstant.RECOVERY_PROMISE);
                grant(MANAGERS, UserPermissionConstant.SALE_DAY_CLOSE);
                grant(List.of("ADMIN", "SUPER_ADMIN"), UserPermissionConstant.SALE_DAY_REOPEN);
                grant(List.of("ADMIN", "SUPER_ADMIN"), UserPermissionConstant.SALE_DAY_REGULARIZE);
            });
        } catch (Exception exception) {
            log.warn("Impossible d'accorder les permissions de vente : {}", exception.getMessage());
        }
    }

    private void grant(List<String> profiles, String permission) {
        for (String profile : profiles) {
            for (User user : userService.getByUserProfil(profile)) {
                Set<String> owned = user.getPermissions() == null ? Set.of()
                        : user.getPermissions().stream().map(UserPermission::getName).collect(Collectors.toSet());
                if (!owned.contains(permission)) {
                    userService.addPermission(user.getId(), permission);
                }
            }
        }
    }
}
