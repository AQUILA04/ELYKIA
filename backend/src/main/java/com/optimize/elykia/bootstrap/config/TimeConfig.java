package com.optimize.elykia.bootstrap.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Horloge de l'application. Le code métier lit la date par cette horloge (`LocalDate.now(clock)`) et non par
 * l'horloge du système : un test lui donne une date fixe et passe à n'importe quel moment de l'année.
 */
@Configuration
public class TimeConfig {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock clock() {
        return Clock.system(ZoneId.of("Africa/Lome"));
    }
}
