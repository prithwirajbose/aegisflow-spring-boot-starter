package io.github.aegisflow.annotation.resilience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Logs method execution details and optionally records a Micrometer timer. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface LogExecution {
    /** Whether method arguments are included in log output. */
    boolean logArgs() default true;

    /** Whether the returned value is included in log output. */
    boolean logResult() default true;

    /** Duration in milliseconds above which an invocation is reported as slow. */
    long slowThresholdMs() default 1_000;

    /** Log level used for normal execution records. */
    Level level() default Level.INFO;

    /** Supported execution log levels. */
    enum Level {
        /** Trace-level logging. */
        TRACE,
        /** Debug-level logging. */
        DEBUG,
        /** Informational logging. */
        INFO,
        /** Warning-level logging. */
        WARN,
        /** Error-level logging. */
        ERROR
    }
}
