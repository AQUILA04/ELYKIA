package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommercialStockSaleGatewayReservationTest {

    @Mock private CommercialStockFacade facade;
    @Mock private ParameterService parameters;

    @Test
    void articlesOfAPendingReturnCannotBeSoldUntilTheReturnIsCancelled() {
        when(facade.availableQuantity("kofi", 7L, StockActivityType.CREDIT)).thenReturn(3);
        when(facade.reservedForPendingReturns("kofi", 7L, StockActivityType.CREDIT)).thenReturn(2);
        CommercialStockSaleGateway gateway = new CommercialStockSaleGateway(facade, parameters);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> gateway.sell(
                "kofi", 7L, "Réchaud", 2, 1500.0, 1L, "REF", LocalDate.now(), null, "kofi"));

        assertTrue(error.getMessage().startsWith("Stock manquant"));
        assertTrue(error.getMessage().contains("Annulez la demande de retour"));
        verify(facade, never()).consume(any());
    }

    @Test
    void aSaleAboveTheStockOnHandIsRefusedAsMissingStock() {
        when(facade.availableQuantity("kofi", 7L, StockActivityType.CREDIT)).thenReturn(1);
        when(facade.reservedForPendingReturns("kofi", 7L, StockActivityType.CREDIT)).thenReturn(0);
        CommercialStockSaleGateway gateway = new CommercialStockSaleGateway(facade, parameters);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> gateway.sell(
                "kofi", 7L, "Réchaud", 2, 1500.0, 1L, "REF", LocalDate.now(), null, "kofi"));

        assertTrue(error.getMessage().startsWith("Stock manquant"));
    }
}
