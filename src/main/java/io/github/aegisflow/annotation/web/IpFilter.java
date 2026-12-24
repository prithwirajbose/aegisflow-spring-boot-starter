package io.github.aegisflow.annotation.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Restricts endpoint access using IPv4/IPv6 addresses or CIDR ranges. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface IpFilter {
    /** Allow-listed addresses or CIDR ranges; an empty list does not impose an allow-list. */
    String[] allow() default {};

    /** Deny-listed addresses or CIDR ranges, evaluated before the allow-list. */
    String[] deny() default {};
}
