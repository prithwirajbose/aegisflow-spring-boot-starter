package io.github.aegisflow.exception;

/** Indicates that a request's client address is not permitted by an endpoint IP policy. */
public class IpBlockedException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public IpBlockedException(String message) {
        super(message);
    }
}
