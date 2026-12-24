package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface PreventReplay {
    String headerName() default "X-Timestamp";

    String nonceHeaderName() default "X-Nonce";

    long maxDriftSeconds() default 30;

    Format format() default Format.EPOCH_SECONDS;

    boolean requireNonce() default false;

    enum Format {
        EPOCH_SECONDS,
        EPOCH_MILLIS,
        ISO_8601
    }
}
