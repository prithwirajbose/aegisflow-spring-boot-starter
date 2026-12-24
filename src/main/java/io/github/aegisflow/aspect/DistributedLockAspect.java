package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.DistributedLock;
import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import io.github.aegisflow.exception.LockAcquisitionException;
import io.github.aegisflow.spel.AegisSpelEvaluator;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.StoreException;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Applies store-backed distributed leases to methods annotated with {@link DistributedLock}. */
@Aspect
@Order(ResilienceAspectOrder.CONCURRENCY - 1)
public final class DistributedLockAspect {
    private final AegisStore store;
    private final AegisSpelEvaluator spel;
    private final AegisFlowProperties properties;

    /**
     * Creates the distributed-lock advice.
     *
     * @param store store used to acquire and release leases
     * @param spel evaluator used for lock-key expressions
     * @param properties starter settings containing the store key prefix and failure policy
     */
    public DistributedLockAspect(AegisStore store, AegisSpelEvaluator spel, AegisFlowProperties properties) {
        this.store = store;
        this.spel = spel;
        this.properties = properties;
    }

    /**
     * Acquires the configured lease, invokes the method, and releases the lease when owned.
     *
     * @param joinPoint intercepted invocation
     * @param lock lock policy declared on the method
     * @return intercepted method result
     * @throws Throwable if the invocation fails or lease acquisition is rejected
     */
    @Around("@annotation(lock)")
    public Object lock(ProceedingJoinPoint joinPoint, DistributedLock lock) throws Throwable {
        if (lock.keyExpression().isBlank() || lock.leaseSeconds() <= 0
                || lock.waitMillis() < 0 || lock.pollIntervalMs() <= 0) {
            throw new IllegalArgumentException("Invalid @DistributedLock configuration");
        }
        Method method = AopUtils.getMostSpecificMethod(
                ((MethodSignature) joinPoint.getSignature()).getMethod(), joinPoint.getTarget().getClass());
        String key = "lock:" + spel.evaluate(lock.keyExpression(), method, joinPoint.getArgs());
        String ownerId = UUID.randomUUID().toString();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(lock.waitMillis());
        boolean acquired;
        try {
            do {
                acquired = store.tryAcquireLock(key, ownerId, Duration.ofSeconds(lock.leaseSeconds()));
                if (acquired || lock.waitMillis() == 0) {
                    break;
                }
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    break;
                }
                TimeUnit.NANOSECONDS.sleep(Math.min(
                        TimeUnit.MILLISECONDS.toNanos(lock.pollIntervalMs()), remaining));
            } while (true);
        } catch (StoreException failure) {
            if (properties.getStore().isFailOpen()) {
                return joinPoint.proceed();
            }
            throw failure;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        }
        if (!acquired) {
            throw new LockAcquisitionException("Could not acquire distributed lock for " + method.toGenericString());
        }
        try {
            return joinPoint.proceed();
        } finally {
            store.releaseLock(key, ownerId);
        }
    }
}
