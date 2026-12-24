package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.SingleFlight;
import io.github.aegisflow.spel.AegisSpelEvaluator;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Coalesces concurrent method calls sharing a {@link SingleFlight} key. */
@Aspect
@Order(ResilienceAspectOrder.SINGLE_FLIGHT)
public final class SingleFlightAspect {
    private final ConcurrentHashMap<String, CompletableFuture<Object>> flights = new ConcurrentHashMap<>();
    private final AegisSpelEvaluator spel;

    /** Creates single-flight advice using the shared SpEL evaluator. */
    public SingleFlightAspect(AegisSpelEvaluator spel) {
        this.spel = spel;
    }

    /**
     * Shares the result of an in-flight call with concurrent callers using the same key.
     *
     * @param joinPoint intercepted invocation
     * @param singleFlight coalescing policy
     * @return invocation result
     * @throws Throwable if the target invocation fails or waiting times out
     */
    @Around("@annotation(singleFlight)")
    public Object singleFlight(ProceedingJoinPoint joinPoint, SingleFlight singleFlight) throws Throwable {
        if (singleFlight.timeoutMs() <= 0) {
            throw new IllegalArgumentException("@SingleFlight timeoutMs must be greater than zero");
        }
        Method method = AopUtils.getMostSpecificMethod(
                ((MethodSignature) joinPoint.getSignature()).getMethod(), joinPoint.getTarget().getClass());
        String key = singleFlight.keyExpression().isBlank()
                ? method.toGenericString() + Arrays.deepToString(joinPoint.getArgs())
                : String.valueOf(spel.evaluate(singleFlight.keyExpression(), method, joinPoint.getArgs()));
        CompletableFuture<Object> future = new CompletableFuture<>();
        CompletableFuture<Object> current = flights.putIfAbsent(key, future);
        if (current != null) {
            return await(current, singleFlight.timeoutMs());
        }
        try {
            Object result = joinPoint.proceed();
            future.complete(result);
            return result;
        } catch (Throwable failure) {
            future.completeExceptionally(failure);
            throw failure;
        } finally {
            flights.remove(key, future);
        }
    }

    private static Object await(CompletableFuture<Object> future, long timeoutMs) throws Throwable {
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (ExecutionException ex) {
            throw ex.getCause();
        } catch (TimeoutException ex) {
            throw new io.github.aegisflow.exception.AegisTimeoutException(
                    "Timed out waiting for an in-flight invocation", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw ex;
        }
    }
}
