package com.optimize.elykia.core.entity.tontine;

import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TontineMemberOpenDeliveryTest {

    @Test
    void currentDeliveryIsTheNewestOpenOneEvenIfTheCancelledRowWasAddedFirst() {
        TontineMember member = new TontineMember();
        TontineDelivery cancelled = delivery(1L, TontineDeliveryOrderStatus.CANCELLED);
        TontineDelivery open = delivery(2L, TontineDeliveryOrderStatus.OPEN);
        member.setDelivery(cancelled);
        member.setDelivery(open);

        assertEquals(2L, member.getDelivery().getId());
    }

    @Test
    void cancelledDeliveryAloneIsNotTheCurrentOrder() {
        TontineMember member = new TontineMember();
        member.setDelivery(delivery(1L, TontineDeliveryOrderStatus.CANCELLED));

        assertNull(member.getDelivery());
    }

    private static TontineDelivery delivery(long id, TontineDeliveryOrderStatus status) {
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(id);
        delivery.setOrderStatus(status);
        return delivery;
    }
}
