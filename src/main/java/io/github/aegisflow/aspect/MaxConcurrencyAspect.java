package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.MaxConcurrency;
import io.github.aegisflow.exception.BulkheadFullException;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@Aspect
@Order(ResilienceAspectOrder.CONCURRENCY)
public final class MaxConcurrencyAspect {
    private final ConcurrentHashMap<Method, Semaphore> semaphores = new ConcurrentHashMap<>();

    @Around("@annotation(limit)")
    public Object limit(ProceedingJoinPoint joinPoint, MaxConcurrency limit) throws Throwable {
        if (limit.permits() <= 0 || limit.waitMillis() < 0) {
            throw new IllegalArgumentException("Invalid @MaxConcurrency configuration");
        }
        Method method = AopUtils.getMostSpecificMethod(
                ((MethodSignature) joinPoint.getSignature()).getMethod(), joinPoint.getTarget().getClass());
        Semaphore semaphore = semaphores.computeIfAbsent(method, ignored -> new Semaphore(limit.permits(), true));
        boolean acquired;
        try {
            acquired = semaphore.tryAcquire(limit.waitMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw ex;
        }
        if (!acquired) {
            throw new BulkheadFullException("Concurrency limit reached for " + method.toGenericString());
        }
        try {
            return joinPoint.proceed();
        } finally {
            semaphore.release();
        }
    }
}
