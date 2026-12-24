package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.RetryResult;
import io.github.aegisflow.spel.AegisSpelEvaluator;
import java.util.Map;
import java.util.Collections;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Retries method invocations according to {@link RetryResult} conditions and limits. */
@Aspect
@Order(ResilienceAspectOrder.RETRY)
public final class RetryResultAspect {
    private final AegisSpelEvaluator spel;

    /** Creates retry advice using the shared SpEL evaluator. */
    public RetryResultAspect(AegisSpelEvaluator spel) {
        this.spel = spel;
    }

    /**
     * Repeats an invocation according to the retry policy and evaluates configured result conditions.
     *
     * @param joinPoint intercepted invocation
     * @param retry retry configuration
     * @return accepted invocation result
     * @throws Throwable if attempts are exhausted or an unhandled failure occurs
     */
    @Around("@annotation(retry)")
    public Object retry(ProceedingJoinPoint joinPoint, RetryResult retry) throws Throwable {
        validate(retry);
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        long backoff = retry.backoffMs();
        for (int attempt = 1; ; attempt++) {
            Object result;
            try {
                result = joinPoint.proceed();
            } catch (Throwable failure) {
                if (failure instanceof Error || attempt >= retry.maxAttempts() || !matches(retry.retryOn(), failure)) {
                    throw failure;
                }
                pause(backoff, retry.jitter());
                backoff = nextBackoff(backoff, retry.multiplier(), retry.maxBackoffMs());
                continue;
            }
            if (attempt >= retry.maxAttempts() || !shouldRetry(retry, signature, joinPoint.getArgs(), result)) {
                return result;
            }
            pause(backoff, retry.jitter());
            backoff = nextBackoff(backoff, retry.multiplier(), retry.maxBackoffMs());
        }
    }

    private boolean shouldRetry(RetryResult retry, MethodSignature signature, Object[] args, Object result) {
        if (!retry.until().isBlank()) {
            Boolean done = spel.evaluate(retry.until(), Boolean.class, signature.getMethod(), args,
                    Collections.singletonMap("result", result));
            return !Boolean.TRUE.equals(done);
        }
        return !retry.retryIf().isBlank()
                && Boolean.TRUE.equals(spel.evaluate(
                        retry.retryIf(), Boolean.class, signature.getMethod(), args,
                        Collections.singletonMap("result", result)));
    }

    private static boolean matches(Class<? extends Throwable>[] types, Throwable failure) {
        for (Class<? extends Throwable> type : types) {
            if (type.isInstance(failure)) {
                return true;
            }
        }
        return false;
    }

    private static long nextBackoff(long current, double multiplier, long maximum) {
        if (current >= maximum) {
            return maximum;
        }
        double next = current * multiplier;
        return next >= maximum ? maximum : Math.max(0, (long) next);
    }

    private static void pause(long backoffMs, boolean jitter) throws InterruptedException {
        long delay = jitter && backoffMs > 0
                ? ThreadLocalRandom.current().nextLong(backoffMs)
                : backoffMs;
        try {
            TimeUnit.MILLISECONDS.sleep(delay);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        }
    }

    private static void validate(RetryResult retry) {
        if (retry.maxAttempts() < 1 || retry.backoffMs() < 0 || retry.maxBackoffMs() < 0
                || retry.multiplier() < 1 || !Double.isFinite(retry.multiplier())) {
            throw new IllegalArgumentException("Invalid @RetryResult configuration");
        }
        if (!retry.until().isBlank() && !retry.retryIf().isBlank()) {
            throw new IllegalArgumentException("@RetryResult must set either until or retryIf, not both");
        }
    }
}
