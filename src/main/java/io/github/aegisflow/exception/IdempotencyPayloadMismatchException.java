package io.github.aegisflow.exception;

/** Indicates that an idempotency key was reused with a different request payload. */
public class IdempotencyPayloadMismatchException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public IdempotencyPayloadMismatchException(String message) {
        super(message);
    }
}
