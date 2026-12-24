package io.github.aegisflow.exception;

/** Indicates that an equivalent request is already being processed. */
public class ConcurrentRequestException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public ConcurrentRequestException(String message) {
        super(message);
    }
}
