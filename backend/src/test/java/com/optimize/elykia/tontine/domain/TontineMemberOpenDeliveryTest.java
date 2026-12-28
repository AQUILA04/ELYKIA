package com.optimize.elykia.tontine.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TontineMemberOpenDeliveryTest {

    @Test
    void cancelledOrderDoesNotBlockANewOrder() {
        TontineMember member = new TontineMember();
        TontineDelivery cancelled = new TontineDelivery();
        cancelled.setId(10L);
        cancelled.setOrderStatus(TontineDeliveryOrderStatus.CANCELLED);
        TontineDelivery open = new TontineDelivery();
        open.setId(11L);
        open.setOrderStatus(TontineDeliveryOrderStatus.OPEN);

        member.setDelivery(cancelled);
        assertNull(member.getDelivery());

        member.setDelivery(open);
        assertEquals(11L, member.getDelivery().getId());
    }
}
