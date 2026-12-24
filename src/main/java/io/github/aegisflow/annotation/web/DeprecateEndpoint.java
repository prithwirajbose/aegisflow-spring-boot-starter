package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Adds deprecation metadata to an endpoint for response headers or client guidance. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface DeprecateEndpoint {
    /** Version or date when the endpoint was deprecated. */
    String since() default "";

    /** Date after which the endpoint is expected to be unavailable. */
    String sunsetDate() default "";

    /** Suggested replacement endpoint or operation. */
    String replacement() default "";

    /** Link to migration or deprecation documentation. */
    String link() default "";
}
