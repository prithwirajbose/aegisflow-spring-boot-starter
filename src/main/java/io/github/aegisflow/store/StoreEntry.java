package io.github.aegisflow.store;

import java.util.Objects;

/**
 * In-memory store value paired with its remaining lifetime.
 *
 * @param value non-null stored value
 * @param ttlNanos positive remaining lifetime in nanoseconds
 */
public record StoreEntry(String value, long ttlNanos) {
    public StoreEntry {
        Objects.requireNonNull(value, "value");
        if (ttlNanos <= 0) {
            throw new IllegalArgumentException("ttlNanos must be greater than zero");
        }
    }
}
