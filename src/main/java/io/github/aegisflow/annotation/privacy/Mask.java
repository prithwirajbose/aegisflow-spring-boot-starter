package io.github.aegisflow.annotation.privacy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares how a sensitive value should be masked in logs, serialization, or audit changes.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
public @interface Mask {
    /** Selects the masking algorithm. */
    Strategy strategy() default Strategy.FULL;

    /** Number of leading characters to preserve for {@link Strategy#PARTIAL}. */
    int visibleFirst() default 0;

    /** Number of trailing characters to preserve for {@link Strategy#PARTIAL}. */
    int visibleLast() default 0;

    /** Number of trailing characters to preserve for card masking. */
    int keepLast() default 4;

    /** Character used to replace hidden characters. */
    char maskChar() default '*';

    /** Regular expression used by {@link Strategy#CUSTOM_REGEX}. */
    String regex() default "";

    /** Replacement text used by {@link Strategy#CUSTOM_REGEX}. */
    String replacement() default "******";

    /** Built-in masking strategies. */
    enum Strategy {
        /** Replaces the complete value with masking characters. */
        FULL,
        /** Masks an email address while retaining limited identifying characters. */
        EMAIL,
        /** Masks a telephone number while retaining limited identifying characters. */
        PHONE,
        /** Masks a payment-card number, optionally retaining its last digits. */
        CARD,
        /** Preserves configured leading and trailing characters. */
        PARTIAL,
        /** Applies the configured regular expression and replacement. */
        CUSTOM_REGEX
    }
}
