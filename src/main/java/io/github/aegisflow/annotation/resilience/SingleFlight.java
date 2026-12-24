package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Coalesces concurrent calls with the same key so only one invocation runs at a time. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SingleFlight {
    /** Optional SpEL expression for the coalescing key; defaults to a method-derived key. */
    String keyExpression() default "";

    /** Maximum time in milliseconds to wait for the in-flight invocation. */
    long timeoutMs() default 30_000;
}
