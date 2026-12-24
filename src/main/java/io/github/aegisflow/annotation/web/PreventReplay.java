package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Rejects requests with stale timestamps or previously observed nonces. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface PreventReplay {
    /** Header containing the request timestamp. */
    String headerName() default "X-Timestamp";

    /** Header containing the unique request nonce. */
    String nonceHeaderName() default "X-Nonce";

    /** Maximum timestamp drift from the server clock, in seconds. */
    long maxDriftSeconds() default 30;

    /** Timestamp representation expected in the timestamp header. */
    Format format() default Format.EPOCH_SECONDS;

    /** Whether a nonce header is mandatory and must be unique. */
    boolean requireNonce() default false;

    /** Supported timestamp header formats. */
    enum Format {
        /** Unix epoch seconds. */
        EPOCH_SECONDS,
        /** Unix epoch milliseconds. */
        EPOCH_MILLIS,
        /** ISO-8601 date-time text. */
        ISO_8601
    }
}
