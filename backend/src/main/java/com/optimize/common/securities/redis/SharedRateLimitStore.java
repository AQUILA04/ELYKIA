package com.optimize.common.securities.redis;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * Compteurs de débit partagés. Un résultat vide signifie « Redis indisponible » :
 * le limiteur applique alors ses compteurs locaux.
 */
@Component
public class SharedRateLimitStore {

    private static final RedisScript<Long> INCREMENT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return count
            """, Long.class);

    /*
     * Fenêtres glissantes. ARGV : maintenant, identifiant, puis des couples (durée, limite),
     * la plus longue en dernier. Retour : indice de la fenêtre pleine, ou -1 si le passage est compté.
     */
    private static final RedisScript<Long> SLIDING = new DefaultRedisScript<>("""
            local now = tonumber(ARGV[1])
            local longest = tonumber(ARGV[#ARGV - 1])
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', '(' .. (now - longest))
            for i = 3, #ARGV - 1, 2 do
              if redis.call('ZCOUNT', KEYS[1], now - tonumber(ARGV[i]), '+inf') >= tonumber(ARGV[i + 1]) then
                return (i - 3) / 2
              end
            end
            redis.call('ZADD', KEYS[1], now, ARGV[2])
            redis.call('PEXPIRE', KEYS[1], longest)
            return -1
            """, Long.class);

    private final SharedRedis redis;

    public SharedRateLimitStore(SharedRedis redis) {
        this.redis = redis;
    }

    public record Window(Duration length, int limit) {
    }

    public Optional<Long> count(String key) {
        return redis.call(template -> {
            String value = template.opsForValue().get(redis.key(key));
            return value == null ? 0L : Long.parseLong(value);
        });
    }

    /** Fenêtre fixe ouverte par le premier passage. */
    public boolean increment(String key, Duration ttl) {
        return redis.call(template -> template.execute(
                INCREMENT, List.of(redis.key(key)), String.valueOf(ttl.toMillis()))).isPresent();
    }

    public void delete(String key) {
        redis.call(template -> template.delete(redis.key(key)));
    }

    /**
     * @param windows de la plus courte à la plus longue
     * @return l'indice de la fenêtre pleine, -1 si le passage est accepté, vide sans Redis
     */
    public OptionalInt tryAcquire(String key, long nowMillis, List<Window> windows) {
        Object[] args = new Object[2 + windows.size() * 2];
        args[0] = String.valueOf(nowMillis);
        args[1] = nowMillis + "-" + UUID.randomUUID();
        for (int i = 0; i < windows.size(); i++) {
            args[2 + i * 2] = String.valueOf(windows.get(i).length().toMillis());
            args[3 + i * 2] = String.valueOf(windows.get(i).limit());
        }
        return redis.call(template -> template.execute(SLIDING, List.of(redis.key(key)), args))
                .map(result -> OptionalInt.of(result.intValue()))
                .orElseGet(OptionalInt::empty);
    }
}
