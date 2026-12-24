package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requests normalization and cleanup of a string value at supported input/output boundaries. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
public @interface Sanitize {
    /** Whether leading and trailing whitespace should be removed. */
    boolean trim() default true;

    /** Whether markup tags should be stripped. */
    boolean stripHtml() default true;

    /** Whether Unicode text should be normalized. */
    boolean normalizeUnicode() default true;
}
