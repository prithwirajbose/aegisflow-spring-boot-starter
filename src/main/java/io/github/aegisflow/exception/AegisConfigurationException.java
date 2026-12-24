package io.github.aegisflow.exception;

public class AegisConfigurationException extends RuntimeException {
    public AegisConfigurationException(String message) {
        super(message);
    }

    public AegisConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
