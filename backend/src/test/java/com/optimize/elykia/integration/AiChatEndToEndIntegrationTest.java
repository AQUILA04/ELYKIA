package com.optimize.elykia.integration;

import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import com.optimize.common.securities.service.UserAuthorizedDeviceService;
import com.optimize.elykia.ai.application.AiProviderConfigService;
import com.optimize.elykia.ai.application.AiUserContextBuilder;
import com.optimize.elykia.ai.domain.AiUserContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Démarrage avec l'IA activée et la configuration de production (Flyway, fournisseur stub),
 * puis conversation réelle en HTTP : réponse simple et streaming SSE jusqu'à la base.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.location=file:src/main/resources/application.yml",
        "spring.jpa.hibernate.ddl-auto=none",
        "elykia.ai.enabled=true",
        // La base de test est partagée : petite réserve, rendue dès la fin de la classe.
        "spring.datasource.hikari.maximum-pool-size=5",
        "spring.datasource.hikari.minimum-idle=0",
        "NOTIFICATION_HUB_ENABLED=false",
        "JWT_SECRET=dGVzdC1vbmx5LWp3dC1zZWNyZXQtZm9yLWVseWtpYS1haS1lbmQtdG8tZW5kLXRlc3RzLTAxMjM0NTY3ODk="
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AiChatEndToEndIntegrationTest {

    /** Base vierge dédiée : Flyway doit y partir de zéro, comme à une installation. */
    @DynamicPropertySource
    static void ownDatabase(DynamicPropertyRegistry registry) throws Exception {
        // Appel explicite plutôt qu'héritage : la base partagée ne doit pas l'emporter.
        IntegrationTestSupport.registerContainerProperties(registry);
        try (Connection connection = DriverManager.getConnection(IntegrationTestSupport.jdbcUrl("elykia_test"), "elykia", "elykia");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS elykia_ai_e2e WITH (FORCE)");
            statement.execute("CREATE DATABASE elykia_ai_e2e");
        }
        registry.add("spring.datasource.url", () -> IntegrationTestSupport.jdbcUrl("elykia_ai_e2e"));
        registry.add("security.auth.oauth2.embedded.jwk-private-key-pem", AiChatEndToEndIntegrationTest::generateTestRsaPem);
    }

    private static String generateTestRsaPem() {
        try {
            var gen = java.security.KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            String b64 = java.util.Base64.getMimeEncoder(64, "\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII))
                    .encodeToString(gen.generateKeyPair().getPrivate().getEncoded());
            return "-----BEGIN PRIVATE KEY-----\n" + b64 + "\n-----END PRIVATE KEY-----\n";
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de générer la clé RSA de test", e);
        }
    }

    @LocalServerPort private int port;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private AiProviderConfigService providerConfigService;
    @MockitoBean private UserDetailsServiceImpl userDetailsService;
    @MockitoBean private AiUserContextBuilder userContextBuilder;
    @MockitoBean private UserAuthorizedDeviceService deviceService;

    private final HttpClient http = HttpClient.newHttpClient();
    private String token;

    @BeforeEach
    void authenticate() {
        when(userDetailsService.loadUserByUsername(anyString())).thenReturn(new User("admin", "x",
                List.of(new SimpleGrantedAuthority("ROLE_AI_CHAT"), new SimpleGrantedAuthority("ROLE_ADMIN"))));
        when(userContextBuilder.build()).thenReturn(AiUserContext.builder()
                .userId(1L).username("admin").profil("ADMIN").roles(Set.of("ROLE_ADMIN"))
                .today(LocalDate.now()).build());
        token = jwtUtils.generateTokenFromUsername("admin");
    }

    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private String newConversation() throws Exception {
        HttpResponse<String> response = call("POST", "/api/v1/ai/conversations", "{}");
        assertThat(response.statusCode()).as(response.body()).isBetween(200, 201);
        return new ObjectMapper().readTree(response.body()).path("data").path("id").asString();
    }

    @Test
    void answersADataQuestionOverHttpAndSse() throws Exception {
        assertThat(providerConfigService.getActiveProvider().provider()).isEqualTo("stub");
        String payload = "{\"conversationId\":\"" + newConversation() + "\",\"message\":\"Recouvrement de la semaine\"}";

        HttpResponse<String> reply = call("POST", "/api/v1/ai/chat", payload);
        assertThat(reply.statusCode()).as(reply.body()).isEqualTo(200);
        assertThat(reply.body()).contains("\"intent\":\"DATA\"");

        HttpResponse<String> stream = call("POST", "/api/v1/ai/chat/stream", payload);
        assertThat(stream.statusCode()).as(stream.body()).isEqualTo(200);
        assertThat(stream.body()).contains("event:data").contains("event:token").contains("event:done")
                .doesNotContain("event:error");
    }

    @Test
    void answersAGuideQuestionAndListsProvidersWithoutSecrets() throws Exception {
        String payload = "{\"conversationId\":\"" + newConversation()
                + "\",\"message\":\"Comment faire une vente à crédit ?\"}";

        HttpResponse<String> stream = call("POST", "/api/v1/ai/chat/stream", payload);
        assertThat(stream.body()).contains("event:sources").contains("event:done").doesNotContain("event:error");

        HttpResponse<String> providers = call("GET", "/api/v1/ai/admin/providers", null);
        assertThat(providers.statusCode()).as(providers.body()).isEqualTo(200);
        assertThat(providers.body()).contains("\"stub\"").doesNotContain("apiKeyEncrypted");
    }
}
