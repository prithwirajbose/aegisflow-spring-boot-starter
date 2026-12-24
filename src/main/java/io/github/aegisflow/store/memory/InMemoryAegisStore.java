package io.github.aegisflow.store.memory;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Ticker;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.StoreEntry;

/** Bounded, process-local implementation of {@link AegisStore}. */
public final class InMemoryAegisStore implements AegisStore {
    private final Cache<String, StoreEntry> values;
    private final ConcurrentHashMap<String, Counter> counters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LockLease> locks = new ConcurrentHashMap<>();
    private final Ticker ticker;
    private final String keyPrefix;

    /**
     * Creates an in-memory store using the default empty key prefix.
     *
     * @param maxEntries maximum number of retained entries
     * @param clock clock used to evaluate expiration
     */
    public InMemoryAegisStore(long maxEntries, Clock clock) {
        this(maxEntries, clock, "");
    }

    /**
     * Creates an in-memory store with an explicit logical-key prefix.
     *
     * @param maxEntries maximum number of retained entries
     * @param clock clock used to evaluate expiration
     * @param keyPrefix prefix added to keys stored by this adapter
     */
    public InMemoryAegisStore(long maxEntries, Clock clock, String keyPrefix) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be greater than zero");
        }
        Objects.requireNonNull(clock, "clock");
        this.keyPrefix = Objects.requireNonNull(keyPrefix, "keyPrefix");
        this.ticker = () -> TimeUnit.MILLISECONDS.toNanos(clock.millis());
        this.values = Caffeine.newBuilder()
                .maximumSize(maxEntries)
                .ticker(ticker)
                .expireAfter(new Expiry<String, StoreEntry>() {
                    @Override
                    public long expireAfterCreate(String key, StoreEntry entry, long currentTime) {
                        return entry.ttlNanos();
                    }

                    @Override
                    public long expireAfterUpdate(
                            String key, StoreEntry entry, long currentTime, long currentDuration) {
                        return entry.ttlNanos();
                    }

                    @Override
                    public long expireAfterRead(
                            String key, StoreEntry entry, long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                })
                .build();
    }

    @Override
    public Optional<String> get(String key) {
        return Optional.ofNullable(values.getIfPresent(key(key))).map(StoreEntry::value);
    }

    @Override
    public boolean putIfAbsent(String key, String value, Duration ttl) {
        String checkedKey = key(key);
        StoreEntry entry = new StoreEntry(Objects.requireNonNull(value, "value"), positiveNanos(ttl));
        return values.asMap().putIfAbsent(checkedKey, entry) == null;
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        values.put(key(key),
                new StoreEntry(Objects.requireNonNull(value, "value"), positiveNanos(ttl)));
    }

    @Override
    public void delete(String key) {
        values.invalidate(key(key));
    }

    @Override
    public long incrementAndGet(String key, Duration window) {
        String checkedKey = key(key);
        long windowNanos = positiveNanos(window);
        Counter updated = counters.compute(checkedKey, (ignored, current) -> {
            long now = ticker.read();
            if (current == null || current.expiresAtNanos() <= now) {
                return new Counter(1, Math.addExact(now, windowNanos));
            }
            return new Counter(Math.addExact(current.value(), 1), current.expiresAtNanos());
        });
        return updated.value();
    }

    @Override
    public boolean tryAcquireLock(String lockKey, String ownerId, Duration ttl) {
        String checkedKey = key(lockKey);
        String checkedOwner = Objects.requireNonNull(ownerId, "ownerId");
        long ttlNanos = positiveNanos(ttl);
        AtomicBoolean acquired = new AtomicBoolean();
        locks.compute(checkedKey, (ignored, current) -> {
            long now = ticker.read();
            if (current == null || current.expiresAtNanos() <= now) {
                acquired.set(true);
                return new LockLease(checkedOwner, Math.addExact(now, ttlNanos));
            }
            return current;
        });
        return acquired.get();
    }

    @Override
    public boolean releaseLock(String lockKey, String ownerId) {
        String checkedKey = key(lockKey);
        String checkedOwner = Objects.requireNonNull(ownerId, "ownerId");
        AtomicBoolean released = new AtomicBoolean();
        locks.computeIfPresent(checkedKey, (ignored, current) -> {
            if (current.ownerId().equals(checkedOwner)) {
                released.set(true);
                return null;
            }
            return current;
        });
        return released.get();
    }

    private String key(String key) {
        Objects.requireNonNull(key, "key");
        if (key.isEmpty()) {
            throw new IllegalArgumentException("key must not be empty");
        }
        return keyPrefix + key;
    }

    private static long positiveNanos(Duration duration) {
        Objects.requireNonNull(duration, "duration");
        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException("duration must be positive");
        }
        return duration.toNanos();
    }

    /** In-memory counter value and its expiration instant in monotonic nanoseconds. */
    private record Counter(long value, long expiresAtNanos) {
    }

    /** Owner and expiration metadata for an in-memory lease. */
    private record LockLease(String ownerId, long expiresAtNanos) {
    }
}
