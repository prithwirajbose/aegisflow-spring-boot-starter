package io.github.aegisflow.exception;

/** Indicates an invalid or inconsistent AegisFlow configuration. */
public class AegisConfigurationException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public AegisConfigurationException(String message) {
        super(message);
    }

    /** Creates the exception with a diagnostic message and underlying cause. */
    public AegisConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
