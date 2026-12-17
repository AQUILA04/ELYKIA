package com.optimize.elykia.bootstrap.config;

import com.optimize.common.securities.redis.SharedRedis;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Caches locaux dont les évictions sont annoncées aux autres instances par Redis.
 * Une annonce vide le cache entier chez les autres : ils sont petits et expirent en cinq minutes.
 * Sans Redis, l'expiration reste le seul rattrapage.
 */
class DistributedCacheManager implements CacheManager {

    static final String CHANNEL = "cache-invalidation";

    private final CacheManager local;
    private final SharedRedis redis;
    private final String instanceId = UUID.randomUUID().toString();
    private final Map<String, Cache> caches = new ConcurrentHashMap<>();

    DistributedCacheManager(CacheManager local, SharedRedis redis) {
        this.local = local;
        this.redis = redis;
    }

    void listen() {
        redis.subscribe(CHANNEL, this::onMessage);
    }

    void onMessage(String message) {
        int separator = message.indexOf('|');
        if (separator < 0 || instanceId.equals(message.substring(0, separator))) {
            return;
        }
        Cache cache = local.getCache(message.substring(separator + 1));
        if (cache != null) {
            cache.clear();
        }
    }

    @Override
    public Cache getCache(String name) {
        Cache delegate = local.getCache(name);
        if (delegate == null) {
            return null;
        }
        return caches.computeIfAbsent(name, key -> new AnnouncingCache(delegate));
    }

    @Override
    public Collection<String> getCacheNames() {
        return local.getCacheNames();
    }

    /** Après le commit : une autre instance rechargerait sinon l'ancienne valeur. */
    private void announce(String cacheName) {
        if (!redis.isEnabled()) {
            return;
        }
        Runnable send = () -> redis.publish(CHANNEL, instanceId + "|" + cacheName);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private final class AnnouncingCache implements Cache {

        private final Cache delegate;

        private AnnouncingCache(Cache delegate) {
            this.delegate = delegate;
        }

        @Override
        public String getName() {
            return delegate.getName();
        }

        @Override
        public Object getNativeCache() {
            return delegate.getNativeCache();
        }

        @Override
        public ValueWrapper get(Object key) {
            return delegate.get(key);
        }

        @Override
        public <T> T get(Object key, Class<T> type) {
            return delegate.get(key, type);
        }

        @Override
        public <T> T get(Object key, Callable<T> valueLoader) {
            return delegate.get(key, valueLoader);
        }

        @Override
        public CompletableFuture<?> retrieve(Object key) {
            return delegate.retrieve(key);
        }

        @Override
        public <T> CompletableFuture<T> retrieve(Object key, Supplier<CompletableFuture<T>> valueLoader) {
            return delegate.retrieve(key, valueLoader);
        }

        @Override
        public void put(Object key, Object value) {
            delegate.put(key, value);
        }

        @Override
        public ValueWrapper putIfAbsent(Object key, Object value) {
            return delegate.putIfAbsent(key, value);
        }

        @Override
        public void evict(Object key) {
            delegate.evict(key);
            announce(getName());
        }

        @Override
        public boolean evictIfPresent(Object key) {
            boolean evicted = delegate.evictIfPresent(key);
            announce(getName());
            return evicted;
        }

        @Override
        public void clear() {
            delegate.clear();
            announce(getName());
        }

        @Override
        public boolean invalidate() {
            boolean invalidated = delegate.invalidate();
            announce(getName());
            return invalidated;
        }
    }
}
