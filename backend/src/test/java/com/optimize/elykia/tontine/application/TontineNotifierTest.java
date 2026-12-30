package com.optimize.elykia.tontine.application;

import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.elykia.notification.api.AppNotificationType;
import com.optimize.elykia.tontine.domain.TontinePack;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class TontineNotifierTest {

    private final AppNotificationFacade facade = mock(AppNotificationFacade.class);
    private final TontineNotifier notifier = new TontineNotifier(facade);

    @Test
    void quotaIsSignalledFromNinetyPercent() {
        notifier.quotaLevel(pack(8, 10));
        verifyNoInteractions(facade);

        notifier.quotaLevel(pack(9, 10));
        verify(facade).notifyTontine(eq(AppNotificationType.TONTINE_PACK), eq(7L), eq("QUOTA_90"), anyString(),
                anyString(), anyString(), isNull());

        notifier.quotaLevel(pack(10, 10));
        verify(facade).notifyTontine(eq(AppNotificationType.TONTINE_PACK), eq(7L), eq("QUOTA_100"), any(), any(),
                any(), isNull());
    }

    private static TontinePack pack(int enrolled, int quota) {
        TontinePack pack = new TontinePack();
        pack.setId(7L);
        pack.setName("Fête");
        pack.setQuota(quota);
        pack.setEnrolledCount(enrolled);
        return pack;
    }
}
