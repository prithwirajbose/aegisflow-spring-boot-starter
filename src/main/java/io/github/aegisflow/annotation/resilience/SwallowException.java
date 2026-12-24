package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Handles selected exceptions and returns a configured default instead of propagating them. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SwallowException {
    /** Exception types to handle. */
    Class<? extends Throwable>[] exceptions() default {Exception.class};

    /** Log level used when a matching exception is handled. */
    LogExecution.Level logLevel() default LogExecution.Level.WARN;

    /** Optional SpEL expression used to compute the fallback result. */
    String defaultSpel() default "";
}
