package com.optimize.common.securities.security.agency;

import com.optimize.common.entities.exception.CustomValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgencyWriteAccessTest {

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void writeWithoutAgencyIsRejected() {
        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> AgencyWriteAccess.requireAgency(null));
        assertEquals("Choisissez l'agence de travail avant d'enregistrer cette opération.", ex.getMessage());
    }

    @Test
    void explicitAgencyIsAcceptedWithoutRequestContext() {
        assertEquals(4L, AgencyWriteAccess.requireAgency(4L));
    }

    @Test
    void requestAgencyIsUsedWhenNoExplicitAgency() {
        AgencyContext.setCurrentAgencyId(9L);
        assertEquals(9L, AgencyWriteAccess.requireAgency(null));
    }
}
