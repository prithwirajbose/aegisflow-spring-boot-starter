package io.github.aegisflow.store.redis;

import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.StoreException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;

/** Redis-backed implementation of {@link AegisStore} for shared application state. */
public final class RedisAegisStore implements AegisStore {
    private final StringRedisTemplate redis;
    private final String prefix;
    private final DefaultRedisScript<Long> incrementScript;
    private final DefaultRedisScript<Long> releaseLockScript;

    /**
     * Creates a Redis store using the starter's configured key prefix.
     *
     * @param redis Spring Data Redis template used for storage operations
     * @param properties store settings, including key prefix and failure policy
     */
    public RedisAegisStore(StringRedisTemplate redis, AegisFlowProperties properties) {
        this.redis = Objects.requireNonNull(redis, "redis");
        this.prefix = Objects.requireNonNull(properties, "properties").getStore().getKeyPrefix();
        this.incrementScript = script("META-INF/aegisflow/lua/increment_and_get.lua");
        this.releaseLockScript = script("META-INF/aegisflow/lua/release_lock.lua");
    }

    @Override
    public Optional<String> get(String key) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(key(key)));
        } catch (RuntimeException ex) {
            throw new StoreException("Redis get failed", ex);
        }
    }

    @Override
    public boolean putIfAbsent(String key, String value, Duration ttl) {
        validateTtl(ttl);
        try {
            Boolean inserted = redis.opsForValue().setIfAbsent(
                    key(key), Objects.requireNonNull(value, "value"), ttl);
            if (inserted == null) {
                throw new StoreException("Redis did not return a result for putIfAbsent");
            }
            return inserted;
        } catch (StoreException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new StoreException("Redis putIfAbsent failed", ex);
        }
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        validateTtl(ttl);
        try {
            redis.opsForValue().set(key(key), Objects.requireNonNull(value, "value"), ttl);
        } catch (RuntimeException ex) {
            throw new StoreException("Redis put failed", ex);
        }
    }

    @Override
    public void delete(String key) {
        try {
            redis.delete(key(key));
        } catch (RuntimeException ex) {
            throw new StoreException("Redis delete failed", ex);
        }
    }

    @Override
    public long incrementAndGet(String key, Duration window) {
        validateTtl(window);
        try {
            Long value = redis.execute(incrementScript, List.of(key(key)), Long.toString(window.toMillis()));
            if (value == null) {
                throw new StoreException("Redis increment script returned no result");
            }
            return value;
        } catch (StoreException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new StoreException("Redis increment failed", ex);
        }
    }

    @Override
    public boolean tryAcquireLock(String lockKey, String ownerId, Duration ttl) {
        return putIfAbsent(lockKey, Objects.requireNonNull(ownerId, "ownerId"), ttl);
    }

    @Override
    public boolean releaseLock(String lockKey, String ownerId) {
        try {
            Long released = redis.execute(
                    releaseLockScript, List.of(key(lockKey)), Objects.requireNonNull(ownerId, "ownerId"));
            if (released == null) {
                throw new StoreException("Redis lock release script returned no result");
            }
            return released > 0;
        } catch (StoreException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new StoreException("Redis lock release failed", ex);
        }
    }

    private String key(String key) {
        Objects.requireNonNull(key, "key");
        if (key.isEmpty()) {
            throw new IllegalArgumentException("key must not be empty");
        }
        return prefix + key;
    }

    private static void validateTtl(Duration ttl) {
        Objects.requireNonNull(ttl, "ttl");
        if (ttl.isZero() || ttl.isNegative() || ttl.toMillis() <= 0) {
            throw new IllegalArgumentException("TTL must be at least one millisecond");
        }
    }

    private static DefaultRedisScript<Long> script(String path) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource(path)));
        script.setResultType(Long.class);
        return script;
    }
}
