package io.github.aegisflow.store;

import java.util.Objects;

public record StoreEntry(String value, long ttlNanos) {
    public StoreEntry {
        Objects.requireNonNull(value, "value");
        if (ttlNanos <= 0) {
            throw new IllegalArgumentException("ttlNanos must be greater than zero");
        }
    }
}
