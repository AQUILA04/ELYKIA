package com.optimize.common.securities.redis;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** État partagé entre instances. La connexion elle-même relève de {@code spring.data.redis.*}. */
@Component
@ConfigurationProperties(prefix = "elykia.redis")
@Getter
@Setter
public class SharedRedisProperties {
    /** Faux : chaque instance garde ses compteurs et ses caches pour elle. */
    private boolean enabled = false;
    /** Préfixe des clés et des canaux. Différent pour chaque environnement qui partage un Redis. */
    private String keyPrefix = "elykia:";
}
