package com.optimize.elykia.notification.infrastructure.hub;

import com.optimize.elykia.notification.api.NotificationHubProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;

@Configuration
@Profile("e2e-system")
public class E2eNotificationHubConfig {

    @Bean
    @Primary
    public E2eNotificationHubOtpClient e2eNotificationHubOtpClient(
            NotificationHubProperties properties,
            Environment environment,
            ObjectMapper objectMapper,
            Clock clock) {
        return new E2eNotificationHubOtpClient(properties, environment, objectMapper, clock);
    }
}
