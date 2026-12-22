package com.optimize.elykia.customer.web;

import com.optimize.elykia.customer.application.CustomerPortalService;
import com.optimize.elykia.customer.web.dto.CustomerShowcasePackDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerPublicShowcaseControllerTest {

    @Mock
    private CustomerPortalService customerPortalService;

    @InjectMocks
    private CustomerPublicShowcaseController controller;

    @Test
    void showcaseReturnsPublicPacksWithoutFinancialFields() {
        when(customerPortalService.listPublicShowcasePacks()).thenReturn(List.of(
                new CustomerShowcasePackDto(1L, "Pack Famille", "Maison", null)
        ));

        ResponseEntity<List<CustomerShowcasePackDto>> response = controller.showcase();
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals("Pack Famille", response.getBody().get(0).name());
        assertNull(response.getBody().get(0).imageUrl());
    }

    @Test
    void showcaseReturnsEmptyListWhenNoPublishedPack() {
        when(customerPortalService.listPublicShowcasePacks()).thenReturn(List.of());

        ResponseEntity<List<CustomerShowcasePackDto>> response = controller.showcase();
        assertEquals(200, response.getStatusCode().value());
        assertEquals(0, response.getBody().size());
    }
}
