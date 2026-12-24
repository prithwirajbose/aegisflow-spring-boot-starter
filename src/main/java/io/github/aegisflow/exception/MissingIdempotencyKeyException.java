package io.github.aegisflow.exception;

/** Indicates that a required idempotency key was not supplied by the request. */
public class MissingIdempotencyKeyException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public MissingIdempotencyKeyException(String message) {
        super(message);
    }
}
