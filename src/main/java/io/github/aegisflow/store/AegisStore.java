package io.github.aegisflow.store;

import java.time.Duration;
import java.util.Optional;

/**
 * Expiring key-value storage and lease operations used by AegisFlow controls.
 */
public interface AegisStore {
    Optional<String> get(String key);

    boolean putIfAbsent(String key, String value, Duration ttl);

    void put(String key, String value, Duration ttl);

    void delete(String key);

    long incrementAndGet(String key, Duration window);

    boolean tryAcquireLock(String lockKey, String ownerId, Duration ttl);

    boolean releaseLock(String lockKey, String ownerId);
}
