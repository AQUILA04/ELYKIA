package com.optimize.elykia.core.util;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TontineDeliveryCommercialTest {

    @Test
    void prefersDeliveryCommercialOverClientCollectors() {
        TontineDelivery delivery = delivery("COM011", "COM011", "COM009");
        assertEquals("COM011", TontineDeliveryCommercial.of(delivery));
        assertEquals("COM011", TontineDeliveryCommercial.require(delivery));
    }

    @Test
    void fallsBackToTontineCollectorWhenDeliveryCommercialIsBlank() {
        TontineDelivery delivery = delivery("  ", "COM011", "COM009");
        assertEquals("COM011", TontineDeliveryCommercial.of(delivery));
    }

    @Test
    void fallsBackToCreditCollectorOnlyWhenTontineCommercialsAreBlank() {
        TontineDelivery delivery = delivery(null, " ", "COM009");
        assertEquals("COM009", TontineDeliveryCommercial.of(delivery));
    }

    @Test
    void requireRejectsADeliveryWithoutAnyCommercial() {
        TontineDelivery delivery = delivery(null, null, null);
        assertNull(TontineDeliveryCommercial.of(delivery));
        assertThrows(CustomValidationException.class, () -> TontineDeliveryCommercial.require(delivery));
    }

    private static TontineDelivery delivery(String commercialUsername, String tontineCollector, String collector) {
        Client client = new Client();
        client.setTontineCollector(tontineCollector);
        client.setCollector(collector);
        TontineMember member = new TontineMember();
        member.setClient(client);
        TontineDelivery delivery = new TontineDelivery();
        delivery.setTontineMember(member);
        delivery.setCommercialUsername(commercialUsername);
        return delivery;
    }
}
