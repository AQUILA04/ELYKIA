package com.optimize.common.securities.security;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.optimize.common.securities.security.agency.AgencyScopeFilter;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import com.optimize.common.securities.security.jwt.AuthEntryPointJwt;
import com.optimize.common.securities.security.jwt.DeviceAuthorizationFilter;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class WebSecurityConfig {

    @Autowired
    UserDetailsServiceImpl userDetailsService;

    @Value(value = "${security.config.allow-origin:http://localhost:4200}")
    private String allowedOrigin = "http://localhost:4200";

    @Autowired
    private AuthEntryPointJwt unauthorizedHandler;

    @Autowired
    private DeviceAuthorizationFilter deviceAuthorizationFilter;

    @Autowired
    private ObjectProvider<AgencyScopeFilter> agencyScopeFilterProvider;

    @Autowired
    private ObjectProvider<PasswordEncoder> passwordEncoderProvider;

    @Autowired
    private SecurityAuthFacade securityAuthFacade;

    @Value(value = "${security.licence.vendor-key:}")
    private String licenceVendorKey;

    @Bean
    public UnifiedBearerAuthenticationFilter unifiedBearerAuthenticationFilter() {
        return new UnifiedBearerAuthenticationFilter(securityAuthFacade);
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoderProvider.getObject());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    /**
     * Bean pour la configuration CORS.
     * Définit quelles origines, méthodes et en-têtes sont autorisés (sans wildcard @CrossOrigin).
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> allowedOrigins = Arrays.asList(allowedOrigin.split(","));
        configuration.setAllowedOrigins(allowedOrigins.stream().map(String::trim).toList());
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("ETag", "Cache-Control", "Retry-After"));
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        UnifiedBearerAuthenticationFilter bearerFilter = unifiedBearerAuthenticationFilter();

        http.cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .contentTypeOptions(contentType -> {})
                        .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                )
                .exceptionHandling(exception -> exception.authenticationEntryPoint(unauthorizedHandler))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth ->
                        auth
                                // Fin de flux SSE : la requête d'origine est déjà authentifiée et autorisée.
                                .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                                // Sinon un refus (403) redirigé vers /error ressort en 401 et déconnecte l'utilisateur.
                                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                                .requestMatchers(
                                        "/api/auth/me",
                                        "/api/auth/logout").authenticated()
                                .requestMatchers("/api/public/**",
                                        "/api/auth/config",
                                        "/api/auth/signin",
                                        "/api/auth/signup",
                                        "/api/auth/refreshtoken",
                                        "/i18n/**",
                                        "/content/**",
                                        "/v3/api-docs/swagger-config/**",
                                        "/v3/api-docs/**",
                                        "/v2/api-docs/**",
                                        "/",
                                        "/swagger-ui/**",
                                        "/apidoc/**",
                                        "/swagger-resources/**",
                                        "/actuator/**",
                                        "/api/v1/customer/app/release/**",
                                        "/api/v1/mobile/app/release/**",
                                        "/api/licences/renew",
                                        "/api/licences/validate",
                                        "/api/customer/auth/**",
                                        "/api/v2/mobile/activity-logs",
                                        "/api/v1/paygate/callbacks",
                                        "/swagger-ui.html").permitAll()
                                // Lecture booléenne utilisée avant connexion (web, espace client).
                                .requestMatchers(HttpMethod.GET, "/api/parameters/enabled/**").permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/parameters/**")
                                        .access(ParameterAccess.staff())
                                .requestMatchers("/api/parameters/**")
                                        .access(ParameterAccess.supervisor())
                                // Opérations de l'éditeur, possibles sans session (licence expirée).
                                .requestMatchers(
                                        "/api/licences/create",
                                        "/api/licences/deploy",
                                        "/api/licences/initialize")
                                        .access(new VendorKeyAuthorizationManager(licenceVendorKey))
                                .anyRequest().authenticated()
                );

        http.authenticationProvider(authenticationProvider());
        http.addFilterBefore(bearerFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterAfter(deviceAuthorizationFilter, UnifiedBearerAuthenticationFilter.class);
        agencyScopeFilterProvider.ifAvailable(
                filter -> http.addFilterAfter(filter, DeviceAuthorizationFilter.class));

        return http.build();
    }
}