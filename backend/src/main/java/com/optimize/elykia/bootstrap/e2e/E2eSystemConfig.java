package com.optimize.elykia.bootstrap.e2e;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuration dédiée exclusivement au profil {@code e2e-system}.
 * Jamais chargée en {@code prod}, {@code uat} ni {@code formation}.
 */
@Configuration
@Profile("e2e-system")
public class E2eSystemConfig {

    @Bean
    @Primary
    public MutableTestClock mutableTestClock() {
        return new MutableTestClock();
    }

    @Bean
    @Order(0)
    public SecurityFilterChain e2eControlSecurityFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher("/api/e2e-control/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }
}
