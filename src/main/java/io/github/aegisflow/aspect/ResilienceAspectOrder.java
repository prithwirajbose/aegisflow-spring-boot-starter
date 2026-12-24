package io.github.aegisflow.aspect;

import org.springframework.core.Ordered;

/** Defines consistent ordering for AegisFlow resilience advice. */
final class ResilienceAspectOrder {
    static final int RETRY = Ordered.HIGHEST_PRECEDENCE + 100;
    static final int FALLBACK = Ordered.HIGHEST_PRECEDENCE + 200;
    static final int SWALLOW = Ordered.HIGHEST_PRECEDENCE + 300;
    static final int SINGLE_FLIGHT = Ordered.HIGHEST_PRECEDENCE + 400;
    static final int TIMEOUT = Ordered.HIGHEST_PRECEDENCE + 500;
    static final int CONCURRENCY = Ordered.HIGHEST_PRECEDENCE + 600;

    private ResilienceAspectOrder() {
    }
}
