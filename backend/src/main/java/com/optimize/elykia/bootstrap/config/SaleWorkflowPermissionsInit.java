package com.optimize.elykia.bootstrap.config;

import com.optimize.common.securities.config.ClusterInitLock;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserPermissionService;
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
 * La remise caisse et la clôture du jour restent nominatives pour le caissier et le secrétaire :
 * elles leur sont accordées une par une depuis la gestion des utilisateurs.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SaleWorkflowPermissionsInit implements ApplicationListener<ApplicationReadyEvent> {

    private final ClusterInitLock clusterInitLock;

    private static final List<String> MANAGERS = List.of("GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");
    private static final List<String> REQUESTERS = List.of("CASHIER", "SECRETARY", "GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");
    private static final List<String> RECOVERY = List.of("RECOVERY_MANAGER", "GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");

    private static final List<String> ENTRY = List.of("SECRETARY", "GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");

    private static final List<String> ALL = List.of(
            UserPermissionConstant.CASH_SALE_DISCOUNT,
            UserPermissionConstant.SALE_CANCEL_APPROVE,
            UserPermissionConstant.SALE_SETTINGS,
            UserPermissionConstant.SALE_CANCEL_REQUEST,
            UserPermissionConstant.RECOVERY_PROMISE,
            UserPermissionConstant.RECOVERY_ENTRY_FOR_OTHERS,
            UserPermissionConstant.SALE_DAY_CLOSE,
            UserPermissionConstant.SALE_DAY_REOPEN,
            UserPermissionConstant.SALE_DAY_REGULARIZE,
            UserPermissionConstant.SALE_SYNC_DISPUTE);

    private final UserService userService;
    private final UserPermissionService permissions;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        clusterInitLock.run(() -> {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    // Aucune migration ne les crée : sans cela, la première attribution échoue et tout est annulé.
                    ALL.forEach(this::ensure);
                    grant(MANAGERS, UserPermissionConstant.CASH_SALE_DISCOUNT);
                    grant(MANAGERS, UserPermissionConstant.SALE_CANCEL_APPROVE);
                    grant(MANAGERS, UserPermissionConstant.SALE_SETTINGS);
                    grant(REQUESTERS, UserPermissionConstant.SALE_CANCEL_REQUEST);
                    grant(RECOVERY, UserPermissionConstant.RECOVERY_PROMISE);
                    grant(ENTRY, UserPermissionConstant.RECOVERY_ENTRY_FOR_OTHERS);
                    grant(MANAGERS, UserPermissionConstant.SALE_DAY_CLOSE);
                    grant(List.of("ADMIN", "SUPER_ADMIN"), UserPermissionConstant.SALE_DAY_REOPEN);
                    grant(List.of("ADMIN", "SUPER_ADMIN"), UserPermissionConstant.SALE_DAY_REGULARIZE);
                });
            } catch (Exception exception) {
                log.warn("Impossible d'accorder les permissions de vente : {}", exception.getMessage());
            }
        });
    }

    private void ensure(String permission) {
        if (!permissions.existsByName(permission)) {
            permissions.addDefaultPermissions(Set.of(new UserPermission(permission, true)));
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
