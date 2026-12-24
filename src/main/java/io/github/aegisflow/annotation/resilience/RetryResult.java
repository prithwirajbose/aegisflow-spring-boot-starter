package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RetryResult {
    String until() default "";

    String retryIf() default "";

    int maxAttempts() default 3;

    long backoffMs() default 500;

    double multiplier() default 1.5;

    long maxBackoffMs() default 10_000;

    boolean jitter() default true;

    Class<? extends Throwable>[] retryOn() default {};
}
