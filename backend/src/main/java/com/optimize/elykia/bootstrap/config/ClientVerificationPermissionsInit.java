package com.optimize.elykia.bootstrap.config;

import com.optimize.common.securities.config.ClusterInitLock;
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
 * Accorde {@code ROLE_VERIFY_CLIENT} aux profils autorisés à vérifier les nouveaux clients :
 * secrétaire au quotidien, gestionnaire, admin et super-admin en appui direct.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ClientVerificationPermissionsInit implements ApplicationListener<ApplicationReadyEvent> {

    private static final List<String> VERIFIER_PROFILES =
            List.of("SECRETARY", "GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");

    private final ClusterInitLock clusterInitLock;
    private final UserService userService;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        clusterInitLock.run(() -> {
            try {
                transactionTemplate.executeWithoutResult(status -> grant(VERIFIER_PROFILES, UserPermissionConstant.VERIFY_CLIENT));
            } catch (Exception exception) {
                log.warn("Impossible d'accorder la permission ROLE_VERIFY_CLIENT : {}", exception.getMessage());
            }
        });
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
