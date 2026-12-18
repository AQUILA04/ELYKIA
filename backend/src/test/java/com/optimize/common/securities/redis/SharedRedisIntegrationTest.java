package com.optimize.common.securities.redis;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** Deux instances sur le même Redis, puis une instance sans Redis joignable. */
class SharedRedisIntegrationTest {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
    private static LettuceConnectionFactory factory;

    @BeforeAll
    static void start() {
        REDIS.start();
        factory = connection(REDIS.getHost(), REDIS.getMappedPort(6379));
    }

    @AfterAll
    static void stop() {
        factory.destroy();
        REDIS.stop();
    }

    @Test
    void countersAreSharedBetweenInstances() {
        SharedRateLimitStore first = new SharedRateLimitStore(instance(factory));
        SharedRateLimitStore second = new SharedRateLimitStore(instance(factory));

        assertThat(first.increment("fixed", Duration.ofMinutes(1))).isTrue();
        second.increment("fixed", Duration.ofMinutes(1));
        assertThat(first.count("fixed")).contains(2L);
        second.delete("fixed");
        assertThat(first.count("fixed")).contains(0L);

        var windows = List.of(
                new SharedRateLimitStore.Window(Duration.ofMinutes(1), 2),
                new SharedRateLimitStore.Window(Duration.ofHours(1), 3));
        long now = 1_000_000_000L;
        assertThat(first.tryAcquire("sliding", now, windows)).hasValue(-1);
        assertThat(second.tryAcquire("sliding", now, windows)).hasValue(-1);
        assertThat(first.tryAcquire("sliding", now, windows)).hasValue(0);
        assertThat(second.tryAcquire("sliding", now + 61_000, windows)).hasValue(-1);
        assertThat(first.tryAcquire("sliding", now + 62_000, windows)).hasValue(1);
        assertThat(first.tryAcquire("sliding", now + 3_700_000, windows)).hasValue(-1);
    }

    @Test
    void aMessageReachesTheOtherInstance() throws Exception {
        SharedRedis publisher = instance(factory);
        SharedRedis subscriber = instance(factory);
        List<String> received = new CopyOnWriteArrayList<>();
        subscriber.subscribe("news", received::add);

        long deadline = System.currentTimeMillis() + 10_000;
        while (received.isEmpty() && System.currentTimeMillis() < deadline) {
            publisher.publish("news", "hello");
            Thread.sleep(200);
        }

        assertThat(received).contains("hello");
        subscriber.destroy();
    }

    @Test
    void aChannelAddedAfterListeningStartedIsHeardToo() throws Exception {
        SharedRedis publisher = instance(factory);
        SharedRedis subscriber = instance(factory);
        List<String> first = new CopyOnWriteArrayList<>();
        List<String> late = new CopyOnWriteArrayList<>();
        subscriber.subscribe("first", first::add);
        publishUntilReceived(publisher, "first", first);

        subscriber.subscribe("late", late::add);
        publishUntilReceived(publisher, "late", late);

        assertThat(late).contains("hello");
        subscriber.destroy();
    }

    private static void publishUntilReceived(SharedRedis publisher, String channel, List<String> received)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000;
        while (received.isEmpty() && System.currentTimeMillis() < deadline) {
            publisher.publish(channel, "hello");
            Thread.sleep(200);
        }
    }

    @Test
    void anUnreachableRedisAnswersEmptyInsteadOfFailing() {
        LettuceConnectionFactory broken = connection("localhost", 1);
        try {
            SharedRedis redis = instance(broken);
            SharedRateLimitStore store = new SharedRateLimitStore(redis);

            assertThat(store.increment("k", Duration.ofMinutes(1))).isFalse();
            assertThat(store.count("k")).isEmpty();
            assertThat(store.tryAcquire("k", 1L,
                    List.of(new SharedRateLimitStore.Window(Duration.ofMinutes(1), 1)))).isEmpty();
            redis.publish("news", "lost");
            redis.subscribe("news", message -> { });
            redis.destroy();
        } finally {
            broken.destroy();
        }
    }

    private static LettuceConnectionFactory connection(String host, int port) {
        LettuceConnectionFactory connection = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(host, port),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(500)).build());
        connection.afterPropertiesSet();
        connection.start();
        return connection;
    }

    private static SharedRedis instance(LettuceConnectionFactory connection) {
        SharedRedisProperties properties = new SharedRedisProperties();
        properties.setEnabled(true);
        StringRedisTemplate template = new StringRedisTemplate(connection);
        return new SharedRedis(properties, new StaticListableBeanFactory(Map.of("redis", template))
                .getBeanProvider(StringRedisTemplate.class));
    }
}
