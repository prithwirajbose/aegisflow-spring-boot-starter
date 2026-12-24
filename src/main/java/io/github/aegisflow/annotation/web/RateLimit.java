package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface RateLimit {
    int requests();

    long perSeconds();

    String keyExpression() default "";

    Strategy strategy() default Strategy.FIXED_WINDOW;

    enum Strategy {
        FIXED_WINDOW,
        TOKEN_BUCKET
    }
}
