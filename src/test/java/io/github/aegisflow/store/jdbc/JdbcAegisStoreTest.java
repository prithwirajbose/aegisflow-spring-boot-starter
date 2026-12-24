package io.github.aegisflow.store.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcAegisStoreTest {
    private MutableClock clock;
    private JdbcAegisStore store;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        DriverManagerDataSource source =
                new DriverManagerDataSource("jdbc:h2:mem:aegis_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(source);
        AegisFlowProperties properties = new AegisFlowProperties();
        properties.getStore().setKeyPrefix("test:");
        store = new JdbcAegisStore(jdbc, new DataSourceTransactionManager(source), properties, clock);
    }

    @AfterEach
    void tearDown() {
        store.close();
    }

    @Test
    void storesExpiringValuesWithPrefixAndPutIfAbsent() {
        assertThat(store.putIfAbsent("key", "first", Duration.ofSeconds(2))).isTrue();
        assertThat(store.putIfAbsent("key", "second", Duration.ofSeconds(2))).isFalse();
        assertThat(store.get("key")).contains("first");

        clock.advance(Duration.ofMillis(2_001));

        assertThat(store.get("key")).isEmpty();
        assertThat(store.putIfAbsent("key", "second", Duration.ofSeconds(2))).isTrue();
    }

    @Test
    void incrementsCounterAtomicallyWithinItsWindow() {
        assertThat(store.incrementAndGet("rate", Duration.ofSeconds(5))).isEqualTo(1);
        clock.advance(Duration.ofSeconds(2));
        assertThat(store.incrementAndGet("rate", Duration.ofSeconds(5))).isEqualTo(2);
        clock.advance(Duration.ofMillis(3_001));
        assertThat(store.incrementAndGet("rate", Duration.ofSeconds(5))).isEqualTo(1);
    }

    @Test
    void lockReleaseRequiresTheOwner() {
        assertThat(store.tryAcquireLock("lock", "first", Duration.ofSeconds(10))).isTrue();
        assertThat(store.releaseLock("lock", "other")).isFalse();
        assertThat(store.releaseLock("lock", "first")).isTrue();
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> instant;

        private MutableClock(Instant instant) {
            this.instant = new AtomicReference<>(instant);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant.get(); }
        private void advance(Duration duration) { instant.updateAndGet(value -> value.plus(duration)); }
    }
}
