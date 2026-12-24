package io.github.aegisflow.store.redis;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@Testcontainers(disabledWithoutDocker = true)
class RedisAegisStoreIT {
    @Container
    private static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static RedisAegisStore store;

    @BeforeAll
    static void createStore() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        AegisFlowProperties properties = new AegisFlowProperties();
        properties.getStore().setKeyPrefix("integration:");
        store = new RedisAegisStore(template, properties);
    }

    @AfterAll
    static void closeConnection() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @Test
    void runsLuaCounterAndOwnerCheckedLockScripts() {
        assertThat(store.incrementAndGet("counter", Duration.ofSeconds(20))).isEqualTo(1);
        assertThat(store.incrementAndGet("counter", Duration.ofSeconds(20))).isEqualTo(2);
        assertThat(store.get("counter")).contains("2");

        assertThat(store.tryAcquireLock("lock", "owner-1", Duration.ofSeconds(20))).isTrue();
        assertThat(store.tryAcquireLock("lock", "owner-2", Duration.ofSeconds(20))).isFalse();
        assertThat(store.releaseLock("lock", "owner-2")).isFalse();
        assertThat(store.releaseLock("lock", "owner-1")).isTrue();
    }
}
