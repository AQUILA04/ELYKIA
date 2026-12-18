package com.optimize.common.securities.redis;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Accès à Redis qui ne fait jamais échouer l'appelant : désactivé ou injoignable,
 * {@link #call} renvoie un résultat vide et l'appelant passe en mode local.
 */
@Component
@Slf4j
public class SharedRedis implements DisposableBean {

    private static final long RETRY_AFTER_MS = Duration.ofSeconds(10).toMillis();
    private static final long SUBSCRIBE_RETRY_MS = Duration.ofSeconds(10).toMillis();

    private final SharedRedisProperties properties;
    private final StringRedisTemplate template;
    private final AtomicLong skipUntil = new AtomicLong();
    private final Map<String, Consumer<String>> subscriptions = new ConcurrentHashMap<>();
    private final AtomicBoolean listening = new AtomicBoolean();
    private volatile RedisMessageListenerContainer container;
    private volatile boolean stopped;

    public SharedRedis(SharedRedisProperties properties, ObjectProvider<StringRedisTemplate> template) {
        this.properties = properties;
        this.template = properties.isEnabled() ? template.getIfAvailable() : null;
    }

    public boolean isEnabled() {
        return template != null;
    }

    public String key(String suffix) {
        return properties.getKeyPrefix() + suffix;
    }

    public <T> Optional<T> call(Function<StringRedisTemplate, T> action) {
        if (template == null || System.currentTimeMillis() < skipUntil.get()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(action.apply(template));
        } catch (RuntimeException ex) {
            skipUntil.set(System.currentTimeMillis() + RETRY_AFTER_MS);
            log.warn("Redis injoignable, mode local pendant {} s : {}", RETRY_AFTER_MS / 1000, ex.getMessage());
            return Optional.empty();
        }
    }

    public void publish(String channel, String message) {
        call(redis -> redis.convertAndSend(key(channel), message));
    }

    /** L'abonnement s'établit en arrière-plan et se réessaie tant que Redis ne répond pas. */
    public synchronized void subscribe(String channel, Consumer<String> listener) {
        if (template == null) {
            return;
        }
        subscriptions.put(key(channel), listener);
        if (container != null) {
            register(container, key(channel), listener);
        }
        if (listening.compareAndSet(false, true)) {
            Thread.ofVirtual().name("redis-subscribe").start(this::listen);
        }
    }

    private void listen() {
        RedisConnectionFactory factory = template.getConnectionFactory();
        while (!stopped && factory != null) {
            RedisMessageListenerContainer candidate = new RedisMessageListenerContainer();
            try {
                candidate.setConnectionFactory(factory);
                candidate.afterPropertiesSet();
                Map<String, Consumer<String>> initial = Map.copyOf(subscriptions);
                initial.forEach((channel, listener) -> register(candidate, channel, listener));
                candidate.start();
                if (candidate.isListening()) {
                    adopt(candidate, initial);
                    return;
                }
                destroyQuietly(candidate);
            } catch (Exception ex) {
                log.debug("Abonnement Redis impossible pour le moment : {}", ex.getMessage());
                destroyQuietly(candidate);
            }
            try {
                Thread.sleep(SUBSCRIBE_RETRY_MS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Publie le conteneur et lui ajoute les canaux demandés pendant qu'il démarrait. */
    private synchronized void adopt(RedisMessageListenerContainer started, Map<String, Consumer<String>> initial) {
        subscriptions.forEach((channel, listener) -> {
            if (!initial.containsKey(channel)) {
                register(started, channel, listener);
            }
        });
        container = started;
        log.info("Abonnement Redis actif : {}", subscriptions.keySet());
    }

    private static void register(RedisMessageListenerContainer target, String channel, Consumer<String> listener) {
        target.addMessageListener(
                (message, pattern) -> listener.accept(new String(message.getBody(), StandardCharsets.UTF_8)),
                new ChannelTopic(channel));
    }

    private static void destroyQuietly(RedisMessageListenerContainer candidate) {
        try {
            candidate.destroy();
        } catch (Exception ex) {
            log.debug("Fermeture d'un abonnement Redis en échec : {}", ex.getMessage());
        }
    }

    @Override
    public void destroy() {
        stopped = true;
        if (container != null) {
            destroyQuietly(container);
        }
    }
}
