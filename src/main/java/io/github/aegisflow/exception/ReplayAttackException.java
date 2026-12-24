package io.github.aegisflow.exception;

public class ReplayAttackException extends RuntimeException {
    public ReplayAttackException(String message) {
        super(message);
    }
}
