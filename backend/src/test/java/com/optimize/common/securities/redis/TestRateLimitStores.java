package com.optimize.common.securities.redis;

import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

public final class TestRateLimitStores {

    private TestRateLimitStores() {
    }

    /** Redis désactivé : les limiteurs utilisent leurs compteurs locaux. */
    public static SharedRateLimitStore local() {
        return new SharedRateLimitStore(new SharedRedis(new SharedRedisProperties(),
                new StaticListableBeanFactory().getBeanProvider(StringRedisTemplate.class)));
    }
}
