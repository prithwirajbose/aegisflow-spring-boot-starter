package io.github.aegisflow.store;

/** Indicates that a store adapter could not complete an operation. */
public class StoreException extends RuntimeException {
    /** Creates the exception with an operation message and underlying cause. */
    public StoreException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Creates the exception with an operation message. */
    public StoreException(String message) {
        super(message);
    }
}
