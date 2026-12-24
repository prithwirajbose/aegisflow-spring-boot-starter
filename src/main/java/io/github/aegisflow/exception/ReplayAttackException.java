package io.github.aegisflow.exception;

/** Indicates that a request timestamp or nonce identifies a replayed request. */
public class ReplayAttackException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public ReplayAttackException(String message) {
        super(message);
    }
}
