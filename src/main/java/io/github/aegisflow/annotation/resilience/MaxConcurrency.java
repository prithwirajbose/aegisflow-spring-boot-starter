package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Limits the number of concurrent invocations of a method. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface MaxConcurrency {
    /** Maximum number of concurrent invocations allowed. */
    int permits();

    /** Maximum time in milliseconds to wait for an available permit. */
    long waitMillis() default 0;
}
