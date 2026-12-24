package io.github.aegisflow.exception;

/** Indicates that an AegisFlow-controlled operation exceeded its time limit. */
public class AegisTimeoutException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public AegisTimeoutException(String message) {
        super(message);
    }

    /** Creates the exception with a diagnostic message and underlying cause. */
    public AegisTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
