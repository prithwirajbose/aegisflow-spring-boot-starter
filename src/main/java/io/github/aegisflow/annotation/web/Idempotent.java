package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Enables idempotency-key validation and cached response replay for an endpoint. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Idempotent {
    /** Request header containing the idempotency key. */
    String headerName() default "Idempotency-Key";

    /** Optional SpEL expression used to derive the logical key. */
    String keyExpression() default "";

    /** Retention time for an idempotency result, in seconds. */
    long ttlSeconds() default 86_400;

    /** Whether the request body hash is included when checking key reuse. */
    boolean includeBodyHash() default true;

    /** Whether requests without an idempotency key are rejected. */
    boolean required() default true;
}
