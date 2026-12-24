package io.github.aegisflow.exception;

public class AegisTimeoutException extends RuntimeException {
    public AegisTimeoutException(String message) {
        super(message);
    }

    public AegisTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
