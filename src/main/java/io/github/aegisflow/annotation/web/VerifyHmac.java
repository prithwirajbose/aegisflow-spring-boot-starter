package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires a request-body HMAC signature before invoking the endpoint. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface VerifyHmac {
    /** Environment property containing the HMAC secret. */
    String secretProperty();

    /** Header containing the submitted signature. */
    String headerName() default "X-Signature";

    /** JCA MAC algorithm used to compute the signature. */
    String algorithm() default "HmacSHA256";

    /** Prefix expected before the hexadecimal signature value. */
    String prefix() default "sha256=";
}
