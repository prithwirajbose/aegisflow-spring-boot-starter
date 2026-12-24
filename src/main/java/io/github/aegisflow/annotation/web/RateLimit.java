package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Limits the number of requests an endpoint accepts during a configured interval. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface RateLimit {
    /** Maximum number of requests in the interval. */
    int requests();

    /** Length of the interval in seconds. */
    long perSeconds();

    /** Optional SpEL expression used to derive the rate-limit key. */
    String keyExpression() default "";

    /** Algorithm used to track request allowance. */
    Strategy strategy() default Strategy.FIXED_WINDOW;

    /** Supported rate limiting algorithms. */
    enum Strategy {
        /** Allows a fixed number of requests per time window. */
        FIXED_WINDOW,
        /** Refills request tokens gradually over time. */
        TOKEN_BUCKET
    }
}
