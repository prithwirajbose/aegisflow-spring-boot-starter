package io.github.aegisflow.store.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class JdbcAegisStoreIT {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    private static JdbcAegisStore store;

    @BeforeAll
    static void createStore() {
        DriverManagerDataSource source = new DriverManagerDataSource();
        source.setDriverClassName("org.postgresql.Driver");
        source.setUrl(POSTGRES.getJdbcUrl());
        source.setUsername(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(source);
        AegisFlowProperties properties = new AegisFlowProperties();
        properties.getStore().setKeyPrefix("integration:");
        store = new JdbcAegisStore(jdbc, new DataSourceTransactionManager(source), properties, Clock.systemUTC());
    }

    @AfterAll
    static void closeStore() {
        if (store != null) {
            store.close();
        }
    }

    @Test
    void createsSchemaAndSupportsCountersAndLeaseOwnership() {
        assertThat(store.putIfAbsent("once", "value", Duration.ofMinutes(1))).isTrue();
        assertThat(store.get("once")).contains("value");
        assertThat(store.incrementAndGet("counter", Duration.ofMinutes(1))).isEqualTo(1);
        assertThat(store.incrementAndGet("counter", Duration.ofMinutes(1))).isEqualTo(2);
        assertThat(store.tryAcquireLock("lock", "owner", Duration.ofMinutes(1))).isTrue();
        assertThat(store.releaseLock("lock", "other")).isFalse();
        assertThat(store.releaseLock("lock", "owner")).isTrue();
    }
}
