package io.github.aegisflow.exception;

/** Indicates that a request exceeded an endpoint's configured rate limit. */
public class RateLimitExceededException extends RuntimeException {
    private final long retryAfterSeconds;

    /**
     * Creates the exception with the minimum wait time before a retry is permitted.
     *
     * @param retryAfterSeconds suggested retry delay, in seconds
     */
    public RateLimitExceededException(long retryAfterSeconds) {
        super("Rate limit exceeded");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /**
     * Returns the suggested retry delay.
     *
     * @return retry delay in seconds
     */
    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
