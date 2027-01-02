package com.optimize.common.securities.security;

import com.optimize.elykia.OptimizeElykiaCoreApplication;
import com.optimize.elykia.integration.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.FileSystemResource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Un vrai Tomcat : MockMvc n'applique aucune limite d'en-tête. */
@SpringBootTest(classes = OptimizeElykiaCoreApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class LargeAuthorizationHeaderIntegrationTest extends IntegrationTestSupport {

    private static final String KEY = "server.max-http-request-header-size";

    /** La configuration de test remplace celle livrée : on reprend la valeur livrée. */
    @DynamicPropertySource
    static void shippedLimit(DynamicPropertyRegistry registry) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new FileSystemResource("src/main/resources/application.yml"));
        String limit = yaml.getObject().getProperty(KEY, "8KB");
        registry.add(KEY, () -> limit);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
    }

    @LocalServerPort private int port;

    @Test
    void acceptsAHeaderLargerThanTheTomcatDefault() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/public/company/branding"))
                .header("X-Padding", "a".repeat(16_000))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode());
    }

    /** Seul un vrai serveur rejoue la requête sur /error. */
    @Test
    void errorPageIsNotTurnedIntoUnauthorized() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/public/inconnu")).build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(404, response.statusCode());
    }
}
