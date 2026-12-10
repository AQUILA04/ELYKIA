package com.optimize.common.securities.security.oauth2;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.AccountPermission;
import com.optimize.common.securities.models.DeploymentLicence;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.models.UserProfil;
import com.optimize.common.securities.repository.DeploymentLicenceRepository;
import com.optimize.common.securities.repository.UserAccountRepository;
import com.optimize.common.securities.repository.UserPermissionRepository;
import com.optimize.common.securities.repository.UserProfilRepository;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.service.LicenceService;
import com.optimize.elykia.OptimizeElykiaCoreApplication;
import com.optimize.elykia.integration.IntegrationTestSupport;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(classes = OptimizeElykiaCoreApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SecurityAuthFacadeHybridIntegrationTest extends IntegrationTestSupport {

    private static final String EXTERNAL_ISSUER = "https://idp.test.local/realms/elykia";
    private static HttpServer jwksServer;
    private static RSAKey externalRsaKey;
    private static String jwksUrl;

    static {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            KeyPair pair = gen.generateKeyPair();
            externalRsaKey = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID("ext-kid-1")
                    .build();
            byte[] jwksBytes = new JWKSet(externalRsaKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);

            jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            jwksServer.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jwksBytes.length);
                exchange.getResponseBody().write(jwksBytes);
                exchange.close();
            });
            jwksServer.start();
            jwksUrl = "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/jwks";
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to start mock JWKS server", ex);
        }
    }

    @DynamicPropertySource
    static void registerOAuth2ExternalProperties(DynamicPropertyRegistry registry) {
        registry.add("security.auth.mode", () -> "HYBRID");
        registry.add("security.auth.oauth2.provider", () -> "EXTERNAL");
        registry.add("security.auth.oauth2.external.issuer-uri", () -> EXTERNAL_ISSUER);
        registry.add("security.auth.oauth2.external.jwk-set-uri", () -> jwksUrl);
        registry.add("security.auth.oauth2.expected-audiences", () -> "elykia-api");
        registry.add("bezkoder.app.jwtSecret", () -> "ZWx5a2lhVGVzdEp3dFNlY3JldE11c3RSZW1haW5Mb2NhbEFuZE5ldmVyQmVVc2VkT3V0c2lkZVRlc3RzMjAyNjEyMTA=");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
    }

    @AfterAll
    static void stopJwksServer() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private UserProfilRepository userProfilRepository;
    @Autowired private UserPermissionRepository userPermissionRepository;
    @Autowired private DeploymentLicenceRepository deploymentLicenceRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private LicenceService licenceService;

    private User hybridUser;

    @BeforeEach
    void setUp() {
        when(licenceService.isValidLicence(anyString())).thenReturn(true);
        if (deploymentLicenceRepository.findAll().isEmpty()) {
            DeploymentLicence licence = new DeploymentLicence();
            licence.setSocietyName("Elykia Test");
            licence.setActivationCode("TEST-HYBRID");
            licence.setIssuedDate(LocalDate.now().minusDays(1));
            deploymentLicenceRepository.save(licence);
        }

        hybridUser = userRepository.findByUserAccount_usernameIgnoreCase("hybriduser")
                .orElseGet(() -> {
                    UserPermission perm = userPermissionRepository.findByName("ROLE_CONSULT_CLIENT")
                            .orElseGet(() -> {
                                UserPermission p = new UserPermission();
                                p.setName("ROLE_CONSULT_CLIENT");
                                p.setState(State.ENABLED);
                                return userPermissionRepository.save(p);
                            });
                    UserProfil profil = userProfilRepository.findByName("ADMIN")
                            .orElseGet(() -> {
                                UserProfil pr = new UserProfil();
                                pr.setName("ADMIN");
                                pr.setState(State.ENABLED);
                                return userProfilRepository.save(pr);
                            });
                    UserAccount acc = new UserAccount();
                    acc.setUsername("hybriduser");
                    acc.setPassword(passwordEncoder.encode("HybridPass123!"));
                    acc.setActive(true);
                    acc.setState(State.ENABLED);
                    acc.setUserProfil(profil);
                    acc.setPermissions(Set.of(new AccountPermission(acc, perm)));
                    acc = userAccountRepository.save(acc);

                    User u = new User("Hybrid", "Admin", "F", "hybrid@elykia.tg", "90445566", acc);
                    u.setState(State.ENABLED);
                    return userRepository.save(u);
                });
    }

    @Test
    void acceptsBothLegacyHs256AndExternalRs256AndRejectsInvalidAudience() throws Exception {
        // 1. Legacy HS256 JWT accepté en HYBRID
        String legacyJwt = jwtUtils.generateJwtToken(UserDetailsImpl.build(hybridUser));
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + legacyJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("hybriduser"))
                .andExpect(jsonPath("$.authSource").value("LEGACY_JWT"))
                .andExpect(jsonPath("$.activeMode").value("HYBRID"));

        // 2. External RS256 OAuth2 JWT valide accepté en HYBRID
        String validExternalJwt = signExternalJwt("ext-sub-42", "hybriduser", List.of("elykia-api"));
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + validExternalJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("hybriduser"))
                .andExpect(jsonPath("$.authSource").value("OAUTH2_EXTERNAL"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_CONSULT_CLIENT"));

        // 3. External RS256 avec mauvaise audience -> 401
        String wrongAudienceJwt = signExternalJwt("ext-sub-42", "hybriduser", List.of("other-service"));
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + wrongAudienceJwt))
                .andExpect(status().isUnauthorized());
    }

    private static String signExternalJwt(String sub, String preferredUsername, List<String> aud) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(EXTERNAL_ISSUER)
                .subject(sub)
                .audience(aud)
                .claim("preferred_username", preferredUsername)
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .build();
        SignedJWT signed = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(externalRsaKey.getKeyID()).build(),
                claims
        );
        signed.sign(new RSASSASigner(externalRsaKey));
        return signed.serialize();
    }
}
