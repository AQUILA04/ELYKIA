package com.optimize.common.securities.security;

import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.service.UserAuthorizedDeviceService;
import com.optimize.elykia.OptimizeElykiaCoreApplication;
import com.optimize.elykia.integration.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = OptimizeElykiaCoreApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PublicEndpointsAuthorizationIntegrationTest extends IntegrationTestSupport {

    private static final String VENDOR_KEY = "vendor-key-for-tests-only";
    private static final String PARAMETER = "{\"key\":\"SECURITY_TEST\",\"value\":\"true\"}";

    @DynamicPropertySource
    static void vendorKey(DynamicPropertyRegistry registry) {
        registry.add("security.licence.vendor-key", () -> VENDOR_KEY);
        registry.add("security.auth.rate-limit.enabled", () -> "true");
        registry.add("security.auth.rate-limit.max-attempts", () -> "3");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
    }

    @Autowired private MockMvc mockMvc;

    /** Les utilisateurs de ces tests ne sont pas en base. */
    @MockitoBean private UserAuthorizedDeviceService userAuthorizedDeviceService;

    @Test
    void anonymousCannotReadOrWriteParameters() throws Exception {
        mockMvc.perform(get("/api/parameters/all")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/parameters/key/SECURITY_TEST")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/parameters").contentType(MediaType.APPLICATION_JSON).content(PARAMETER))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/parameters/1").contentType(MediaType.APPLICATION_JSON).content(PARAMETER))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/parameters/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousCanStillReadParameterFlags() throws Exception {
        mockMvc.perform(get("/api/parameters/enabled/UI_NAVIGATION_V2")).andExpect(status().isOk());
    }

    @Test
    void staffReadsButDoesNotWriteParameters() throws Exception {
        mockMvc.perform(get("/api/parameters/all").with(staff("PROMOTER"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/parameters").with(staff("PROMOTER"))
                        .contentType(MediaType.APPLICATION_JSON).content(PARAMETER))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerAccountCannotReadParameters() throws Exception {
        mockMvc.perform(get("/api/parameters/all").with(staff(null, "ROLE_CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffHoldingTheClientPermissionStillReadsParameters() throws Exception {
        mockMvc.perform(get("/api/parameters/all").with(staff("ADMIN", "ROLE_ADMIN", "ROLE_CLIENT")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/parameters/all").with(staff("CLIENT", "ROLE_CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerAndAdministratorWriteParameters() throws Exception {
        mockMvc.perform(post("/api/parameters").with(staff("GESTIONNAIRE"))
                        .contentType(MediaType.APPLICATION_JSON).content(PARAMETER))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/parameters").with(staff(null, "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"SECURITY_TEST_ADMIN\",\"value\":\"true\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void vendorLicenceOperationsRequireTheVendorKey() throws Exception {
        for (String path : new String[]{"create", "deploy", "initialize"}) {
            mockMvc.perform(post("/api/licences/" + path)).andExpect(status().isUnauthorized());
            mockMvc.perform(post("/api/licences/" + path).header("X-Vendor-Key", "wrong"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post("/api/licences/" + path).with(staff(null, "ROLE_ADMIN")))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/api/licences/create").header("X-Vendor-Key", VENDOR_KEY)
                        .contentType(MediaType.TEXT_PLAIN).content("1Y-SECURITY-TEST"))
                .andExpect(status().isOk());
    }

    @Test
    void licenceReactivationStaysPublic() throws Exception {
        int result = mockMvc.perform(post("/api/licences/renew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activationCode\":\"1Y-UNKNOWN\"}"))
                .andReturn().getResponse().getStatus();
        assertNotEquals(401, result);
        assertNotEquals(403, result);
    }

    @Test
    void repeatedWrongActivationCodesAreThrottled() throws Exception {
        RequestPostProcessor attacker = request -> {
            request.setRemoteAddr("203.0.113.7");
            return request;
        };
        int last = 0;
        for (int attempt = 0; attempt < 20 && last != 429; attempt++) {
            last = mockMvc.perform(post("/api/licences/validate").with(attacker)
                            .contentType(MediaType.TEXT_PLAIN).content("1Y-UNKNOWN"))
                    .andReturn().getResponse().getStatus();
        }
        assertEquals(429, last);
    }

    private static RequestPostProcessor staff(String profil, String... authorities) {
        return user(new UserDetailsImpl(1L, "security-test", "security@test.local", "unused",
                Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList(), profil));
    }
}
