package io.github.aegisflow.exception;

/** Indicates that a request's HMAC signature is missing or invalid. */
public class InvalidSignatureException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public InvalidSignatureException(String message) {
        super(message);
    }
}
