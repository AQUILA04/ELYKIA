package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.dto.TontineDeliveryDto;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryPlannedDateChange;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.repository.TontineDeliveryPlannedDateChangeRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.util.UserPermissionConstant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontinePlannedDeliveryDateServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    @Mock private TontineDeliveryRepository deliveries;
    @Mock private TontineDeliveryPlannedDateChangeRepository changes;
    @Mock private TontineDeliveryService deliveryService;
    @Mock private UserService users;
    @Mock private BusinessCalendar calendar;

    private TontinePlannedDeliveryDateService service;

    @BeforeEach
    void setUp() {
        service = new TontinePlannedDeliveryDateService(deliveries, changes, deliveryService, users, calendar);
    }

    @Test
    void changesOnlyThePlannedDateAndKeepsATrace() {
        TontineDelivery delivery = openDelivery(LocalDate.of(2026, 12, 20));
        when(deliveries.findById(4L)).thenReturn(Optional.of(delivery));
        when(deliveries.save(delivery)).thenReturn(delivery);
        when(calendar.today()).thenReturn(TODAY);
        User actor = user("COM1", false);
        when(users.getCurrentUser()).thenReturn(actor);
        when(deliveryService.toDto(delivery)).thenReturn(TontineDeliveryDto.builder().id(4L).build());

        service.change(4L, LocalDate.of(2026, 12, 18));

        assertEquals(LocalDate.of(2026, 12, 18), delivery.getPlannedDeliveryDate());
        ArgumentCaptor<TontineDeliveryPlannedDateChange> trace = ArgumentCaptor.forClass(TontineDeliveryPlannedDateChange.class);
        verify(changes).save(trace.capture());
        assertEquals(LocalDate.of(2026, 12, 20), trace.getValue().getPreviousDate());
        assertEquals(LocalDate.of(2026, 12, 18), trace.getValue().getNewDate());
        assertEquals("COM1", trace.getValue().getChangedBy());
    }

    @Test
    void sameDateDoesNotWriteATrace() {
        TontineDelivery delivery = openDelivery(TODAY);
        when(deliveries.findById(4L)).thenReturn(Optional.of(delivery));
        when(calendar.today()).thenReturn(TODAY);
        User actor = user("COM1", false);
        when(users.getCurrentUser()).thenReturn(actor);
        when(deliveryService.toDto(delivery)).thenReturn(TontineDeliveryDto.builder().id(4L).build());

        service.change(4L, TODAY);

        verify(changes, never()).save(any());
        verify(deliveries, never()).save(any());
    }

    @Test
    void rejectsAPastDate() {
        TontineDelivery delivery = openDelivery(TODAY);
        when(deliveries.findById(4L)).thenReturn(Optional.of(delivery));
        when(calendar.today()).thenReturn(TODAY);
        User actor = user("COM1", false);
        when(users.getCurrentUser()).thenReturn(actor);

        assertThrows(CustomValidationException.class, () -> service.change(4L, TODAY.minusDays(1)));
        verify(changes, never()).save(any());
    }

    @Test
    void rejectsADeliveredOrder() {
        TontineDelivery delivery = openDelivery(TODAY);
        delivery.getTontineMember().setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);
        when(deliveries.findById(4L)).thenReturn(Optional.of(delivery));
        User actor = user("COM1", false);
        when(users.getCurrentUser()).thenReturn(actor);

        assertThrows(CustomValidationException.class, () -> service.change(4L, TODAY));
    }

    @Test
    void promoterCannotChangeAnotherCommercialOrder() {
        TontineDelivery delivery = openDelivery(TODAY);
        when(deliveries.findById(4L)).thenReturn(Optional.of(delivery));
        User actor = user("COM2", true);
        when(users.getCurrentUser()).thenReturn(actor);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.change(4L, TODAY));
        assertEquals("Cette commande n'est pas dans votre portefeuille tontine.", ex.getMessage());
    }

    private static TontineDelivery openDelivery(LocalDate planned) {
        TontineMember member = new TontineMember();
        member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(4L);
        delivery.setReference("LIV-4");
        delivery.setOrderStatus(TontineDeliveryOrderStatus.OPEN);
        delivery.setCommercialUsername("COM1");
        delivery.setPlannedDeliveryDate(planned);
        delivery.setTontineMember(member);
        return delivery;
    }

    private static User user(String username, boolean promoterOnly) {
        User user = org.mockito.Mockito.mock(User.class);
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.CHANGE_TONTINE_PLANNED_DATE);
        lenient().doReturn(username).when(user).getUsername();
        doReturn(Set.of(permission)).when(user).getPermissions();
        doAnswer(invocation -> promoterOnly && "PROMOTER".equals(invocation.getArgument(0)))
                .when(user).is(anyString());
        return user;
    }
}
