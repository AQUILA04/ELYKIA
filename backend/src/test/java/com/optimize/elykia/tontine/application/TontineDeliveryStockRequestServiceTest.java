package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.web.dto.PendingOrderStockPreviewDto;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineDeliveryStockRequestServiceTest {

    @Mock
    private TontineDeliveryRepository deliveryRepository;
    @Mock
    private TontineDeliveryWebService deliveryWebService;
    @Mock
    private com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade;
    @Mock
    private StockTontineRequestDeliveryLinkRepository linkRepository;
    @Mock
    private UserService userService;
    @InjectMocks
    private TontineDeliveryStockRequestService service;

    @BeforeEach
    void allowStockRequest() {
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.ORDER_STOCK_REQUEST);
        User user = mock(User.class);
        lenient().when(user.getPermissions()).thenReturn(Set.of(permission));
        when(userService.getCurrentUser()).thenReturn(user);
        lenient().when(linkRepository.existsActiveForDelivery(anyLong(), any())).thenReturn(false);
        lenient().when(linkRepository.findUnifiedRequestIdsByDeliveryId(anyLong())).thenReturn(List.of());
    }

    @Test
    void previewPendingIncludesOrderAwaitingAndLegacyPending() {
        TontineDelivery awaiting = delivery(1L, TontineMemberDeliveryStatus.ORDER_AWAITING);
        TontineDelivery legacy = delivery(2L, TontineMemberDeliveryStatus.PENDING);
        TontineDelivery delivered = delivery(3L, TontineMemberDeliveryStatus.DELIVERED);
        when(deliveryWebService.findPending(any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(awaiting, legacy, delivered));
        when(deliveryRepository.findAllWithItemsByIdIn(any())).thenReturn(List.of(awaiting, legacy, delivered));

        PendingOrderStockPreviewDto preview = service.previewPending(null, null, null, null, null, null);

        assertThat(preview.getOrderCount()).isEqualTo(2);
        assertThat(preview.getGroups()).singleElement()
                .satisfies(group -> assertThat(group.getOrderIds()).containsExactly(1L, 2L));
    }

    @Test
    void explicitSelectionAcceptsOrderAwaiting() {
        TontineDelivery awaiting = delivery(1L, TontineMemberDeliveryStatus.ORDER_AWAITING);
        when(deliveryRepository.findAllWithItemsByIdIn(any())).thenReturn(List.of(awaiting));

        PendingOrderStockPreviewDto preview = service.preview(List.of(1L));

        assertThat(preview.getOrderCount()).isEqualTo(1);
    }

    @Test
    void explicitSelectionRefusesDeliveredOrder() {
        TontineDelivery delivered = delivery(3L, TontineMemberDeliveryStatus.DELIVERED);
        when(deliveryRepository.findAllWithItemsByIdIn(any())).thenReturn(List.of(delivered));

        assertThatThrownBy(() -> service.preview(List.of(3L)))
                .isInstanceOf(CustomValidationException.class);
    }

    private static TontineDelivery delivery(Long id, TontineMemberDeliveryStatus status) {
        TontineDelivery delivery = TontineStockRequestValidatedListenerTest.delivery(id, status);
        delivery.setCommercialUsername("COM1");
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticleName("Article A");
        item.setQuantity(1);
        delivery.setItems(new ArrayList<>(List.of(item)));
        return delivery;
    }
}
