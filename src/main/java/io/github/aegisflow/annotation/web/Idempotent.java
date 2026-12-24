package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Idempotent {
    String headerName() default "Idempotency-Key";

    String keyExpression() default "";

    long ttlSeconds() default 86_400;

    boolean includeBodyHash() default true;

    boolean required() default true;
}
