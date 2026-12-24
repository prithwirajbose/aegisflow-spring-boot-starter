package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.SwallowException;
import io.github.aegisflow.spel.AegisSpelEvaluator;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@Aspect
@Order(ResilienceAspectOrder.SWALLOW)
public final class SwallowExceptionAspect {
    private static final Logger LOGGER = LoggerFactory.getLogger(SwallowExceptionAspect.class);
    private final AegisSpelEvaluator spel;

    public SwallowExceptionAspect(AegisSpelEvaluator spel) {
        this.spel = spel;
    }

    @Around("@annotation(swallow)")
    public Object swallow(ProceedingJoinPoint joinPoint, SwallowException swallow) throws Throwable {
        try {
            return joinPoint.proceed();
        } catch (Throwable failure) {
            if (failure instanceof Error || java.util.Arrays.stream(swallow.exceptions())
                    .noneMatch(type -> type.isInstance(failure))) {
                throw failure;
            }
            log(swallow.logLevel(), "swallowed exception type={} method={}",
                    failure.getClass().getName(), joinPoint.getSignature().toShortString());
            if (!swallow.defaultSpel().isBlank()) {
                Method method = AopUtils.getMostSpecificMethod(
                        ((MethodSignature) joinPoint.getSignature()).getMethod(), joinPoint.getTarget().getClass());
                if (method.getReturnType() == void.class) {
                    return null;
                }
                return spel.evaluate(swallow.defaultSpel(), method.getReturnType(), method, joinPoint.getArgs(),
                        Map.of("error", failure));
            }
            return primitiveDefault(((MethodSignature) joinPoint.getSignature()).getReturnType());
        }
    }

    private static Object primitiveDefault(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) {
            return null;
        }
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0.0f;
        return 0.0d;
    }

    private static void log(io.github.aegisflow.annotation.resilience.LogExecution.Level level,
            String message, Object... args) {
        switch (level) {
            case TRACE -> LOGGER.trace(message, args);
            case DEBUG -> LOGGER.debug(message, args);
            case INFO -> LOGGER.info(message, args);
            case WARN -> LOGGER.warn(message, args);
            case ERROR -> LOGGER.error(message, args);
        }
    }
}
