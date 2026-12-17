package com.optimize.elykia.bootstrap.config;

import com.optimize.common.securities.config.ClusterInitLock;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserPermissionService;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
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
 * Crée les permissions Finance et les accorde aux profils par défaut.
 * La réception au guichet reste au secrétaire. La clôture d'agence du secrétaire
 * et la réception au guichet du gestionnaire s'accordent une par une.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class FinancePermissionsInit implements ApplicationListener<ApplicationReadyEvent> {

    private final ClusterInitLock clusterInitLock;

    private static final List<String> ALL = List.of(
            UserPermissionConstant.FINANCE_VIEW,
            UserPermissionConstant.FINANCE_VIEW_AGENCY,
            UserPermissionConstant.FINANCE_DEPOSIT_RECEIVE,
            UserPermissionConstant.FINANCE_DEPOSIT_CANCEL,
            UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_EXTENDED,
            UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_UNLIMITED,
            UserPermissionConstant.FINANCE_SESSION_REMITTANCE_RECEIVE,
            UserPermissionConstant.FINANCE_CREDIT_BALANCE_REFUND,
            UserPermissionConstant.FINANCE_EXPENSE_PAY,
            UserPermissionConstant.FINANCE_REMITTANCE_SUBMIT,
            UserPermissionConstant.FINANCE_REMITTANCE_RECEIVE,
            UserPermissionConstant.FINANCE_TREASURY_MOVE,
            UserPermissionConstant.FINANCE_CASH_COUNT,
            UserPermissionConstant.FINANCE_GAP_DECIDE,
            UserPermissionConstant.FINANCE_GAP_WRITE_OFF,
            UserPermissionConstant.FINANCE_DAY_CLOSE,
            UserPermissionConstant.FINANCE_DAY_REGULARIZE,
            UserPermissionConstant.FINANCE_DAY_REOPEN,
            UserPermissionConstant.FINANCE_MONTH_CLOSE,
            UserPermissionConstant.FINANCE_SETTINGS);

    private static final List<String> SECRETARY = List.of(
            UserPermissionConstant.FINANCE_VIEW,
            UserPermissionConstant.FINANCE_VIEW_AGENCY,
            UserPermissionConstant.FINANCE_DEPOSIT_RECEIVE,
            UserPermissionConstant.FINANCE_DEPOSIT_CANCEL,
            UserPermissionConstant.FINANCE_SESSION_REMITTANCE_RECEIVE,
            UserPermissionConstant.FINANCE_EXPENSE_PAY,
            UserPermissionConstant.FINANCE_REMITTANCE_SUBMIT,
            UserPermissionConstant.FINANCE_CASH_COUNT);

    private static final List<String> MANAGER = List.of(
            UserPermissionConstant.FINANCE_VIEW,
            UserPermissionConstant.FINANCE_VIEW_AGENCY,
            UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_EXTENDED,
            UserPermissionConstant.FINANCE_SESSION_REMITTANCE_RECEIVE,
            UserPermissionConstant.FINANCE_CREDIT_BALANCE_REFUND,
            UserPermissionConstant.FINANCE_EXPENSE_PAY,
            UserPermissionConstant.FINANCE_REMITTANCE_RECEIVE,
            UserPermissionConstant.FINANCE_TREASURY_MOVE,
            UserPermissionConstant.FINANCE_CASH_COUNT,
            UserPermissionConstant.FINANCE_GAP_DECIDE,
            UserPermissionConstant.FINANCE_GAP_WRITE_OFF,
            UserPermissionConstant.FINANCE_DAY_CLOSE,
            UserPermissionConstant.FINANCE_DAY_REGULARIZE,
            UserPermissionConstant.FINANCE_DAY_REOPEN,
            UserPermissionConstant.FINANCE_MONTH_CLOSE,
            UserPermissionConstant.FINANCE_SETTINGS);

    /** Le gestionnaire décide toute la finance ; l'administrateur l'aide, et seul lui annule sans limite de délai. */
    private static final List<String> ADMIN = List.of(
            UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_UNLIMITED);

    /** À incrémenter quand la liste des permissions par défaut change : elles ne sont accordées qu'une fois par version. */
    private static final String GRANT_VERSION = "2";
    private static final String GRANT_MARKER = "FINANCE_PERMISSIONS_GRANTED_VERSION";

    private final UserService userService;
    private final ParameterService parameters;
    private final UserPermissionService permissions;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        clusterInitLock.run(() -> {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    ALL.forEach(this::ensure);
                    if (GRANT_VERSION.equals(parameters.getValue(GRANT_MARKER))) {
                        // Déjà accordées : un retrait fait à la main n'est pas annulé au redémarrage.
                        return;
                    }
                    grant(List.of("SECRETARY"), SECRETARY);
                    grant(List.of("GESTIONNAIRE", "ADMIN", "SUPER_ADMIN"), MANAGER);
                    grant(List.of("ADMIN", "SUPER_ADMIN"), ADMIN);
                    grant(List.of("CASHIER"), List.of(UserPermissionConstant.FINANCE_VIEW));
                    markGranted();
                });
            } catch (Exception exception) {
                log.warn("Impossible d'accorder les permissions Finance : {}", exception.getMessage());
            }
        });
    }

    private void markGranted() {
        Parameter marker = parameters.findByKey(GRANT_MARKER).orElse(null);
        if (marker == null) {
            marker = new Parameter();
            marker.setKey(GRANT_MARKER);
            marker.setDescription("Version des permissions Finance accordées par défaut");
            marker.setValue(GRANT_VERSION);
            parameters.create(marker);
        } else {
            parameters.update(marker.getId(), GRANT_VERSION, null);
        }
    }

    private void ensure(String permission) {
        if (!permissions.existsByName(permission)) {
            permissions.addDefaultPermissions(Set.of(new UserPermission(permission, true)));
        }
    }

    private void grant(List<String> profiles, List<String> permissionNames) {
        for (String profile : profiles) {
            for (User user : userService.getByUserProfil(profile)) {
                Set<String> owned = user.getPermissions() == null ? Set.of()
                        : user.getPermissions().stream().map(UserPermission::getName).collect(Collectors.toSet());
                for (String permission : permissionNames) {
                    if (!owned.contains(permission)) {
                        userService.addPermission(user.getId(), permission);
                    }
                }
            }
        }
    }
}
