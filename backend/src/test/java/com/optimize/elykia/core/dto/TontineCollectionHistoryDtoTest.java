package com.optimize.elykia.core.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.optimize.elykia.core.entity.tontine.TontineCollection;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import org.hibernate.LazyInitializationException;
import org.hibernate.bytecode.internal.bytebuddy.ByteBuddyState;
import org.hibernate.proxy.HibernateProxy;
import org.hibernate.engine.spi.PrimeAmongSecondarySupertypes;
import org.hibernate.proxy.pojo.bytebuddy.ByteBuddyProxyFactory;
import org.hibernate.proxy.pojo.bytebuddy.ByteBuddyProxyHelper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TontineCollectionHistoryDtoTest {

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void lazyDeliveryProxyIsNotSerialized() throws Exception {
        HibernateProxy proxy = lazyProxy(762L);
        InvalidDefinitionException exploded = assertThrows(InvalidDefinitionException.class,
                () -> json.writeValueAsString(new BareDelivery(proxy)));
        assertTrue(exploded.getMessage().contains("ByteBuddyInterceptor"));

        TontineMember member = new TontineMember();
        member.setId(762L);
        TontineCollection collection = new TontineCollection();
        collection.setId(15L);
        collection.setTontineMember(member);
        collection.setAmount(5000d);
        collection.setCollectionDate(LocalDateTime.of(2026, 12, 12, 9, 4));
        collection.setCommercialUsername("COM005");
        collection.setIsDeliveryCollection(false);
        collection.setBalanceTopUp(true);
        collection.setReference("COL-762");
        collection.setNotes("complément");
        collection.setDeliveryClientReference("LIV-762");
        collection.setDelivery(new UninitializedDelivery(762L));

        TontineCollectionHistoryDto dto = TontineCollectionHistoryDto.from(collection);
        String body = json.writeValueAsString(dto);
        assertEquals(762L, dto.deliveryId());
        assertEquals(762L, dto.tontineMember().id());
        assertEquals("complément", dto.notes());
        assertTrue(dto.balanceTopUp());
        assertTrue(body.contains("\"deliveryId\":762"));
        assertTrue(body.contains("\"tontineMember\":{\"id\":762}"));
        assertFalse(body.contains("ByteBuddyInterceptor"));
        assertFalse(body.contains("hibernateLazyInitializer"));

        String entityJson = json.writeValueAsString(collection);
        assertTrue(entityJson.contains("\"deliveryId\":762"));
        assertFalse(entityJson.contains("ByteBuddyInterceptor"));
        assertFalse(entityJson.contains("\"delivery\":{"));
    }

    private static HibernateProxy lazyProxy(Long id) throws Exception {
        ByteBuddyProxyFactory factory = new ByteBuddyProxyFactory(new ByteBuddyProxyHelper(new ByteBuddyState()));
        factory.postInstantiate(
                TontineDelivery.class.getName(),
                TontineDelivery.class,
                Set.of(HibernateProxy.class, PrimeAmongSecondarySupertypes.class),
                TontineDelivery.class.getMethod("getId"),
                TontineDelivery.class.getMethod("setId", Long.class),
                null);
        return factory.getProxy(id, null);
    }

    /** Reproduit l'ancien contrat : Jackson reçoit le proxy lui-même. */
    private record BareDelivery(Object delivery) {
    }

    /** Commande non initialisée : seul l'identifiant est lisible. */
    private static final class UninitializedDelivery extends TontineDelivery {
        private UninitializedDelivery(Long id) {
            setId(id);
        }

        @Override
        public String getReference() {
            throw new LazyInitializationException("delivery");
        }
    }
}
