package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.SaleCancelRequest;
import com.optimize.elykia.sale.domain.SaleDiscountRequest;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCancelRequestRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCustomerReturnRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDiscountRequestRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleSyncDisputeRepository;
import com.optimize.elykia.sale.web.dto.SaleDecisionBody;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleRequestServiceTest {

    @Mock private CreditRepository credits;
    @Mock private SaleDiscountRequestRepository discounts;
    @Mock private SaleCancelRequestRepository cancellations;
    @Mock private SaleCustomerReturnRepository returns;
    @Mock private SaleSyncDisputeRepository disputes;
    @Mock private CashSaleService cashSales;
    @Mock private UserService users;

    @Test
    void requesterCannotApproveOwnDiscount() {
        SaleDiscountRequest request = pendingDiscount("ges");
        when(discounts.findById(9L)).thenReturn(Optional.of(request));
        when(users.getCurrentUser()).thenReturn(user("ges"));
        SaleRequestService service = service();

        assertThrows(CustomValidationException.class,
                () -> service.decideDiscount(4L, 9L, new SaleDecisionBody("APPROVED", null)));
        verify(credits, never()).save(any());
    }

    @Test
    void startedSaleCannotBeCancelled() {
        Credit sale = new Credit();
        sale.setStatus(CreditStatus.INPROGRESS);
        when(credits.findById(4L)).thenReturn(Optional.of(sale));
        SaleCancelRequest request = new SaleCancelRequest();
        request.setSaleId(4L);
        request.setStatus(SaleRequestStatus.PENDING);
        request.setRequestedBy("cashier");
        when(cancellations.findById(3L)).thenReturn(Optional.of(request));
        when(users.getCurrentUser()).thenReturn(user("ges"));
        SaleRequestService service = service();

        assertThrows(CustomValidationException.class,
                () -> service.decideCancellation(4L, 3L, new SaleDecisionBody("APPROVED", "client absent")));
        verify(cashSales, never()).cancelPendingCashSale(any());
    }

    @Test
    void unstartedSaleIsCancelledOnApproval() {
        Credit sale = new Credit();
        sale.setStatus(CreditStatus.CREATED);
        sale.setReference("CR-1");
        when(credits.findById(4L)).thenReturn(Optional.of(sale));
        SaleCancelRequest request = new SaleCancelRequest();
        request.setSaleId(4L);
        request.setStatus(SaleRequestStatus.PENDING);
        request.setRequestedBy("cashier");
        when(cancellations.findById(3L)).thenReturn(Optional.of(request));
        when(cancellations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(users.getCurrentUser()).thenReturn(user("ges"));

        service().decideCancellation(4L, 3L, new SaleDecisionBody("APPROVED", "erreur de saisie"));

        assertEquals(CreditStatus.CANCELLED, sale.getStatus());
        assertEquals(0.0, sale.getTotalAmountRemaining());
    }

    private SaleRequestService service() {
        return new SaleRequestService(credits, discounts, cancellations, returns, disputes, cashSales, users);
    }

    private static SaleDiscountRequest pendingDiscount(String requester) {
        SaleDiscountRequest request = new SaleDiscountRequest();
        request.setSaleId(4L);
        request.setStatus(SaleRequestStatus.PENDING);
        request.setRequestedBy(requester);
        request.setAmount(500.0);
        return request;
    }

    private static User user(String username) {
        return new User("Ada", "Ges", "F", "ada@elykia.test", "77000000", username, "secret1");
    }
}
