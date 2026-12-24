package io.github.aegisflow.store;

import java.time.Duration;
import java.util.Optional;

/**
 * Expiring key-value storage and lease operations used by AegisFlow controls.
 */
public interface AegisStore {
    /**
     * Returns the current value for a logical key.
     *
     * @param key logical key, without the configured store prefix
     * @return the stored value, or empty when the key is absent or expired
     */
    Optional<String> get(String key);

    /**
     * Stores a value only when the key is absent or expired.
     *
     * @param key logical key, without the configured store prefix
     * @param value non-null value to store
     * @param ttl time to live; must be positive
     * @return {@code true} when the value was stored
     */
    boolean putIfAbsent(String key, String value, Duration ttl);

    /**
     * Stores or replaces a value with a time to live.
     *
     * @param key logical key, without the configured store prefix
     * @param value non-null value to store
     * @param ttl time to live; must be positive
     */
    void put(String key, String value, Duration ttl);

    /**
     * Deletes a logical key if it exists.
     *
     * @param key logical key, without the configured store prefix
     */
    void delete(String key);

    /**
     * Atomically increments a counter, beginning a new expiry window when the previous window has ended.
     * The expiry of an active window is not extended by subsequent increments.
     *
     * @param key logical counter key, without the configured store prefix
     * @param window counter window duration; must be positive
     * @return the incremented counter value
     */
    long incrementAndGet(String key, Duration window);

    /**
     * Acquires a lease if no unexpired lease exists for the logical key.
     *
     * @param lockKey logical lock key, without the configured store prefix
     * @param ownerId unique lease owner identifier
     * @param ttl lease duration; must be positive
     * @return {@code true} when the lease was acquired
     */
    boolean tryAcquireLock(String lockKey, String ownerId, Duration ttl);

    /**
     * Releases a lease only when its current owner matches {@code ownerId}.
     *
     * @param lockKey logical lock key, without the configured store prefix
     * @param ownerId expected lease owner identifier
     * @return {@code true} when the matching lease was released
     */
    boolean releaseLock(String lockKey, String ownerId);
}
