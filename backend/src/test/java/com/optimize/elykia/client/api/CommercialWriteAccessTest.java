package com.optimize.elykia.client.api;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommercialWriteAccessTest {

    @Test
    void promoterInactiveAssignmentIsRejected() {
        User promoter = mock(User.class);
        when(promoter.getUsername()).thenReturn("com.a");
        when(promoter.is("PROMOTER")).thenReturn(true);
        CommercialPortfolioAccessPort port = mock(CommercialPortfolioAccessPort.class);
        doThrow(new CustomValidationException("consultation seule"))
                .when(port).assertCommercialCanOperateOnClient("com.a", 42L, PortfolioActivityType.CREDIT);

        assertThrows(CustomValidationException.class, () ->
                CommercialWriteAccess.assertPromoterMayOperate(promoter, 42L, PortfolioActivityType.CREDIT, port));
    }

    @Test
    void staffIsNotBoundByAssignment() {
        User manager = mock(User.class);
        when(manager.getUsername()).thenReturn("ges.1");
        when(manager.is("PROMOTER")).thenReturn(false);
        when(manager.is("GESTIONNAIRE")).thenReturn(true);
        CommercialPortfolioAccessPort port = mock(CommercialPortfolioAccessPort.class);

        assertDoesNotThrow(() ->
                CommercialWriteAccess.assertPromoterMayOperate(manager, 42L, PortfolioActivityType.CREDIT, port));
        verify(port, never()).assertCommercialCanOperateOnClient("ges.1", 42L, PortfolioActivityType.CREDIT);
    }

    @Test
    void missingUserIsNotTreatedAsPromoter() {
        CommercialPortfolioAccessPort port = mock(CommercialPortfolioAccessPort.class);

        assertDoesNotThrow(() ->
                CommercialWriteAccess.assertPromoterMayOperate(null, 42L, PortfolioActivityType.CREDIT, port));
        verify(port, never()).assertCommercialCanOperateOnClient(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void promoterWithoutClientIsRejected() {
        User promoter = mock(User.class);
        when(promoter.is("PROMOTER")).thenReturn(true);
        CommercialPortfolioAccessPort port = mock(CommercialPortfolioAccessPort.class);

        assertThrows(CustomValidationException.class, () ->
                CommercialWriteAccess.assertPromoterMayOperate(promoter, null, PortfolioActivityType.CREDIT, port));
        verify(port, never()).assertCommercialCanOperateOnClient(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void missingPortfolioPortIsRejectedForPromoter() {
        User promoter = mock(User.class);
        when(promoter.getUsername()).thenReturn("com.a");
        when(promoter.is("PROMOTER")).thenReturn(true);

        assertThrows(CustomValidationException.class, () ->
                CommercialWriteAccess.assertPromoterMayOperate(promoter, 42L, PortfolioActivityType.CREDIT, null));
    }
}
