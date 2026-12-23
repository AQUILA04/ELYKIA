package com.optimize.common.securities.security.oauth2;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;

/**
 * La session du formulaire {@code /oauth2/login} est en base : la page, l'envoi des identifiants
 * et la redirection vers {@code /oauth2/authorize} peuvent atteindre des instances différentes.
 * L'API reste sans session.
 */
@Configuration
@ConditionalOnExpression(
        "!'JWT'.equalsIgnoreCase('${security.auth.mode:HYBRID}') " +
        "and 'EMBEDDED'.equalsIgnoreCase('${security.auth.oauth2.provider:EMBEDDED}')"
)
@EnableJdbcHttpSession
public class EmbeddedOAuth2SessionConfig {
}
