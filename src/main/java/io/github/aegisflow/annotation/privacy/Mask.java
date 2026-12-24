package io.github.aegisflow.annotation.privacy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
public @interface Mask {
    Strategy strategy() default Strategy.FULL;

    int visibleFirst() default 0;

    int visibleLast() default 0;

    int keepLast() default 4;

    char maskChar() default '*';

    String regex() default "";

    String replacement() default "******";

    enum Strategy {
        FULL,
        EMAIL,
        PHONE,
        CARD,
        PARTIAL,
        CUSTOM_REGEX
    }
}
