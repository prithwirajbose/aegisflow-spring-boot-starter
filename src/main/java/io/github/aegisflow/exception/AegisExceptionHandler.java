package io.github.aegisflow.exception;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps known AegisFlow request failures to RFC 7807 problem responses. */
@RestControllerAdvice
public final class AegisExceptionHandler {
    private final Clock clock;

    /**
     * Creates the handler with the clock used for response timestamps.
     *
     * @param clock clock used to produce deterministic problem timestamps
     */
    public AegisExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    /**
     * Converts a recognized AegisFlow exception into a problem response.
     *
     * @param exception request failure to render
     * @return RFC 7807 response with an appropriate HTTP status and stable error code
     */
    @ExceptionHandler({
            MissingIdempotencyKeyException.class,
            InvalidSignatureException.class,
            ReplayAttackException.class,
            IpBlockedException.class,
            ConcurrentRequestException.class,
            IdempotencyPayloadMismatchException.class,
            RateLimitExceededException.class,
            BulkheadFullException.class,
            AegisTimeoutException.class,
            LockAcquisitionException.class
    })
    public ResponseEntity<ProblemDetail> handleAegisException(RuntimeException exception) {
        HttpStatus status = status(exception);
        String code = exception.getClass().getSimpleName();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, safeDetail(exception));
        problem.setTitle(status.getReasonPhrase());
        problem.setType(java.net.URI.create("https://aegisflow.io/problems/" + code));
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now(clock));
        if (exception instanceof RateLimitExceededException rateLimit) {
            problem.setProperty("retryAfterSeconds", rateLimit.getRetryAfterSeconds());
        }
        return ResponseEntity.status(status).body(problem);
    }

    private static HttpStatus status(RuntimeException exception) {
        if (exception instanceof MissingIdempotencyKeyException) return HttpStatus.BAD_REQUEST;
        if (exception instanceof InvalidSignatureException || exception instanceof ReplayAttackException) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (exception instanceof IpBlockedException) return HttpStatus.FORBIDDEN;
        if (exception instanceof ConcurrentRequestException || exception instanceof LockAcquisitionException) {
            return HttpStatus.CONFLICT;
        }
        if (exception instanceof IdempotencyPayloadMismatchException) return HttpStatus.UNPROCESSABLE_ENTITY;
        if (exception instanceof RateLimitExceededException || exception instanceof BulkheadFullException) {
            return HttpStatus.TOO_MANY_REQUESTS;
        }
        if (exception instanceof AegisTimeoutException) return HttpStatus.GATEWAY_TIMEOUT;
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private static String safeDetail(RuntimeException exception) {
        if (exception instanceof RateLimitExceededException
                || exception instanceof BulkheadFullException
                || exception instanceof AegisTimeoutException
                || exception instanceof LockAcquisitionException) {
            return exception.getMessage();
        }
        return exception.getMessage() == null ? "Request rejected" : exception.getMessage();
    }
}
