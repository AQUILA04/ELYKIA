package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.CommercialCashDayPort;
import com.optimize.elykia.finance.domain.CashSalesRegisterSession;
import com.optimize.elykia.finance.domain.CashSalesRegisterStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashSalesRegisterSessionRepository;
import com.optimize.elykia.sale.domain.SaleDayClosure;
import com.optimize.elykia.sale.domain.SaleDayStatus;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCancelRequestRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCustomerReturnRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDayClosureRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDayRegularizationRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDiscountRequestRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleDayClosureServiceTest {

    @Mock private SaleDayClosureRepository closures;
    @Mock private SaleDayRegularizationRepository regularizations;
    @Mock private CashSalesRegisterSessionRepository sessions;
    @Mock private SaleDiscountRequestRepository discounts;
    @Mock private SaleCancelRequestRepository cancellations;
    @Mock private SaleCustomerReturnRepository returns;
    @Mock private CreditRepository credits;
    @Mock private EntityManager entityManager;
    @Mock private UserService users;
    @Mock private CommercialCashDayPort commercialDays;
    @Mock private Query query;

    private final LocalDate day = LocalDate.of(2026, 11, 30);

    @BeforeEach
    void agency() {
        AgencyContext.setCurrentAgencyId(1L);
    }

    private void stubSheet() {
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());
        when(cancellations.countByStatusAndAgencyId(SaleRequestStatus.PENDING, 1L)).thenReturn(0L);
        when(returns.countByStatusAndAgencyId(SaleRequestStatus.PENDING, 1L)).thenReturn(0L);
        when(credits.countAwaitingWarehouseDelivery(1L)).thenReturn(0L);
        when(credits.summarizeSalesByType(day, day, 1L)).thenReturn(List.of());
    }

    @AfterEach
    void clean() {
        AgencyContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void openSessionBlocksCloseWithoutAReason() {
        stubSheet();
        when(sessions.findByAgencyIdAndStatusOrderByOpenedAtDesc(1L, CashSalesRegisterStatus.OPEN))
                .thenReturn(List.of(new CashSalesRegisterSession()));
        when(closures.findByAgencyIdAndBusinessDate(1L, day)).thenReturn(Optional.empty());

        assertThrows(CustomValidationException.class, () -> service().close(day, " "));
        verify(closures, never()).save(any());
    }

    @Test
    void waiverClosesTheDayDespiteAnOpenSession() {
        stubSheet();
        when(sessions.findByAgencyIdAndStatusOrderByOpenedAtDesc(1L, CashSalesRegisterStatus.OPEN))
                .thenReturn(List.of(new CashSalesRegisterSession()));
        when(closures.findByAgencyIdAndBusinessDate(1L, day)).thenReturn(Optional.empty());
        when(closures.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(users.getCurrentUser()).thenReturn(user());

        var view = service().close(day, "Session laissée au caissier de nuit");

        assertEquals("CLOSED", view.status());
        assertEquals("Session laissée au caissier de nuit", view.waiverNote());
    }

    @Test
    void closedDayRejectsANewSale() {
        SaleDayClosure closed = new SaleDayClosure();
        closed.setStatus(SaleDayStatus.CLOSED);
        when(closures.findByAgencyIdAndBusinessDate(1L, day)).thenReturn(Optional.of(closed));

        assertThrows(CustomValidationException.class, () -> service().ensureWritable(1L, day));
    }

    @Test
    void regularizePermissionRecordsTheLateEntry() {
        SaleDayClosure closed = new SaleDayClosure();
        closed.setStatus(SaleDayStatus.CLOSED);
        when(closures.findByAgencyIdAndBusinessDate(1L, day)).thenReturn(Optional.of(closed));
        when(users.getCurrentUser()).thenReturn(user());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "admin", "x", List.of(new SimpleGrantedAuthority("ROLE_SALE_DAY_REGULARIZE"))));

        service().ensureWritable(1L, day);

        verify(regularizations).save(any());
    }

    @Test
    void unsettledCommercialDayBlocksCloseWithoutAReason() {
        stubSheet();
        when(sessions.findByAgencyIdAndStatusOrderByOpenedAtDesc(1L, CashSalesRegisterStatus.OPEN)).thenReturn(List.of());
        when(closures.findByAgencyIdAndBusinessDate(1L, day)).thenReturn(Optional.empty());
        when(commercialDays.unsettled(1L, day)).thenReturn(2L);

        assertThrows(CustomValidationException.class, () -> service().close(day, null));
        verify(closures, never()).save(any());
    }

    private SaleDayClosureService service() {
        return new SaleDayClosureService(closures, regularizations, sessions, discounts, cancellations, returns,
                credits, entityManager, users, commercialDays, org.mockito.Mockito.mock(com.optimize.elykia.finance.api.AgencyDayClosePort.class));
    }

    private static User user() {
        return new User("Ada", "Ges", "F", "ada@elykia.test", "77000000", "ges", "secret1");
    }
}
