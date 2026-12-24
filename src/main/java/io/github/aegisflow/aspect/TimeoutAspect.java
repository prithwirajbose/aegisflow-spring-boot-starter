package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.Timeout;
import io.github.aegisflow.exception.AegisTimeoutException;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Applies the timeout policy declared by {@link Timeout}. */
@Aspect
@Order(ResilienceAspectOrder.TIMEOUT)
public final class TimeoutAspect {
    private static final ExecutorService EXECUTOR = createExecutor();

    /**
     * Executes the target with a time limit.
     *
     * @param joinPoint intercepted invocation
     * @param timeout timeout policy
     * @return target result
     * @throws Throwable if the target fails or its execution exceeds the configured time limit
     */
    @Around("@annotation(timeout)")
    public Object timeout(ProceedingJoinPoint joinPoint, Timeout timeout) throws Throwable {
        if (timeout.millis() <= 0) {
            throw new IllegalArgumentException("@Timeout millis must be greater than zero");
        }
        Future<Object> future = EXECUTOR.submit(() -> {
            try {
                return joinPoint.proceed();
            } catch (Throwable failure) {
                throw new InvocationTargetException(failure);
            }
        });
        try {
            return future.get(timeout.millis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            if (timeout.cancelRunning()) {
                future.cancel(true);
            }
            throw new AegisTimeoutException("Invocation exceeded timeout of " + timeout.millis() + "ms", ex);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            throw cause instanceof InvocationTargetException invocation
                    ? invocation.getCause()
                    : cause;
        } catch (InterruptedException ex) {
            if (timeout.cancelRunning()) {
                future.cancel(true);
            }
            Thread.currentThread().interrupt();
            throw ex;
        }
    }

    private static ExecutorService createExecutor() {
        try {
            return (ExecutorService) Executors.class.getMethod("newVirtualThreadPerTaskExecutor").invoke(null);
        } catch (NoSuchMethodException ignored) {
            AtomicInteger sequence = new AtomicInteger();
            ThreadFactory factory = task -> {
                Thread thread = new Thread(task, "aegisflow-timeout-" + sequence.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            };
            return Executors.newCachedThreadPool(factory);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot initialize timeout executor", ex);
        }
    }
}
