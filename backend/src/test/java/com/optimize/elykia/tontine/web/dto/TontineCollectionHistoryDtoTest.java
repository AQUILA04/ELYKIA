package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMoney;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TontineCollectionHistoryDtoTest {

    @Test
    void historyKeepsTheOrderReferenceWithoutADeliveryProxy() {
        TontineMember member = new TontineMember();
        member.setId(7L);
        TontineCollection collection = new TontineCollection();
        collection.setId(3L);
        collection.setTontineMember(member);
        collection.setAmount(TontineMoney.of(1500d));
        collection.setCollectionDate(LocalDateTime.of(2026, 12, 28, 10, 0));
        collection.setCommercialUsername("COM020");
        collection.setIsDeliveryCollection(true);
        collection.setTontineDeliveryId(null);
        collection.setDeliveryClientReference("CMD-1");

        TontineCollectionHistoryDto dto = TontineCollectionHistoryDto.from(collection);

        assertEquals(7L, dto.tontineMemberId());
        assertEquals("CMD-1", dto.deliveryClientReference());
        assertNull(dto.tontineDeliveryId());
        assertEquals(1500d, dto.amount());
    }
}
