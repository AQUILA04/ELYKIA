package com.optimize.elykia.bootstrap.config;

import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import jakarta.annotation.Priority;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true", matchIfMissing = true)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        bearerFormat = "JWT",
        scheme = "bearer"
)
@Priority(1)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SwaggerConfig {

    @Bean
    public OpenAPI elykiaOpenAPI(SecurityAuthFacade securityAuthFacade) {
        OpenAPI openAPI = new OpenAPI()
                .info(new Info().title("Elykia Service API")
                        .description("API pour la gestion des ventes à crédit, tontines et stocks")
                        .version("v2.36.0")
                        .license(new License().name("Apache 2.0").url("http://springdoc.org")))
                .externalDocs(new ExternalDocumentation()
                        .description("")
                        .url(""));

        var config = securityAuthFacade.getPublicAuthConfig("web");
        if (config.oauth2Enabled() && config.oauth2() != null
                && config.oauth2().authorizationEndpoint() != null
                && config.oauth2().tokenEndpoint() != null) {
            io.swagger.v3.oas.models.security.SecurityScheme oauth2Scheme =
                    new io.swagger.v3.oas.models.security.SecurityScheme()
                            .type(io.swagger.v3.oas.models.security.SecurityScheme.Type.OAUTH2)
                            .flows(new OAuthFlows().authorizationCode(
                                    new OAuthFlow()
                                            .authorizationUrl(config.oauth2().authorizationEndpoint())
                                            .tokenUrl(config.oauth2().tokenEndpoint())
                                            .scopes(new Scopes()
                                                    .addString("openid", "OpenID Connect")
                                                    .addString("profile", "Profil utilisateur")
                                                    .addString("email", "Adresse email"))
                            ));
            openAPI.components(new Components().addSecuritySchemes("oauth2Auth", oauth2Scheme));
        }
        return openAPI;
    }
}
