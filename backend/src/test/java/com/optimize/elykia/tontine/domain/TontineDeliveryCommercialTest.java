package com.optimize.elykia.tontine.domain;

import com.optimize.elykia.client.entity.Client;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TontineDeliveryCommercialTest {

    @Test
    void orderKeepsItsOwnCommercialBeforeTheClientAssignments() {
        Client client = new Client();
        client.setCollector("COM-CREDIT");
        client.setTontineCollector("COM-TONTINE");
        TontineDelivery delivery = new TontineDelivery();
        delivery.setCommercialUsername("COM-ORDER");
        TontineMember member = new TontineMember();
        member.setClient(client);
        delivery.setTontineMember(member);

        assertEquals("COM-ORDER", TontineDeliveryCommercial.of(delivery));
    }

    @Test
    void tontineCollectorWinsWhenTheOrderHasNoCommercial() {
        Client client = new Client();
        client.setCollector("COM-CREDIT");
        client.setTontineCollector("COM-TONTINE");

        assertEquals("COM-TONTINE", TontineDeliveryCommercial.of(client));
    }

    @Test
    void creditCollectorIsUsedOnlyWhenTontineCollectorIsEmpty() {
        Client client = new Client();
        client.setCollector("COM-CREDIT");

        assertEquals("COM-CREDIT", TontineDeliveryCommercial.of(client));
        assertNull(TontineDeliveryCommercial.of((Client) null));
    }
}
