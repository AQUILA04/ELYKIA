package com.optimize.common.securities.security.oauth2;

import com.optimize.common.securities.config.ClusterInitLock;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.optimize.common.securities.security.facade.AuthSource;
import com.optimize.common.securities.security.facade.EmbeddedCustomerTokenIssuer;
import com.optimize.common.securities.security.facade.IssuedTokenPair;
import com.optimize.common.securities.security.facade.OAuth2TokenRevocationHandler;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import com.optimize.common.securities.security.jwt.exception.TokenRefreshException;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.security.jackson.SecurityJacksonModules;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.jackson.OAuth2AuthorizationServerJacksonModule;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.JwtGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2AccessTokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationConverter;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Serveur d'autorisation OAuth 2.1 / OIDC embarqué dans ELYKIA (Spring Security 7.2).
 * <p>
 * Activé uniquement lorsque {@code security.auth.mode != JWT} et
 * {@code security.auth.oauth2.provider == EMBEDDED}.
 * Impose PKCE S256 pour tous les clients publics, rotation stricte des refresh tokens,
 * signatures RS256 avec rotation JWKS et persistance PostgreSQL.
 */
@Configuration
@ConditionalOnExpression(
        "!'JWT'.equalsIgnoreCase('${security.auth.mode:HYBRID}') " +
        "and 'EMBEDDED'.equalsIgnoreCase('${security.auth.oauth2.provider:EMBEDDED}')"
)
public class EmbeddedOAuth2AuthorizationServerConfig {

    private static final Logger log = LoggerFactory.getLogger(EmbeddedOAuth2AuthorizationServerConfig.class);

    @Bean
    public JWKSource<SecurityContext> embeddedJwkSource(SecurityAuthProperties properties) {
        return RsaJwkSourceProvider.create(properties.getOauth2().getEmbedded());
    }

    @Bean
    public JwtEncoder embeddedJwtEncoder(JWKSource<SecurityContext> embeddedJwkSource) {
        return new NimbusJwtEncoder(embeddedJwkSource);
    }

