package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Acquires a store-backed distributed lease for the duration of a method invocation. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface DistributedLock {
    /** SpEL expression that produces the logical lock key. */
    String keyExpression();

    /** Lease duration in seconds. */
    long leaseSeconds() default 30;

    /** Maximum time in milliseconds to wait for the lease; zero fails immediately. */
    long waitMillis() default 0;

    /** Polling interval in milliseconds while waiting for the lease. */
    long pollIntervalMs() default 100;
}
