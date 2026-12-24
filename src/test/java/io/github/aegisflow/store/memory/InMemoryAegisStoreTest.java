package io.github.aegisflow.store.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryAegisStoreTest {
    private MutableClock clock;
    private InMemoryAegisStore store;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        store = new InMemoryAegisStore(100, clock);
    }

    @Test
    void expiresValuesAgainstInjectedClock() {
        store.put("order:1", "accepted", Duration.ofSeconds(2));

        assertThat(store.get("order:1")).contains("accepted");
        clock.advance(Duration.ofSeconds(2));
        assertThat(store.get("order:1")).isEmpty();
    }

    @Test
    void putIfAbsentAndDeleteHaveExpectedSemantics() {
        assertThat(store.putIfAbsent("dedupe", "first", Duration.ofMinutes(1))).isTrue();
        assertThat(store.putIfAbsent("dedupe", "second", Duration.ofMinutes(1))).isFalse();
        assertThat(store.get("dedupe")).contains("first");

        store.delete("dedupe");

        assertThat(store.get("dedupe")).isEmpty();
        assertThat(store.putIfAbsent("dedupe", "second", Duration.ofMinutes(1))).isTrue();
    }

    @Test
    void incrementsWithinAWindowAndStartsANewWindowAfterExpiry() {
        assertThat(store.incrementAndGet("rate", Duration.ofSeconds(10))).isEqualTo(1);
        assertThat(store.incrementAndGet("rate", Duration.ofSeconds(10))).isEqualTo(2);

        clock.advance(Duration.ofSeconds(10));

        assertThat(store.incrementAndGet("rate", Duration.ofSeconds(10))).isEqualTo(1);
    }

    @Test
    void lockLeaseExpiresAndOnlyItsOwnerCanReleaseIt() {
        assertThat(store.tryAcquireLock("lock", "owner-1", Duration.ofSeconds(5))).isTrue();
        assertThat(store.tryAcquireLock("lock", "owner-2", Duration.ofSeconds(5))).isFalse();
        assertThat(store.releaseLock("lock", "owner-2")).isFalse();
        assertThat(store.releaseLock("lock", "owner-1")).isTrue();

        assertThat(store.tryAcquireLock("lock", "owner-2", Duration.ofSeconds(5))).isTrue();
        clock.advance(Duration.ofSeconds(5));

        assertThat(store.tryAcquireLock("lock", "owner-3", Duration.ofSeconds(5))).isTrue();
    }

    @Test
    void rejectsNonPositiveTtlsAndEmptyKeys() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> store.put("key", "value", Duration.ZERO));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> store.get(""));
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> instant;

        private MutableClock(Instant initial) {
            this.instant = new AtomicReference<>(initial);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            if (!ZoneOffset.UTC.equals(zone)) {
                throw new IllegalArgumentException("Only UTC is supported in this test clock");
            }
            return this;
        }

        @Override
        public Instant instant() {
            return instant.get();
        }

        private void advance(Duration duration) {
            instant.updateAndGet(current -> current.plus(duration));
        }
    }
}
