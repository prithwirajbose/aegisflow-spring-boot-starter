package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Applies a maximum execution time to a method invocation. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Timeout {
    /** Timeout duration in milliseconds. */
    long millis();

    /** Whether to request cancellation of the executing task when the timeout expires. */
    boolean cancelRunning() default true;
}
