package com.optimize.elykia.bootstrap.config;

import com.optimize.common.securities.config.ClusterInitLock;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserPermissionService;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SaleWorkflowPermissionsInitTest {

    @Test
    @SuppressWarnings("unchecked")
    void createsTheSalePermissionsBeforeGrantingThem() {
        ClusterInitLock lock = mock(ClusterInitLock.class);
        doAnswer(inv -> {
            inv.<Runnable>getArgument(0).run();
            return null;
        }).when(lock).run(any());
        TransactionTemplate transaction = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            inv.<Consumer<Object>>getArgument(0).accept(null);
            return null;
        }).when(transaction).executeWithoutResult(any());
        UserService users = mock(UserService.class);
        UserPermissionService permissions = mock(UserPermissionService.class);
        User manager = mock(User.class);
        when(manager.getId()).thenReturn(7L);
        when(users.getByUserProfil("GESTIONNAIRE")).thenReturn(List.of(manager));

        new SaleWorkflowPermissionsInit(lock, users, permissions, transaction)
                .onApplicationEvent(mock(ApplicationReadyEvent.class));

        var order = inOrder(permissions, users);
        order.verify(permissions, atLeastOnce()).addDefaultPermissions(any());
        order.verify(users).addPermission(7L, UserPermissionConstant.CASH_SALE_DISCOUNT);
        verify(users).addPermission(7L, UserPermissionConstant.SALE_DAY_CLOSE);
    }
}
