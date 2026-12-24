package io.github.aegisflow.autoconfigure;

import java.time.Duration;
import java.util.Objects;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.Ordered;

/**
 * Externalized settings for AegisFlow, bound from the {@code aegisflow.*} property namespace.
 */
@ConfigurationProperties(prefix = "aegisflow")
public class AegisFlowProperties {
    private boolean enabled = true;
    private Store store = new Store();
    private Masking masking = new Masking();
    private Web web = new Web();

    /** Returns whether AegisFlow auto-configuration is enabled. */
    public boolean isEnabled() {
        return enabled;
    }

    /** Sets whether AegisFlow auto-configuration is enabled. */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** Returns store-adapter settings. */
    public Store getStore() {
        return store;
    }

    /** Sets store-adapter settings. */
    public void setStore(Store store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    /** Returns privacy-masking settings. */
    public Masking getMasking() {
        return masking;
    }

    /** Sets privacy-masking settings. */
    public void setMasking(Masking masking) {
        this.masking = Objects.requireNonNull(masking, "masking");
    }

    /** Returns web-protection settings. */
    public Web getWeb() {
        return web;
    }

    /** Sets web-protection settings. */
    public void setWeb(Web web) {
        this.web = Objects.requireNonNull(web, "web");
    }

    /** Supported persistent and in-process store adapter types. */
    public enum StoreType {
        /** Bounded process-local storage. */
        MEMORY,
        /** Redis-backed shared storage. */
        REDIS,
        /** JDBC-backed shared storage. */
        JDBC
    }

    /** Settings under {@code aegisflow.store}. */
    public static class Store {
        private StoreType type = StoreType.MEMORY;
        private String keyPrefix = "aegis:";
        private boolean failOpen;
        private Memory memory = new Memory();
        private Jdbc jdbc = new Jdbc();

        /** Returns the selected adapter type. */
        public StoreType getType() {
            return type;
        }

        /** Selects the store adapter type. */
        public void setType(StoreType type) {
            this.type = Objects.requireNonNull(type, "type");
        }

        /** Returns the prefix prepended by store adapters to physical keys. */
        public String getKeyPrefix() {
            return keyPrefix;
        }

        /** Sets the prefix prepended by store adapters to physical keys. */
        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = Objects.requireNonNull(keyPrefix, "keyPrefix");
        }

        /** Returns whether selected web controls continue when the store is unavailable. */
        public boolean isFailOpen() {
            return failOpen;
        }

        /** Controls whether selected web protections fail open on store errors. */
        public void setFailOpen(boolean failOpen) {
            this.failOpen = failOpen;
        }

        /** Returns in-memory adapter settings. */
        public Memory getMemory() {
            return memory;
        }

        /** Sets in-memory adapter settings. */
        public void setMemory(Memory memory) {
            this.memory = Objects.requireNonNull(memory, "memory");
        }

        /** Returns JDBC adapter settings. */
        public Jdbc getJdbc() {
            return jdbc;
        }

        /** Sets JDBC adapter settings. */
        public void setJdbc(Jdbc jdbc) {
            this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        }

        /** Settings under {@code aegisflow.store.memory}. */
        public static class Memory {
            private long maxEntries = 100_000;

            /** Returns the maximum number of entries retained by the in-memory adapter. */
            public long getMaxEntries() {
                return maxEntries;
            }

            /** Sets the positive maximum number of entries retained by the in-memory adapter. */
            public void setMaxEntries(long maxEntries) {
                if (maxEntries <= 0) {
                    throw new IllegalArgumentException("aegisflow.store.memory.max-entries must be greater than zero");
                }
                this.maxEntries = maxEntries;
            }
        }

        /** Settings under {@code aegisflow.store.jdbc}. */
        public static class Jdbc {
            private static final Pattern TABLE_NAME = Pattern.compile("[a-zA-Z0-9_]+");

            private String tableName = "aegis_store";
            private boolean autoCreateTable = true;
            private Duration cleanupInterval = Duration.ofMinutes(5);

            /** Returns the table used to store AegisFlow values. */
            public String getTableName() {
                return tableName;
            }

            /** Sets the table name; only letters, digits, and underscores are allowed. */
            public void setTableName(String tableName) {
                if (tableName == null || !TABLE_NAME.matcher(tableName).matches()) {
                    throw new IllegalArgumentException(
                            "aegisflow.store.jdbc.table-name may contain only letters, digits, and underscores");
                }
                this.tableName = tableName;
            }

            /** Returns whether the adapter creates the table when initialized. */
            public boolean isAutoCreateTable() {
                return autoCreateTable;
            }

            /** Controls automatic creation of the JDBC store table. */
            public void setAutoCreateTable(boolean autoCreateTable) {
                this.autoCreateTable = autoCreateTable;
            }

            /** Returns the interval between expired-row cleanup runs. */
            public Duration getCleanupInterval() {
                return cleanupInterval;
            }

            /** Sets a positive interval between expired-row cleanup runs. */
            public void setCleanupInterval(Duration cleanupInterval) {
                Objects.requireNonNull(cleanupInterval, "cleanupInterval");
                if (cleanupInterval.isZero() || cleanupInterval.isNegative()) {
                    throw new IllegalArgumentException("aegisflow.store.jdbc.cleanup-interval must be positive");
                }
                this.cleanupInterval = cleanupInterval;
            }
        }
    }

    /** Settings under {@code aegisflow.masking}. */
    public static class Masking {
        private char defaultChar = '*';

        /** Returns the fallback character used when masking annotations keep their default. */
        public char getDefaultChar() {
            return defaultChar;
        }

        /** Sets the fallback character used by the masking subsystem. */
        public void setDefaultChar(char defaultChar) {
            this.defaultChar = defaultChar;
        }
    }

    /** Settings under {@code aegisflow.web}. */
    public static class Web {
        private int filterOrder = Ordered.HIGHEST_PRECEDENCE + 10;
        private boolean defaultExceptionHandler = true;
        private boolean trustForwardedHeaders;
        private long maxCachedBodySize = 1_048_576;

        /** Returns the servlet filter order. */
        public int getFilterOrder() {
            return filterOrder;
        }

        /** Sets the servlet filter order. */
        public void setFilterOrder(int filterOrder) {
            this.filterOrder = filterOrder;
        }

        /** Returns whether the default RFC 7807 exception handler is enabled. */
        public boolean isDefaultExceptionHandler() {
            return defaultExceptionHandler;
        }

        /** Enables or disables the default RFC 7807 exception handler. */
        public void setDefaultExceptionHandler(boolean defaultExceptionHandler) {
            this.defaultExceptionHandler = defaultExceptionHandler;
        }

        /** Returns whether forwarded headers may be used to resolve client addresses. */
        public boolean isTrustForwardedHeaders() {
            return trustForwardedHeaders;
        }

        /** Controls whether forwarded headers may be trusted when resolving client addresses. */
        public void setTrustForwardedHeaders(boolean trustForwardedHeaders) {
            this.trustForwardedHeaders = trustForwardedHeaders;
        }

        /** Returns the maximum request-body size buffered by the caching filter, in bytes. */
        public long getMaxCachedBodySize() {
            return maxCachedBodySize;
        }

        /** Sets the positive maximum request-body size buffered by the caching filter, in bytes. */
        public void setMaxCachedBodySize(long maxCachedBodySize) {
            if (maxCachedBodySize <= 0 || maxCachedBodySize > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("aegisflow.web.max-cached-body-size must be between 1 and 2147483647");
            }
            this.maxCachedBodySize = maxCachedBodySize;
        }
    }
}
