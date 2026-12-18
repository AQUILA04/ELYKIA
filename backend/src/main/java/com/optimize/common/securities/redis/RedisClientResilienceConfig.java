package com.optimize.common.securities.redis;

import io.lettuce.core.ClientOptions;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientConfigurationBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Commandes refusées tout de suite quand la connexion est coupée, au lieu d'attendre le délai. */
@Configuration
public class RedisClientResilienceConfig {

    @Bean
    LettuceClientConfigurationBuilderCustomizer rejectWhenDisconnected() {
        return builder -> builder.clientOptions(ClientOptions.builder()
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                .build());
    }
}
