package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Repeats an invocation until its result matches a condition or retry limits are reached. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RetryResult {
    /** SpEL condition that must become true for the result to be accepted. */
    String until() default "";

    /** SpEL condition that determines whether another attempt should be made. */
    String retryIf() default "";

    /** Maximum number of attempts, including the initial invocation. */
    int maxAttempts() default 3;

    /** Initial delay between attempts in milliseconds. */
    long backoffMs() default 500;

    /** Multiplier applied to the delay after each failed attempt. */
    double multiplier() default 1.5;

    /** Upper bound for the backoff delay in milliseconds. */
    long maxBackoffMs() default 10_000;

    /** Whether to randomize delays to reduce synchronized retries. */
    boolean jitter() default true;

    /** Exception types that qualify for retry; an empty list uses result conditions only. */
    Class<? extends Throwable>[] retryOn() default {};
}
