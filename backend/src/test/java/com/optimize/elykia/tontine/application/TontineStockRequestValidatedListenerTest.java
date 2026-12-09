package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.event.TontineStockRequestValidatedEvent;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineStockRequestValidatedListenerTest {

    @Mock
    private StockTontineRequestDeliveryLinkRepository linkRepository;
    @Mock
    private TontineDeliveryService deliveryService;
    @InjectMocks
    private TontineStockRequestValidatedListener listener;

    @Test
    void validatesOrdersAwaitingValidationIncludingOrderAwaiting() {
        when(linkRepository.findByStockRequestId(7L)).thenReturn(List.of(
                link(1L, TontineMemberDeliveryStatus.ORDER_AWAITING),
                link(2L, TontineMemberDeliveryStatus.PENDING),
                link(3L, TontineMemberDeliveryStatus.DELIVERED)));

        listener.onStockRequestValidated(event(7L));

        verify(deliveryService).validateStillPending(List.of(1L, 2L));
    }

    @Test
    void ignoresRequestWithoutOrderAwaitingValidation() {
        when(linkRepository.findByStockRequestId(8L)).thenReturn(List.of(
                link(3L, TontineMemberDeliveryStatus.DELIVERED)));

        listener.onStockRequestValidated(event(8L));

        verify(deliveryService, never()).validateStillPending(any());
    }

    private static TontineStockRequestValidatedEvent event(Long requestId) {
        TontineStockRequestValidatedEvent event = mock(TontineStockRequestValidatedEvent.class);
        when(event.getStockTontineRequestId()).thenReturn(requestId);
        return event;
    }

    static StockTontineRequestDeliveryLink link(Long deliveryId, TontineMemberDeliveryStatus status) {
        StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
        link.setDelivery(delivery(deliveryId, status));
        return link;
    }

    static TontineDelivery delivery(Long deliveryId, TontineMemberDeliveryStatus status) {
        TontineMember member = new TontineMember();
        member.setDeliveryStatus(status);
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(deliveryId);
        delivery.setTontineMember(member);
        return delivery;
    }
}
