package io.github.aegisflow.autoconfigure;

import java.time.Duration;
import java.util.Objects;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.Ordered;

@ConfigurationProperties(prefix = "aegisflow")
public class AegisFlowProperties {
    private boolean enabled = true;
    private Store store = new Store();
    private Masking masking = new Masking();
    private Web web = new Web();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Store getStore() {
        return store;
    }

    public void setStore(Store store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    public Masking getMasking() {
        return masking;
    }

    public void setMasking(Masking masking) {
        this.masking = Objects.requireNonNull(masking, "masking");
    }

    public Web getWeb() {
        return web;
    }

    public void setWeb(Web web) {
        this.web = Objects.requireNonNull(web, "web");
    }

    public enum StoreType {
        MEMORY,
        REDIS,
        JDBC
    }

    public static class Store {
        private StoreType type = StoreType.MEMORY;
        private String keyPrefix = "aegis:";
        private boolean failOpen;
        private Memory memory = new Memory();
        private Jdbc jdbc = new Jdbc();

        public StoreType getType() {
            return type;
        }

        public void setType(StoreType type) {
            this.type = Objects.requireNonNull(type, "type");
        }

        public String getKeyPrefix() {
            return keyPrefix;
        }

        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = Objects.requireNonNull(keyPrefix, "keyPrefix");
        }

        public boolean isFailOpen() {
            return failOpen;
        }

        public void setFailOpen(boolean failOpen) {
            this.failOpen = failOpen;
        }

        public Memory getMemory() {
            return memory;
        }

        public void setMemory(Memory memory) {
            this.memory = Objects.requireNonNull(memory, "memory");
        }

        public Jdbc getJdbc() {
            return jdbc;
        }

        public void setJdbc(Jdbc jdbc) {
            this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        }

        public static class Memory {
            private long maxEntries = 100_000;

            public long getMaxEntries() {
                return maxEntries;
            }

            public void setMaxEntries(long maxEntries) {
                if (maxEntries <= 0) {
                    throw new IllegalArgumentException("aegisflow.store.memory.max-entries must be greater than zero");
                }
                this.maxEntries = maxEntries;
            }
        }

        public static class Jdbc {
            private static final Pattern TABLE_NAME = Pattern.compile("[a-zA-Z0-9_]+");

            private String tableName = "aegis_store";
            private boolean autoCreateTable = true;
            private Duration cleanupInterval = Duration.ofMinutes(5);

            public String getTableName() {
                return tableName;
            }

            public void setTableName(String tableName) {
                if (tableName == null || !TABLE_NAME.matcher(tableName).matches()) {
                    throw new IllegalArgumentException(
                            "aegisflow.store.jdbc.table-name may contain only letters, digits, and underscores");
                }
                this.tableName = tableName;
            }

            public boolean isAutoCreateTable() {
                return autoCreateTable;
            }

            public void setAutoCreateTable(boolean autoCreateTable) {
                this.autoCreateTable = autoCreateTable;
            }

            public Duration getCleanupInterval() {
                return cleanupInterval;
            }

            public void setCleanupInterval(Duration cleanupInterval) {
                Objects.requireNonNull(cleanupInterval, "cleanupInterval");
                if (cleanupInterval.isZero() || cleanupInterval.isNegative()) {
                    throw new IllegalArgumentException("aegisflow.store.jdbc.cleanup-interval must be positive");
                }
                this.cleanupInterval = cleanupInterval;
            }
        }
    }

    public static class Masking {
        private char defaultChar = '*';

        public char getDefaultChar() {
            return defaultChar;
        }

        public void setDefaultChar(char defaultChar) {
            this.defaultChar = defaultChar;
        }
    }

    public static class Web {
        private int filterOrder = Ordered.HIGHEST_PRECEDENCE + 10;
        private boolean defaultExceptionHandler = true;
        private boolean trustForwardedHeaders;
        private long maxCachedBodySize = 1_048_576;

        public int getFilterOrder() {
            return filterOrder;
        }

        public void setFilterOrder(int filterOrder) {
            this.filterOrder = filterOrder;
        }

        public boolean isDefaultExceptionHandler() {
            return defaultExceptionHandler;
        }

        public void setDefaultExceptionHandler(boolean defaultExceptionHandler) {
            this.defaultExceptionHandler = defaultExceptionHandler;
        }

        public boolean isTrustForwardedHeaders() {
            return trustForwardedHeaders;
        }

        public void setTrustForwardedHeaders(boolean trustForwardedHeaders) {
            this.trustForwardedHeaders = trustForwardedHeaders;
        }

        public long getMaxCachedBodySize() {
            return maxCachedBodySize;
        }

        public void setMaxCachedBodySize(long maxCachedBodySize) {
            if (maxCachedBodySize <= 0 || maxCachedBodySize > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("aegisflow.web.max-cached-body-size must be between 1 and 2147483647");
            }
            this.maxCachedBodySize = maxCachedBodySize;
        }
    }
}
