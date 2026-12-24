package io.github.aegisflow.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.aegisflow.annotation.resilience.Fallback;
import io.github.aegisflow.annotation.resilience.MaxConcurrency;
import io.github.aegisflow.annotation.resilience.RetryResult;
import io.github.aegisflow.annotation.resilience.SingleFlight;
import io.github.aegisflow.annotation.resilience.SwallowException;
import io.github.aegisflow.annotation.resilience.Timeout;
import io.github.aegisflow.annotation.resilience.LogExecution;
import io.github.aegisflow.annotation.resilience.DistributedLock;
import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import io.github.aegisflow.exception.AegisTimeoutException;
import io.github.aegisflow.exception.BulkheadFullException;
import io.github.aegisflow.spel.AegisSpelEvaluator;
import io.github.aegisflow.store.memory.InMemoryAegisStore;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

class ResilienceAspectsTest {
    @Test
    void retriesUntilResultExpressionIsSatisfied() {
        TestService target = new TestService();
        TestService proxy = proxy(target, new RetryResultAspect(new AegisSpelEvaluator()));

        assertThat(proxy.retry()).isEqualTo(3);
        assertThat(target.attempts.get()).isEqualTo(3);
    }

    @Test
    void fallsBackAndSwallowsOnlyConfiguredExceptions() {
        TestService target = new TestService();
        TestService proxy = proxy(target,
                new FallbackAspect(),
                new SwallowExceptionAspect(new AegisSpelEvaluator()));

        assertThat(proxy.fallback("order")).isEqualTo("fallback:order");
        assertThat(proxy.swallow()).isEqualTo("caught:failure");
        assertThat(proxy.primitive()).isZero();
        assertThatThrownBy(proxy::notSwallowed).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void timeoutCancelsRunningInvocationAndReturnsDomainException() throws Exception {
        TestService target = new TestService();
        TestService proxy = proxy(target, new TimeoutAspect());
        ExecutorService callers = Executors.newSingleThreadExecutor();
        try {
            Future<String> call = callers.submit(proxy::timed);
            assertThat(target.started.await(2, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> call.get(2, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(AegisTimeoutException.class);
            target.release.countDown();
        } finally {
            callers.shutdownNow();
        }
    }

    @Test
    void maxConcurrencyRejectsWhenItsPermitIsHeld() throws Exception {
        TestService target = new TestService();
        TestService proxy = proxy(target, new MaxConcurrencyAspect());
        ExecutorService callers = Executors.newSingleThreadExecutor();
        try {
            Future<String> first = callers.submit(proxy::limited);
            assertThat(target.started.await(2, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(proxy::limited).isInstanceOf(BulkheadFullException.class);

            target.release.countDown();
            assertThat(first.get(2, TimeUnit.SECONDS)).isEqualTo("done");
        } finally {
            target.release.countDown();
            callers.shutdownNow();
        }
    }

    @Test
    void singleFlightCoalescesConcurrentInvocations() throws Exception {
        TestService target = new TestService();
        TestService proxy = proxy(target, new SingleFlightAspect(new AegisSpelEvaluator()));
        ExecutorService callers = Executors.newFixedThreadPool(2);
        AtomicReference<Thread> followerThread = new AtomicReference<>();
        try {
            Future<String> first = callers.submit(() -> proxy.load("key"));
            assertThat(target.started.await(2, TimeUnit.SECONDS)).isTrue();
            Future<String> follower = callers.submit(() -> {
                followerThread.set(Thread.currentThread());
                return proxy.load("key");
            });
            waitUntilWaiting(followerThread);
            target.release.countDown();

            assertThat(first.get(2, TimeUnit.SECONDS)).isEqualTo("value");
            assertThat(follower.get(2, TimeUnit.SECONDS)).isEqualTo("value");
            assertThat(target.loadCalls.get()).isEqualTo(1);
        } finally {
            target.release.countDown();
            callers.shutdownNow();
        }
    }

    @Test
    void distributedLockReleasesItsLeaseAndExecutionLogsRecordMetrics() {
        TestService target = new TestService();
        AegisFlowProperties properties = new AegisFlowProperties();
        InMemoryAegisStore store = new InMemoryAegisStore(100, java.time.Clock.systemUTC());
        TestService locked = proxy(target,
                new DistributedLockAspect(store, new AegisSpelEvaluator(), properties));
        assertThat(locked.locked("resource")).isEqualTo("locked");
        assertThat(store.tryAcquireLock("lock:resource", "other", java.time.Duration.ofSeconds(1))).isTrue();

        TestService logTarget = new TestService();
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        beans.registerSingleton("meterRegistry", registry);
        TestService logged = proxy(logTarget,
                new LogExecutionAspect(new io.github.aegisflow.masking.AegisMasker(),
                        beans.getBeanProvider(io.micrometer.core.instrument.MeterRegistry.class)));

        assertThat(logged.logged("value")).isEqualTo("logged:value");
        assertThat(registry.get("aegisflow.execution").timer().count()).isEqualTo(1);
        registry.close();
    }

    private static void waitUntilWaiting(AtomicReference<Thread> threadReference) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < deadline) {
            Thread thread = threadReference.get();
            if (thread != null && (thread.getState() == Thread.State.WAITING
                    || thread.getState() == Thread.State.TIMED_WAITING)) {
                return;
            }
            Thread.sleep(1);
        }
        throw new AssertionError("Concurrent invocation did not wait for the in-flight call");
    }

    private static TestService proxy(TestService target, Object... aspects) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        for (Object aspect : aspects) {
            factory.addAspect(aspect);
        }
        return factory.getProxy();
    }

    static class TestService {
        final AtomicInteger attempts = new AtomicInteger();
        final AtomicInteger loadCalls = new AtomicInteger();
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger lockCalls = new AtomicInteger();

        @RetryResult(until = "#result >= 3", maxAttempts = 3, backoffMs = 0, jitter = false)
        public int retry() {
            return attempts.incrementAndGet();
        }

        @Fallback(method = "recover", fallbackOn = IllegalArgumentException.class)
        public String fallback(String input) {
            throw new IllegalArgumentException("unavailable");
        }

        public String recover(String input) {
            return "fallback:" + input;
        }

        @SwallowException(defaultSpel = "'caught:' + #error.message")
        public String swallow() {
            throw new IllegalStateException("failure");
        }

        @SwallowException
        public int primitive() {
            throw new IllegalArgumentException("failure");
        }

        @SwallowException(exceptions = IllegalArgumentException.class)
        public String notSwallowed() {
            throw new IllegalStateException("failure");
        }

        @Timeout(millis = 20)
        public String timed() {
            started.countDown();
            awaitRelease();
            return "late";
        }

        @MaxConcurrency(permits = 1)
        public String limited() {
            started.countDown();
            awaitRelease();
            return "done";
        }

        @SingleFlight
        public String load(String key) {
            loadCalls.incrementAndGet();
            started.countDown();
            awaitRelease();
            return "value";
        }

        @DistributedLock(keyExpression = "#p0")
        public String locked(String key) {
            lockCalls.incrementAndGet();
            return "locked";
        }

        @LogExecution(slowThresholdMs = 5_000)
        public String logged(String value) {
            return "logged:" + value;
        }

        private void awaitRelease() {
            try {
                release.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            }
        }
    }
}
