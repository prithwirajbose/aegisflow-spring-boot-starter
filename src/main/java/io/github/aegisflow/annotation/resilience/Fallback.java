package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Invokes a same-bean fallback method when the annotated method throws a configured exception. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Fallback {
    /** Name of the fallback method to invoke. */
    String method();

    /** Exception types that trigger fallback invocation. */
    Class<? extends Throwable>[] fallbackOn() default {Throwable.class};
}
