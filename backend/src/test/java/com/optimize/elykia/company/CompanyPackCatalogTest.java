package com.optimize.elykia.company;

import com.optimize.elykia.company.application.CompanyPackCatalog;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompanyPackCatalogTest {

    private final JsonMapper objectMapper = JsonMapper.builder().build();

    @Test
    void blankSlugKeepsElykiaPalette() {
        CompanyPackCatalog catalog = new CompanyPackCatalog("  ", objectMapper);

        assertTrue(catalog.currentPackColors().isEmpty());
    }

    @Test
    void unknownSlugKeepsElykiaPalette() {
        CompanyPackCatalog catalog = new CompanyPackCatalog("unknown-company", objectMapper);

        assertTrue(catalog.currentPackColors().isEmpty());
    }

    @Test
    void amenouvevePackLoadsMockupColors() {
        CompanyPackCatalog catalog = new CompanyPackCatalog("amenouveve-yaveh", objectMapper);

        Optional<CompanyPackCatalog.PackColors> colors = catalog.currentPackColors();
        assertTrue(colors.isPresent());
        assertEquals("#003DA5", colors.get().primaryColor());
        assertEquals("#1D4ED8", colors.get().secondaryColor());
        assertEquals("#F5C518", colors.get().accentColor());
        assertEquals("#003DA5", colors.get().sidebarBgColor());
        assertEquals("#FFFFFF", colors.get().sidebarTextColor());
        assertEquals("#F4F6F8", colors.get().backgroundColor());
    }
}
