package io.github.aegisflow.store.jdbc;

import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.StoreException;
import java.time.Clock;
import java.time.Duration;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** JDBC-backed implementation of {@link AegisStore}, including expiry cleanup. */
public final class JdbcAegisStore implements AegisStore, AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(JdbcAegisStore.class);

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final String table;
    private final String prefix;
    private final TransactionTemplate transactions;
    private final ScheduledExecutorService cleanupExecutor;

    /**
     * Creates a JDBC store and initializes its schema when configured to do so.
     *
     * @param jdbc template used for SQL operations
     * @param transactionManager optional manager used for atomic counter updates
     * @param properties store and JDBC settings
     * @param clock clock used for expiry and lease calculations
     */
    public JdbcAegisStore(
            JdbcTemplate jdbc,
            PlatformTransactionManager transactionManager,
            AegisFlowProperties properties,
            Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.clock = Objects.requireNonNull(clock, "clock");
        AegisFlowProperties.Store.Jdbc jdbcProperties =
                Objects.requireNonNull(properties, "properties").getStore().getJdbc();
        this.table = validateTableName(jdbcProperties.getTableName());
        this.prefix = properties.getStore().getKeyPrefix();
        this.transactions = transactionManager == null ? null : new TransactionTemplate(transactionManager);
        if (jdbcProperties.isAutoCreateTable()) {
            jdbc.execute("CREATE TABLE IF NOT EXISTS " + table
                    + " (store_key VARCHAR(255) PRIMARY KEY, store_value TEXT NOT NULL, expires_at TIMESTAMP NOT NULL)");
        }
        AtomicInteger sequence = new AtomicInteger();
        ThreadFactory factory = task -> {
            Thread thread = new Thread(task, "aegisflow-jdbc-cleanup-" + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        this.cleanupExecutor = Executors.newSingleThreadScheduledExecutor(factory);
        long interval = Math.max(1, jdbcProperties.getCleanupInterval().toMillis());
        cleanupExecutor.scheduleAtFixedRate(this::cleanupExpiredRows, interval, interval, TimeUnit.MILLISECONDS);
    }

    @Override
    public Optional<String> get(String key) {
        try {
            Timestamp now = Timestamp.from(clock.instant());
            return jdbc.query(
                    "SELECT store_value FROM " + table + " WHERE store_key = ? AND expires_at >= ?",
                    result -> result.next() ? Optional.of(result.getString(1)) : Optional.empty(),
                    key(key), now);
        } catch (RuntimeException ex) {
            throw storeFailure("get", ex);
        }
    }

    @Override
    public boolean putIfAbsent(String key, String value, Duration ttl) {
        String checkedKey = key(key);
        String checkedValue = Objects.requireNonNull(value, "value");
        Timestamp expiresAt = expiresAt(ttl);
        try {
            insert(checkedKey, checkedValue, expiresAt);
            return true;
        } catch (DuplicateKeyException duplicate) {
            deleteExpired(checkedKey);
            try {
                insert(checkedKey, checkedValue, expiresAt);
                return true;
            } catch (DuplicateKeyException stillPresent) {
                return false;
            } catch (RuntimeException failure) {
                throw storeFailure("putIfAbsent retry", failure);
            }
        } catch (RuntimeException ex) {
            throw storeFailure("putIfAbsent", ex);
        }
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        String checkedKey = key(key);
        String checkedValue = Objects.requireNonNull(value, "value");
        Timestamp expiresAt = expiresAt(ttl);
        try {
            int updated = jdbc.update("UPDATE " + table
                            + " SET store_value = ?, expires_at = ? WHERE store_key = ?",
                    checkedValue, expiresAt, checkedKey);
            if (updated == 0) {
                try {
                    insert(checkedKey, checkedValue, expiresAt);
                } catch (DuplicateKeyException race) {
                    jdbc.update("UPDATE " + table + " SET store_value = ?, expires_at = ? WHERE store_key = ?",
                            checkedValue, expiresAt, checkedKey);
                }
            }
        } catch (RuntimeException ex) {
            throw storeFailure("put", ex);
        }
    }

    @Override
    public void delete(String key) {
        try {
            jdbc.update("DELETE FROM " + table + " WHERE store_key = ?", key(key));
        } catch (RuntimeException ex) {
            throw storeFailure("delete", ex);
        }
    }

    @Override
    public long incrementAndGet(String key, Duration window) {
        String checkedKey = key(key);
        Timestamp expiresAt = expiresAt(window);
        if (transactions == null) {
            throw new StoreException("JDBC increment requires a PlatformTransactionManager");
        }
        try {
            try {
                insert(checkedKey, "0", expiresAt);
            } catch (DuplicateKeyException duplicate) {
                deleteExpired(checkedKey);
                try {
                    insert(checkedKey, "0", expiresAt);
                } catch (DuplicateKeyException activeEntry) {
                    // The active row is locked below and incremented transactionally.
                }
            }
            return transactions.execute(status -> {
                CounterRow current = jdbc.queryForObject(
                        "SELECT store_value, expires_at FROM " + table + " WHERE store_key = ? FOR UPDATE",
                        (result, row) -> new CounterRow(result.getString(1), result.getTimestamp(2)),
                        checkedKey);
                Timestamp now = Timestamp.from(clock.instant());
                boolean expired = current.expiresAt().before(now);
                long next = expired ? 1 : Math.addExact(Long.parseLong(current.value()), 1);
                jdbc.update("UPDATE " + table + " SET store_value = ?, expires_at = ? WHERE store_key = ?",
                        Long.toString(next),
                        expired ? Timestamp.from(clock.instant().plus(window)) : current.expiresAt(),
                        checkedKey);
                return next;
            });
        } catch (RuntimeException ex) {
            throw storeFailure("incrementAndGet", ex);
        }
    }

    @Override
    public boolean tryAcquireLock(String lockKey, String ownerId, Duration ttl) {
        return putIfAbsent(lockKey, Objects.requireNonNull(ownerId, "ownerId"), ttl);
    }

    @Override
    public boolean releaseLock(String lockKey, String ownerId) {
        try {
            return jdbc.update("DELETE FROM " + table + " WHERE store_key = ? AND store_value = ?",
                    key(lockKey), Objects.requireNonNull(ownerId, "ownerId")) > 0;
        } catch (RuntimeException ex) {
            throw storeFailure("releaseLock", ex);
        }
    }

    /** Stops the scheduled expiry-cleanup task. */
    @Override
    public void close() {
        cleanupExecutor.shutdown();
    }

    private void cleanupExpiredRows() {
        try {
            jdbc.update("DELETE FROM " + table + " WHERE expires_at < ?", Timestamp.from(clock.instant()));
        } catch (RuntimeException ex) {
            LOGGER.error("JDBC expired-row cleanup failed", ex);
        }
    }

    private void insert(String key, String value, Timestamp expiresAt) {
        jdbc.update("INSERT INTO " + table + " (store_key, store_value, expires_at) VALUES (?, ?, ?)",
                key, value, expiresAt);
    }

    private void deleteExpired(String key) {
        jdbc.update("DELETE FROM " + table + " WHERE store_key = ? AND expires_at < ?",
                key, Timestamp.from(clock.instant()));
    }

    private Timestamp expiresAt(Duration ttl) {
        Objects.requireNonNull(ttl, "ttl");
        if (ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("TTL must be positive");
        }
        return Timestamp.from(clock.instant().plus(ttl));
    }

    private static String validateTableName(String table) {
        if (table == null || !table.matches("[a-zA-Z0-9_]+")) {
            throw new IllegalArgumentException("JDBC table name contains unsupported characters");
        }
        return table;
    }

    private String key(String key) {
        Objects.requireNonNull(key, "key");
        if (key.isEmpty()) {
            throw new IllegalArgumentException("key must not be empty");
        }
        return prefix + key;
    }

    private static StoreException storeFailure(String operation, RuntimeException cause) {
        return cause instanceof StoreException exception
                ? exception
                : new StoreException("JDBC " + operation + " failed", cause);
    }

    /** Counter value and expiration read while atomically updating a JDBC counter. */
    private record CounterRow(String value, Timestamp expiresAt) {
    }
}
