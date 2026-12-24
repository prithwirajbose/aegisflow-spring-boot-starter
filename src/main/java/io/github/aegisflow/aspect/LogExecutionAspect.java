package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.LogExecution;
import io.github.aegisflow.masking.AegisMasker;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

/** Logs method execution details with privacy-aware value formatting and optional timing metrics. */
@Aspect
@Order(Ordered.LOWEST_PRECEDENCE)
public final class LogExecutionAspect {
    private static final Logger LOGGER = LoggerFactory.getLogger(LogExecutionAspect.class);

    private final AegisMasker masker;
    private final ObjectProvider<MeterRegistry> meterRegistry;

    /**
     * Creates the execution logging advice.
     *
     * @param masker formatter used to mask or omit sensitive values
     * @param meterRegistry optional Micrometer registry for execution timers
     */
    public LogExecutionAspect(AegisMasker masker, ObjectProvider<MeterRegistry> meterRegistry) {
        this.masker = masker;
        this.meterRegistry = meterRegistry;
    }

    /**
     * Logs an invocation, measures its duration, and rethrows any target failure.
     *
     * @param joinPoint intercepted invocation
     * @return target result
     * @throws Throwable if the target method fails
     */
    @Around("@annotation(io.github.aegisflow.annotation.resilience.LogExecution) || "
            + "@within(io.github.aegisflow.annotation.resilience.LogExecution)")
    public Object logExecution(ProceedingJoinPoint joinPoint) throws Throwable {
        Method method = AopUtils.getMostSpecificMethod(
                ((org.aspectj.lang.reflect.MethodSignature) joinPoint.getSignature()).getMethod(),
                joinPoint.getTarget().getClass());
        LogExecution annotation = AnnotatedElementUtils.findMergedAnnotation(method, LogExecution.class);
        if (annotation == null) {
            annotation = AnnotatedElementUtils.findMergedAnnotation(joinPoint.getTarget().getClass(), LogExecution.class);
        }
        if (annotation == null) {
            return joinPoint.proceed();
        }
        if (annotation.slowThresholdMs() < 0) {
            throw new IllegalArgumentException("@LogExecution slowThresholdMs must not be negative");
        }

        String signature = method.toGenericString();
        Object[] args = joinPoint.getArgs();
        String renderedArgs = annotation.logArgs()
                ? Arrays.toString(Arrays.stream(args).map(masker::formatObject).toArray())
                : "<omitted>";
        long started = System.nanoTime();
        Throwable failure = null;
        Object result = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable ex) {
            failure = ex;
            throw ex;
        } finally {
            long elapsedNanos = System.nanoTime() - started;
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(elapsedNanos);
            Object renderedResult = annotation.logResult() ? masker.formatObject(result) : "<omitted>";
            String message = "execution method={} durationMs={} args={} result={} error={}";
            boolean slow = elapsedMs >= annotation.slowThresholdMs();
            if (slow) {
                LOGGER.warn(message, signature, elapsedMs, renderedArgs, renderedResult,
                        failure == null ? "none" : failure.getClass().getName());
            } else {
                logAtLevel(annotation.level(), message, signature, elapsedMs, renderedArgs, renderedResult,
                        failure == null ? "none" : failure.getClass().getName());
            }
            MeterRegistry registry = meterRegistry.getIfAvailable();
            if (registry != null) {
                Timer.builder("aegisflow.execution")
                        .tag("method", method.getName())
                        .tag("outcome", failure == null ? "success" : "failure")
                        .register(registry)
                        .record(elapsedNanos, TimeUnit.NANOSECONDS);
            }
        }
    }

    private static void logAtLevel(LogExecution.Level level, String message, Object... args) {
        switch (level) {
            case TRACE -> LOGGER.trace(message, args);
            case DEBUG -> LOGGER.debug(message, args);
            case INFO -> LOGGER.info(message, args);
            case WARN -> LOGGER.warn(message, args);
            case ERROR -> LOGGER.error(message, args);
        }
    }
}
