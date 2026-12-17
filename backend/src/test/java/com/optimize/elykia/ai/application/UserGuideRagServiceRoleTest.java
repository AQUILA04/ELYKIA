package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UserGuideRagServiceRoleTest {

    @Test
    void promoterCannotSeeAdminChunks() {
        AiUserContext promoter = AiUserContext.builder().profil("PROMOTER").build();
        Set<String> roles = UserGuideRagService.resolveAllowedGuideRoles(promoter);

        var adminChunk = new UserGuideRagService.GuideChunk("1", "Admin", "/admin.html", List.of("admin"), "secret");
        var commercialChunk = new UserGuideRagService.GuideChunk("2", "Vente", "/sale.html", List.of("commercial"), "ok");

        assertFalse(UserGuideRagService.isChunkAllowedForRoles(adminChunk, roles));
        assertTrue(UserGuideRagService.isChunkAllowedForRoles(commercialChunk, roles));
    }

    @Test
    void adminSeesAllChunks() {
        AiUserContext admin = AiUserContext.builder().profil("ADMIN").build();
        Set<String> roles = UserGuideRagService.resolveAllowedGuideRoles(admin);
        var adminChunk = new UserGuideRagService.GuideChunk("1", "Admin", "/admin.html", List.of("admin"), "secret");

        assertTrue(UserGuideRagService.isChunkAllowedForRoles(adminChunk, roles));
    }
}
