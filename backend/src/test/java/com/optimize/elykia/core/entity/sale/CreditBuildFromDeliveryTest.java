package com.optimize.elykia.core.entity.sale;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.enumaration.OperationType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreditBuildFromDeliveryTest {

    @Test
    void buildFromDelivery_setsCollectorToTheTontineCommercialWhenItDiffersFromTheCreditCollector() {
        Client client = new Client();
        client.setId(12L);
        client.setCollector("COM009");
        client.setTontineCollector("COM011");

        TontineMember member = new TontineMember();
        member.setClient(client);

        Articles article = new Articles();
        article.setId(3L);
        article.setPurchasePrice(1_000.0);

        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(article);
        item.setQuantity(2);
        item.setUnitPrice(5_000.0);

        TontineDelivery delivery = new TontineDelivery();
        delivery.setTontineMember(member);
        delivery.setCommercialUsername("COM011");
        delivery.setTotalAmount(10_000.0);
        delivery.addItem(item);

        Credit credit = Credit.buildFromDelivery(delivery);

        assertEquals(OperationType.TONTINE, credit.getType());
        assertEquals("COM011", credit.getCollector());
        assertEquals(client, credit.getClient());
        assertEquals(1, credit.getArticles().size());
    }
}
