package io.github.aegisflow.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AegisExceptionHandlerTest {
    private final AegisExceptionHandler handler = new AegisExceptionHandler(
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

    @Test
    void mapsDomainFailuresToProblemDetailStatusesAndProperties() {
        var unauthorized = handler.handleAegisException(new InvalidSignatureException("invalid"));
        assertThat(unauthorized.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(unauthorized.getBody().getProperties())
                .containsEntry("code", "InvalidSignatureException")
                .containsEntry("timestamp", Instant.parse("2026-01-01T00:00:00Z"));

        var limited = handler.handleAegisException(new RateLimitExceededException(30));
        assertThat(limited.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(limited.getBody().getProperties()).containsEntry("retryAfterSeconds", 30L);

        assertThat(handler.handleAegisException(new AegisTimeoutException("timeout")).getStatusCode())
                .isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(handler.handleAegisException(new IdempotencyPayloadMismatchException("mismatch")).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }
}
