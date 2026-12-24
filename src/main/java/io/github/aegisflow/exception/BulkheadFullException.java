package io.github.aegisflow.exception;

/** Indicates that a method's configured concurrency limit has been reached. */
public class BulkheadFullException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public BulkheadFullException(String message) {
        super(message);
    }
}
