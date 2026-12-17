package com.optimize.common.securities.security.oauth2;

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
import com.optimize.common.securities.service.LicenceService;
import com.optimize.elykia.OptimizeElykiaCoreApplication;
import com.optimize.elykia.integration.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Set;

import jakarta.servlet.http.Cookie;

import javax.sql.DataSource;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(classes = OptimizeElykiaCoreApplication.class)
@Import(SecurityAuthFacadeEmbeddedOAuth2IntegrationTest.OAuth2SchemaBootstrapConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "security.auth.mode=OAUTH2",
        "security.auth.oauth2.provider=EMBEDDED",
        "security.auth.oauth2.embedded.issuer=http://localhost",
        "security.auth.oauth2.embedded.allow-ephemeral-key=true",
        "security.auth.oauth2.embedded.web-redirect-uris=http://localhost:4200/auth/callback",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.datasource.hikari.maximum-pool-size=4"
})
class SecurityAuthFacadeEmbeddedOAuth2IntegrationTest extends IntegrationTestSupport {

    @TestConfiguration
    static class OAuth2SchemaBootstrapConfig {
        @Bean
        static BeanPostProcessor oauth2SchemaDataSourcePostProcessor() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                    if (bean instanceof DataSource dataSource) {
                        createOAuth2Tables(new JdbcTemplate(dataSource));
                    }
                    return bean;
                }
            };
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private UserProfilRepository userProfilRepository;
    @Autowired private UserPermissionRepository userPermissionRepository;
    @Autowired private DeploymentLicenceRepository deploymentLicenceRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private LicenceService licenceService;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @BeforeEach
    void setUpDatabase() {
        createOAuth2Tables(jdbcTemplate);
        when(licenceService.isValidLicence(anyString())).thenReturn(true);

        if (deploymentLicenceRepository.findAll().isEmpty()) {
            DeploymentLicence licence = new DeploymentLicence();
            licence.setSocietyName("Elykia Test");
            licence.setActivationCode("TEST-VALID-CODE");
            licence.setIssuedDate(LocalDate.now().minusDays(1));
            deploymentLicenceRepository.save(licence);
        }

        if (userRepository.findByUserAccount_usernameIgnoreCase("oauthuser").isEmpty()) {
            UserPermission perm = userPermissionRepository.findByName("ROLE_CONSULT_DASHBOARD")
                    .orElseGet(() -> {
                        UserPermission p = new UserPermission();
                        p.setName("ROLE_CONSULT_DASHBOARD");
                        p.setState(State.ENABLED);
                        return userPermissionRepository.save(p);
                    });

            UserProfil profil = userProfilRepository.findByName("GESTIONNAIRE")
                    .orElseGet(() -> {
                        UserProfil pr = new UserProfil();
                        pr.setName("GESTIONNAIRE");
                        pr.setState(State.ENABLED);
                        return userProfilRepository.save(pr);
                    });

            UserAccount account = new UserAccount();
            account.setUsername("oauthuser");
            account.setPassword(passwordEncoder.encode("SecretPass123!"));
            account.setActive(true);
            account.setState(State.ENABLED);
            account.setUserProfil(profil);
            account.setPermissions(Set.of(new AccountPermission(account, perm)));
            account = userAccountRepository.save(account);

            User user = new User("OAuth", "Tester", "M", "oauthuser@elykia.tg", "90112233", account);
            user.setState(State.ENABLED);
            userRepository.save(user);
        }
    }

    @Test
    void fullEmbeddedOAuth2PkceFlowAndLegacySigninRejection() throws Exception {
        // 1. Découverte publique /api/auth/config
        mockMvc.perform(get("/api/auth/config").param("channel", "web"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("OAUTH2"))
                .andExpect(jsonPath("$.provider").value("EMBEDDED"))
                .andExpect(jsonPath("$.legacyPasswordLoginEnabled").value(false))
                .andExpect(jsonPath("$.oauth2Enabled").value(true))
                .andExpect(jsonPath("$.oauth2.clientId").value("elykia-web"))
                .andExpect(jsonPath("$.oauth2.pkceRequired").value(true))
                .andExpect(jsonPath("$.oauth2.codeChallengeMethod").value("S256"));

        // 2. Endpoint legacy /api/auth/signin rejeté en 410 Gone
        mockMvc.perform(post("/api/auth/signin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"oauthuser\",\"password\":\"SecretPass123!\"}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("AUTH_LEGACY_DISABLED"));

        // 3. Discovery OIDC & JWKS exposés
        mockMvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value("http://localhost"))
                .andExpect(jsonPath("$.jwks_uri").value("http://localhost/oauth2/jwks"));

        mockMvc.perform(get("/oauth2/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"));

        // 4. Authentification formulaire sur /oauth2/login (avec CSRF)
        MvcResult loginResult = mockMvc.perform(post("/oauth2/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", "oauthuser")
                        .param("password", "SecretPass123!"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        // La session est en base : une autre instance la relirait à partir du seul cookie.
        Cookie session = loginResult.getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM spring_session", Long.class)).isPositive();

        // 5. Requête /oauth2/authorize SANS PKCE -> refusée (400 / redirect error)
        MvcResult noPkce = mockMvc.perform(get("/oauth2/authorize")
                        .cookie(session)
                        .queryParam("response_type", "code")
                        .queryParam("client_id", "elykia-web")
                        .queryParam("redirect_uri", "http://localhost:4200/auth/callback")
                        .queryParam("scope", "openid profile"))
                .andReturn();
        String noPkceLocation = noPkce.getResponse().getHeader("Location");
        assertThat(noPkce.getResponse().getStatus() == 400
                || (noPkceLocation != null && noPkceLocation.contains("error="))).isTrue();

        // 6. Requête /oauth2/authorize AVEC PKCE S256 -> retourne code d'autorisation
        String codeVerifier = "elykia-pkce-verifier-0123456789abcdefghijklmnopqrstuvwxyzABCDEF";
        String codeChallenge = s256Challenge(codeVerifier);

        MvcResult authorizeResult = mockMvc.perform(get("/oauth2/authorize")
                        .cookie(session)
                        .queryParam("response_type", "code")
                        .queryParam("client_id", "elykia-web")
                        .queryParam("redirect_uri", "http://localhost:4200/auth/callback")
                        .queryParam("scope", "openid profile email")
                        .queryParam("state", "csrf-state-123")
                        .queryParam("code_challenge", codeChallenge)
                        .queryParam("code_challenge_method", "S256"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String redirectLocation = authorizeResult.getResponse().getHeader("Location");
        assertThat(redirectLocation).startsWith("http://localhost:4200/auth/callback");
        var params = UriComponentsBuilder.fromUriString(redirectLocation).build().getQueryParams();
        String authCode = params.getFirst("code");
        assertThat(authCode).isNotBlank();
        assertThat(params.getFirst("state")).isEqualTo("csrf-state-123");

        // 7. Échange du code contre access_token RS256 + refresh_token sur /oauth2/token
        MvcResult tokenResult = mockMvc.perform(post("/oauth2/token")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "authorization_code")
                        .param("client_id", "elykia-web")
                        .param("code", authCode)
                        .param("redirect_uri", "http://localhost:4200/auth/callback")
                        .param("code_verifier", codeVerifier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.refresh_token").isNotEmpty())
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andReturn();

        JsonNode tokenJson = jsonMapper.readTree(tokenResult.getResponse().getContentAsString());
        String accessToken = tokenJson.get("access_token").asText();
        String refreshToken = tokenJson.get("refresh_token").asText();

        // 8. Appel /api/auth/me avec le Bearer RS256 -> hydrate UserDetailsImpl + permissions BDD
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("oauthuser"))
                .andExpect(jsonPath("$.profil").value("GESTIONNAIRE"))
                .andExpect(jsonPath("$.authSource").value("OAUTH2_EMBEDDED"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_CONSULT_DASHBOARD"));

        // 8b. Rotation du refresh token public PKCE sur /oauth2/token (reuseRefreshTokens=false)
        MvcResult refreshResult = mockMvc.perform(post("/oauth2/token")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "refresh_token")
                        .param("client_id", "elykia-web")
                        .param("refresh_token", refreshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.refresh_token").isNotEmpty())
                .andReturn();
        JsonNode refreshedJson = jsonMapper.readTree(refreshResult.getResponse().getContentAsString());
        String rotatedRefreshToken = refreshedJson.get("refresh_token").asText();
        assertThat(rotatedRefreshToken).isNotEqualTo(refreshToken);
        String refreshedAccessToken = refreshedJson.get("access_token").asText();

        // 9. Déconnexion & révocation via POST /api/auth/logout
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + refreshedAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + rotatedRefreshToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedOut").value(true))
                .andExpect(jsonPath("$.endSessionUrl").isNotEmpty());
    }

    private static void createOAuth2Tables(JdbcTemplate jdbcTemplate) {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V126__multi_instance_shared_state.sql"))
                .execute(jdbcTemplate.getDataSource());
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS oauth2_registered_client (
                    id VARCHAR(100) NOT NULL PRIMARY KEY,
                    client_id VARCHAR(100) NOT NULL,
                    client_id_issued_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
                    client_secret VARCHAR(200) DEFAULT NULL,
                    client_secret_expires_at TIMESTAMPTZ DEFAULT NULL,
                    client_name VARCHAR(200) NOT NULL,
                    client_authentication_methods VARCHAR(1000) NOT NULL,
                    authorization_grant_types VARCHAR(1000) NOT NULL,
                    redirect_uris VARCHAR(1000) DEFAULT NULL,
                    post_logout_redirect_uris VARCHAR(1000) DEFAULT NULL,
                    scopes VARCHAR(1000) NOT NULL,
                    client_settings VARCHAR(2000) NOT NULL,
                    token_settings VARCHAR(2000) NOT NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS oauth2_authorization (
                    id VARCHAR(100) NOT NULL PRIMARY KEY,
                    registered_client_id VARCHAR(100) NOT NULL,
                    principal_name VARCHAR(200) NOT NULL,
                    authorization_grant_type VARCHAR(100) NOT NULL,
                    authorized_scopes VARCHAR(1000) DEFAULT NULL,
                    attributes TEXT DEFAULT NULL,
                    state VARCHAR(500) DEFAULT NULL,
                    authorization_code_value TEXT DEFAULT NULL,
                    authorization_code_issued_at TIMESTAMPTZ DEFAULT NULL,
                    authorization_code_expires_at TIMESTAMPTZ DEFAULT NULL,
                    authorization_code_metadata TEXT DEFAULT NULL,
                    access_token_value TEXT DEFAULT NULL,
                    access_token_issued_at TIMESTAMPTZ DEFAULT NULL,
                    access_token_expires_at TIMESTAMPTZ DEFAULT NULL,
                    access_token_metadata TEXT DEFAULT NULL,
                    access_token_type VARCHAR(100) DEFAULT NULL,
                    access_token_scopes VARCHAR(1000) DEFAULT NULL,
                    oidc_id_token_value TEXT DEFAULT NULL,
                    oidc_id_token_issued_at TIMESTAMPTZ DEFAULT NULL,
                    oidc_id_token_expires_at TIMESTAMPTZ DEFAULT NULL,
                    oidc_id_token_metadata TEXT DEFAULT NULL,
                    refresh_token_value TEXT DEFAULT NULL,
                    refresh_token_issued_at TIMESTAMPTZ DEFAULT NULL,
                    refresh_token_expires_at TIMESTAMPTZ DEFAULT NULL,
                    refresh_token_metadata TEXT DEFAULT NULL,
                    user_code_value TEXT DEFAULT NULL,
                    user_code_issued_at TIMESTAMPTZ DEFAULT NULL,
                    user_code_expires_at TIMESTAMPTZ DEFAULT NULL,
                    user_code_metadata TEXT DEFAULT NULL,
                    device_code_value TEXT DEFAULT NULL,
                    device_code_issued_at TIMESTAMPTZ DEFAULT NULL,
                    device_code_expires_at TIMESTAMPTZ DEFAULT NULL,
                    device_code_metadata TEXT DEFAULT NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS oauth2_authorization_consent (
                    registered_client_id VARCHAR(100) NOT NULL,
                    principal_name VARCHAR(200) NOT NULL,
                    authorities VARCHAR(1000) NOT NULL,
                    PRIMARY KEY (registered_client_id, principal_name)
                )
                """);
    }

    private static String s256Challenge(String verifier) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    }
}