    @Bean(name = "elykiaOAuth2JwtDecoder")
    public JwtDecoder embeddedOAuth2JwtDecoder(
            JWKSource<SecurityContext> embeddedJwkSource,
            SecurityAuthProperties properties) {
        var oauth2 = properties.getOauth2();
        var embedded = oauth2.getEmbedded();
        NimbusJwtDecoder decoder = (NimbusJwtDecoder) OAuth2AuthorizationServerConfiguration.jwtDecoder(embeddedJwkSource);
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(new JwtTimestampValidator(Duration.ofSeconds(Math.max(0L, oauth2.getClockSkewSeconds()))));
        validators.add(new JwtIssuerValidator(embedded.getIssuer().trim()));
        validators.add(new AudienceJwtValidator(
                oauth2.getExpectedAudiences(),
                oauth2.isEnforceAudience(),
                oauth2.isAllowAzpAsAudienceFallback()
        ));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators));
        return decoder;
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings(SecurityAuthProperties properties) {
        return AuthorizationServerSettings.builder()
                .issuer(properties.getOauth2().getEmbedded().getIssuer().trim())
                .build();
    }

    @Bean
    @DependsOnDatabaseInitialization
    public RegisteredClientRepository registeredClientRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcRegisteredClientRepository(jdbcTemplate);
    }

    @Bean
    @DependsOnDatabaseInitialization
    public OAuth2AuthorizationService oauth2AuthorizationService(
            JdbcTemplate jdbcTemplate,
            RegisteredClientRepository registeredClientRepository) {
        JdbcOAuth2AuthorizationService service = new JdbcOAuth2AuthorizationService(jdbcTemplate, registeredClientRepository);

        ClassLoader classLoader = EmbeddedOAuth2AuthorizationServerConfig.class.getClassLoader();
        BasicPolymorphicTypeValidator.Builder ptvBuilder = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType(UserDetailsImpl.class);

        JsonMapper jsonMapper = JsonMapper.builder()
                .addModules(SecurityJacksonModules.getModules(classLoader, ptvBuilder))
                .addModule(new OAuth2AuthorizationServerJacksonModule())
                .addMixIn(UserDetailsImpl.class, UserDetailsImplJacksonMixin.class)
                .build();

        service.setAuthorizationRowMapper(
                new JdbcOAuth2AuthorizationService.JsonMapperOAuth2AuthorizationRowMapper(registeredClientRepository, jsonMapper));
        service.setAuthorizationParametersMapper(
                new JdbcOAuth2AuthorizationService.JsonMapperOAuth2AuthorizationParametersMapper(jsonMapper));
        return service;
    }

    @Bean
    @DependsOnDatabaseInitialization
    public OAuth2AuthorizationConsentService oauth2AuthorizationConsentService(
            JdbcTemplate jdbcTemplate,
            RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationConsentService(jdbcTemplate, registeredClientRepository);
    }

    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> embeddedJwtTokenCustomizer() {
        return context -> {
            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                Set<String> audiences = new LinkedHashSet<>();
                audiences.add("elykia-api");
                if (context.getRegisteredClient() != null && StringUtils.hasText(context.getRegisteredClient().getClientId())) {
                    audiences.add(context.getRegisteredClient().getClientId());
                }
                context.getClaims().audience(new ArrayList<>(audiences));
                context.getClaims().id(UUID.randomUUID().toString());
            }

            Authentication principal = context.getPrincipal();
            if (principal != null && principal.getPrincipal() instanceof UserDetailsImpl details) {
                context.getClaims().claim("preferred_username", details.getUsername());
                if (StringUtils.hasText(details.getEmail())) {
                    context.getClaims().claim("email", details.getEmail());
                    context.getClaims().claim("email_verified", true);
                }
                if (StringUtils.hasText(details.getProfil())) {
                    context.getClaims().claim("elykia_profil", details.getProfil());
                }
                if (details.getAgencyId() != null) {
                    context.getClaims().claim("elykia_agency_id", details.getAgencyId());
                }
            }
        };
    }

    @Bean
    public OAuth2TokenGenerator<?> embeddedOAuth2TokenGenerator(
            JwtEncoder embeddedJwtEncoder,
            OAuth2TokenCustomizer<JwtEncodingContext> embeddedJwtTokenCustomizer,
            Clock clock) {
        JwtGenerator jwtGenerator = new JwtGenerator(embeddedJwtEncoder);
        jwtGenerator.setJwtCustomizer(embeddedJwtTokenCustomizer);
        OAuth2AccessTokenGenerator accessTokenGenerator = new OAuth2AccessTokenGenerator();
        StringKeyGenerator refreshKeyGen = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 96);
        OAuth2TokenGenerator<OAuth2RefreshToken> rotatingRefreshTokenGenerator = (OAuth2TokenContext context) -> {
            if (!OAuth2TokenType.REFRESH_TOKEN.equals(context.getTokenType())) {
                return null;
            }
            RegisteredClient registeredClient = context.getRegisteredClient();
            if (registeredClient == null
                    || !registeredClient.getAuthorizationGrantTypes().contains(AuthorizationGrantType.REFRESH_TOKEN)) {
                return null;
            }
            Instant issuedAt = Instant.now(clock);
            Duration ttl = registeredClient.getTokenSettings().getRefreshTokenTimeToLive();
            Instant expiresAt = issuedAt.plus(ttl != null ? ttl : Duration.ofDays(30));
            return new OAuth2RefreshToken(refreshKeyGen.generateKey(), issuedAt, expiresAt);
        };
        return new DelegatingOAuth2TokenGenerator(jwtGenerator, accessTokenGenerator, rotatingRefreshTokenGenerator);
    }

    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerSecurityFilterChain(
            HttpSecurity http,
            CorsConfigurationSource corsConfigurationSource,
            JwtDecoder elykiaOAuth2JwtDecoder,
            RegisteredClientRepository registeredClientRepository) throws Exception {

        OAuth2AuthorizationServerConfigurer authorizationServerConfigurer = new OAuth2AuthorizationServerConfigurer();
        RequestMatcher endpointsMatcher = authorizationServerConfigurer.getEndpointsMatcher();
        RequestMatcher loginMatcher = PathPatternRequestMatcher.withDefaults().matcher("/oauth2/login");

        http
                .securityMatcher(new OrRequestMatcher(endpointsMatcher, loginMatcher))
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                )
                .with(authorizationServerConfigurer, sas -> sas
                        .oidc(Customizer.withDefaults())
                        .clientAuthentication(clientAuth -> clientAuth
                                .authenticationConverter(publicClientRefreshAuthenticationConverter())
                                .authenticationProvider(publicClientRefreshAuthenticationProvider(registeredClientRepository))
                        )
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/oauth2/login").permitAll()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/oauth2/login")
                        .loginProcessingUrl("/oauth2/login")
                        .permitAll()
                )
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/oauth2/login"),
                                new MediaTypeRequestMatcher(MediaType.TEXT_HTML)
                        )
                )
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.decoder(elykiaOAuth2JwtDecoder))
                );

        return http.build();
    }

    private static AuthenticationConverter publicClientRefreshAuthenticationConverter() {
        return request -> {
            if (!"POST".equalsIgnoreCase(request.getMethod())) {
                return null;
            }
            if (StringUtils.hasText(request.getHeader("Authorization"))
                    || StringUtils.hasText(request.getParameter("client_secret"))) {
                return null;
            }
            String clientId = request.getParameter("client_id");
            if (!StringUtils.hasText(clientId)) {
                return null;
            }
            String grantType = request.getParameter("grant_type");
            boolean isPublicRefresh = AuthorizationGrantType.REFRESH_TOKEN.getValue().equals(grantType)
                    && StringUtils.hasText(request.getParameter("refresh_token"));
            boolean isPublicRevoke = request.getRequestURI() != null
                    && request.getRequestURI().endsWith("/oauth2/revoke")
                    && StringUtils.hasText(request.getParameter("token"));
            if (!isPublicRefresh && !isPublicRevoke) {
                return null;
            }
            return new OAuth2ClientAuthenticationToken(
                    clientId.trim(),
                    ClientAuthenticationMethod.NONE,
                    null,
                    Map.of("elykia_public_refresh_or_revoke", true));
        };
    }

    private static AuthenticationProvider publicClientRefreshAuthenticationProvider(
            RegisteredClientRepository registeredClientRepository) {
        return new AuthenticationProvider() {
            @Override
            public Authentication authenticate(Authentication authentication) {
                OAuth2ClientAuthenticationToken clientAuth = (OAuth2ClientAuthenticationToken) authentication;
                if (!ClientAuthenticationMethod.NONE.equals(clientAuth.getClientAuthenticationMethod())
                        || !Boolean.TRUE.equals(clientAuth.getAdditionalParameters().get("elykia_public_refresh_or_revoke"))) {
                    return null;
                }
                String clientId = clientAuth.getPrincipal().toString();
                RegisteredClient registeredClient = registeredClientRepository.findByClientId(clientId);
                if (registeredClient == null
                        || !registeredClient.getClientAuthenticationMethods().contains(ClientAuthenticationMethod.NONE)
                        || !registeredClient.getAuthorizationGrantTypes().contains(AuthorizationGrantType.REFRESH_TOKEN)) {
                    throw new OAuth2AuthenticationException(new OAuth2Error(
                            OAuth2ErrorCodes.INVALID_CLIENT,
                            "Public client refresh/revocation not authorized for client_id=" + clientId,
                            null));
                }
                return new OAuth2ClientAuthenticationToken(registeredClient, ClientAuthenticationMethod.NONE, null);
            }

            @Override
            public boolean supports(Class<?> authentication) {
                return OAuth2ClientAuthenticationToken.class.isAssignableFrom(authentication);
            }
        };
    }

    @Bean
    public ApplicationRunner embeddedOAuth2ClientRegistrar(
            RegisteredClientRepository repository,
            SecurityAuthProperties properties,
            ClusterInitLock clusterInitLock) {
        return args -> clusterInitLock.run(() -> {
            var embedded = properties.getOauth2().getEmbedded();
            upsertPublicPkceClient(
                    repository,
                    "elykia-web-client",
                    embedded.getWebClientId(),
                    "ELYKIA Admin Web",
                    embedded.getWebRedirectUris(),
                    embedded.getWebPostLogoutRedirectUris(),
                    embedded
            );
            upsertPublicPkceClient(
                    repository,
                    "elykia-mobile-client",
                    embedded.getMobileClientId(),
                    "ELYKIA Mobile Terrain",
                    embedded.getMobileRedirectUris(),
                    embedded.getMobilePostLogoutRedirectUris(),
                    embedded
            );
            upsertPublicPkceClient(
                    repository,
                    "elykia-customer-client",
                    embedded.getCustomerClientId(),
                    "ELYKIA Espace Client",
                    embedded.getCustomerRedirectUris(),
                    embedded.getCustomerPostLogoutRedirectUris(),
                    embedded
            );
            log.info("Registered embedded OAuth 2.1 PKCE public clients: web={}, mobile={}, customer={}",
                    embedded.getWebClientId(), embedded.getMobileClientId(), embedded.getCustomerClientId());
        });
    }

    @Bean
    public OAuth2TokenRevocationHandler embeddedOAuth2RevocationHandler(
            OAuth2AuthorizationService authorizationService,
            JdbcTemplate jdbcTemplate,
            SecurityAuthProperties properties) {
        return new OAuth2TokenRevocationHandler() {
            @Override
            public void revoke(Authentication authentication, String refreshToken) {
                if (!StringUtils.hasText(refreshToken)) {
                    return;
                }
                OAuth2Authorization authorization = authorizationService.findByToken(refreshToken, OAuth2TokenType.REFRESH_TOKEN);
                if (authorization != null) {
                    authorizationService.remove(authorization);
                }
            }

            @Override
            public void revokeAllForPrincipal(String principalName) {
                if (!StringUtils.hasText(principalName)) {
                    throw new IllegalArgumentException("Le compte OAuth2 à révoquer est obligatoire.");
                }
                jdbcTemplate.update("DELETE FROM oauth2_authorization WHERE principal_name = ?", principalName.trim());
            }

            @Override
            public String resolveEndSessionUrl(String idTokenHint, String postLogoutRedirectUri) {
                String issuer = stripTrailingSlash(properties.getOauth2().getEmbedded().getIssuer());
                UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(issuer + "/connect/logout");
                if (StringUtils.hasText(idTokenHint)) {
                    builder.queryParam("id_token_hint", idTokenHint);
                }
                if (StringUtils.hasText(postLogoutRedirectUri)) {
                    builder.queryParam("post_logout_redirect_uri", postLogoutRedirectUri);
                }
                return builder.build().toUriString();
            }
        };
    }

    @Bean
    public EmbeddedCustomerTokenIssuer embeddedCustomerTokenIssuer(
            JwtEncoder embeddedJwtEncoder,
            OAuth2AuthorizationService authorizationService,
            RegisteredClientRepository registeredClientRepository,
            UserDetailsServiceImpl userDetailsService,
            SecurityAuthProperties properties,
            Clock clock) {
        return new EmbeddedCustomerTokenIssuer() {
            @Override
            public IssuedTokenPair issueForCustomer(Authentication authentication) {
                var embedded = properties.getOauth2().getEmbedded();
                RegisteredClient customerClient = registeredClientRepository.findByClientId(embedded.getCustomerClientId());
                if (customerClient == null) {
                    throw new IllegalStateException("Client OAuth2 elykia-customer introuvable.");
                }
                UserDetailsImpl details = (UserDetailsImpl) authentication.getPrincipal();
                Instant now = Instant.now(clock);
                Instant accessExpiry = now.plus(Duration.ofMinutes(Math.max(1L, embedded.getAccessTokenTtlMinutes())));
                Instant refreshExpiry = now.plus(Duration.ofDays(Math.max(1L, embedded.getRefreshTokenTtlDays())));

                JwtClaimsSet claims = JwtClaimsSet.builder()
                        .issuer(embedded.getIssuer().trim())
                        .subject(details.getUsername())
                        .audience(List.of("elykia-api", customerClient.getClientId()))
                        .issuedAt(now)
                        .expiresAt(accessExpiry)
                        .id(UUID.randomUUID().toString())
                        .claim("preferred_username", details.getUsername())
                        .claim("elykia_profil", details.getProfil())
                        .claim("scope", "openid profile")
                        .build();

                Jwt encoded = embeddedJwtEncoder.encode(JwtEncoderParameters.from(claims));
                String refreshValue = UUID.randomUUID().toString() + "." + UUID.randomUUID();

                OAuth2AccessToken accessToken = new OAuth2AccessToken(
                        OAuth2AccessToken.TokenType.BEARER,
                        encoded.getTokenValue(),
                        now,
                        accessExpiry,
                        Set.of(OidcScopes.OPENID, OidcScopes.PROFILE)
                );
                OAuth2RefreshToken refreshToken = new OAuth2RefreshToken(refreshValue, now, refreshExpiry);

                OAuth2Authorization authorization = OAuth2Authorization.withRegisteredClient(customerClient)
                        .id(UUID.randomUUID().toString())
                        .principalName(details.getUsername())
                        .authorizationGrantType(new AuthorizationGrantType("urn:elykia:customer-pin"))
                        .authorizedScopes(Set.of(OidcScopes.OPENID, OidcScopes.PROFILE))
                        .accessToken(accessToken)
                        .refreshToken(refreshToken)
                        .build();
                authorizationService.save(authorization);

                return new IssuedTokenPair(encoded.getTokenValue(), refreshValue, accessExpiry, AuthSource.OAUTH2_EMBEDDED);
            }

            @Override
            public IssuedTokenPair refreshForCustomer(String refreshToken) {
                if (!StringUtils.hasText(refreshToken)) {
                    throw new TokenRefreshException("", "Refresh token manquant.");
                }
                OAuth2Authorization existing = authorizationService.findByToken(refreshToken, OAuth2TokenType.REFRESH_TOKEN);
                if (existing == null || existing.getRefreshToken() == null
                        || existing.getRefreshToken().isInvalidated()
                        || existing.getRefreshToken().isExpired()) {
                    throw new TokenRefreshException(refreshToken, "Refresh token OAuth2 invalide ou expiré.");
                }
                String username = existing.getPrincipalName();
                // Rotation stricte : invalider l'ancienne autorisation avant d'en émettre une nouvelle
                authorizationService.remove(existing);
                UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                Authentication auth = new UsernamePasswordAuthenticationToken(
                        userDetails, null, userDetails.getAuthorities());
                return issueForCustomer(auth);
            }
        };
    }

    private void upsertPublicPkceClient(
            RegisteredClientRepository repository,
            String stableId,
            String clientId,
            String clientName,
            List<String> redirectUris,
            List<String> postLogoutUris,
            SecurityAuthProperties.EmbeddedProperties embedded) {
        RegisteredClient existing = repository.findByClientId(clientId);
        String id = existing != null ? existing.getId() : stableId;

        RegisteredClient.Builder builder = RegisteredClient.withId(id)
                .clientId(clientId)
                .clientName(clientName)
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(embedded.isRequirePkce())
                        .requireAuthorizationConsent(false)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(Duration.ofMinutes(Math.max(1L, embedded.getAccessTokenTtlMinutes())))
                        .refreshTokenTimeToLive(Duration.ofDays(Math.max(1L, embedded.getRefreshTokenTtlDays())))
                        .reuseRefreshTokens(embedded.isReuseRefreshTokens())
                        .build());

        if (redirectUris != null) {
            redirectUris.stream().filter(StringUtils::hasText).map(String::trim).forEach(builder::redirectUri);
        }
        if (postLogoutUris != null) {
            postLogoutUris.stream().filter(StringUtils::hasText).map(String::trim).forEach(builder::postLogoutRedirectUri);
        }
        if (StringUtils.hasText(embedded.getScopes())) {
            for (String scope : embedded.getScopes().trim().split("\\s+")) {
                if (StringUtils.hasText(scope)) {
                    builder.scope(scope.trim());
                }
            }
        } else {
            builder.scope(OidcScopes.OPENID).scope(OidcScopes.PROFILE).scope(OidcScopes.EMAIL);
        }

        repository.save(builder.build());
    }

    private static String stripTrailingSlash(String url) {
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
