package io.github.aegisflow.aspect;

import io.github.aegisflow.annotation.resilience.Fallback;
import io.github.aegisflow.exception.AegisConfigurationException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Invokes configured fallback methods for matching failures. */
@Aspect
@Order(ResilienceAspectOrder.FALLBACK)
public final class FallbackAspect {
    /**
     * Invokes the target method and dispatches eligible failures to its fallback method.
     *
     * @param joinPoint intercepted invocation
     * @param fallback fallback configuration
     * @return target or fallback result
     * @throws Throwable when the failure is not handled or fallback invocation fails
     */
    @Around("@annotation(fallback)")
    public Object fallback(ProceedingJoinPoint joinPoint, Fallback fallback) throws Throwable {
        if (fallback.method().isBlank()) {
            throw new AegisConfigurationException("@Fallback method must not be blank");
        }
        try {
            return joinPoint.proceed();
        } catch (Throwable failure) {
            if (failure instanceof Error || Arrays.stream(fallback.fallbackOn()).noneMatch(type -> type.isInstance(failure))) {
                throw failure;
            }
            Method original = AopUtils.getMostSpecificMethod(
                    ((MethodSignature) joinPoint.getSignature()).getMethod(), joinPoint.getTarget().getClass());
            Method method = findFallback(joinPoint.getTarget().getClass(), fallback.method(), original.getParameterTypes(), false);
            Object[] arguments = joinPoint.getArgs();
            if (method == null) {
                method = findFallback(joinPoint.getTarget().getClass(), fallback.method(), original.getParameterTypes(), true);
                if (method != null) {
                    arguments = Arrays.copyOf(arguments, arguments.length + 1);
                    arguments[arguments.length - 1] = failure;
                }
            }
            if (method == null) {
                throw new AegisConfigurationException(
                        "No fallback method '" + fallback.method() + "' matches " + original.toGenericString());
            }
            try {
                if (!method.canAccess(joinPoint.getTarget())) {
                    method.setAccessible(true);
                }
                return method.invoke(joinPoint.getTarget(), arguments);
            } catch (InvocationTargetException invocation) {
                throw invocation.getCause();
            } catch (ReflectiveOperationException | SecurityException ex) {
                throw new AegisConfigurationException("Cannot invoke fallback method " + method, ex);
            }
        }
    }

    private static Method findFallback(Class<?> target, String name, Class<?>[] types, boolean withFailure) {
        for (Class<?> type = target; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (!method.getName().equals(name) || method.getParameterCount() != types.length + (withFailure ? 1 : 0)) {
                    continue;
                }
                Class<?>[] candidate = method.getParameterTypes();
                boolean matches = true;
                for (int i = 0; i < types.length; i++) {
                    if (!candidate[i].isAssignableFrom(types[i])) {
                        matches = false;
                        break;
                    }
                }
                if (matches && (!withFailure || Throwable.class.isAssignableFrom(candidate[candidate.length - 1]))) {
                    return method;
                }
            }
        }
        return null;
    }
}
