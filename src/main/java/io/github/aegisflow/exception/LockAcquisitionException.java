package io.github.aegisflow.exception;

/** Indicates that a distributed lock could not be acquired or released safely. */
public class LockAcquisitionException extends RuntimeException {
    /** Creates the exception with a diagnostic message. */
    public LockAcquisitionException(String message) {
        super(message);
    }
}
