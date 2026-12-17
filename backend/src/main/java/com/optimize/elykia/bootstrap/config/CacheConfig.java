package com.optimize.elykia.bootstrap.config;


import com.optimize.common.securities.redis.SharedRedis;
import com.optimize.elykia.shared.cache.CacheNames;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public CacheManager cacheManager(SharedRedis redis) {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(
                CacheNames.PROMOTERS,
                CacheNames.ARTICLES_ENABLED_LIST,
                CacheNames.ARTICLES_ALL_LIST,
                CacheNames.ARTICLES_PAGE,
                CacheNames.ARTICLES_ENABLED_PAGE,
                CacheNames.TEAM_YEARLY_SUMMARY,
                CacheNames.COMPANY_PROFILE,
                CacheNames.COMPANY_LOGO,
                CacheNames.COMPANY_LOGO_MARK,
                CacheNames.NAVIGATION_ATTENTION,
                CacheNames.NAVIGATION_BADGES,
                com.optimize.elykia.client.config.ClientCacheNames.CLIENTS_BY_COMMERCIAL_PAGE,
                com.optimize.elykia.client.config.ClientCacheNames.CLIENTS_PAGE
        );
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(500)
                .expireAfterWrite(5, TimeUnit.MINUTES));
        DistributedCacheManager distributed = new DistributedCacheManager(cacheManager, redis);
        distributed.listen();
        return distributed;
    }
}
