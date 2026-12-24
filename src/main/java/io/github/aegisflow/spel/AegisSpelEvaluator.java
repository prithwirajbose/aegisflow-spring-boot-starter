package io.github.aegisflow.spel;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.EvaluationException;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.TypeLocator;
import org.springframework.expression.spel.SpelEvaluationException;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.expression.spel.support.StandardTypeLocator;

/**
 * Evaluates configured SpEL expressions against method arguments and explicit context variables.
 */
public final class AegisSpelEvaluator {
    private static final Set<String> BLOCKED_TYPES = Set.of(
            "Runtime", "java.lang.Runtime",
            "ProcessBuilder", "java.lang.ProcessBuilder",
            "ScriptEngine", "javax.script.ScriptEngine",
            "AbstractScriptEngine", "javax.script.AbstractScriptEngine");

    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNames = new DefaultParameterNameDiscoverer();
    private final ConcurrentHashMap<String, Expression> expressions = new ConcurrentHashMap<>();
    private final TypeLocator typeLocator = new RestrictedTypeLocator();

    /**
     * Evaluates an expression using method parameters as its context variables.
     *
     * @param source SpEL expression
     * @param method method whose parameters provide the evaluation context
     * @param arguments invocation arguments in declaration order
     * @return expression result
     */
    public Object evaluate(String source, Method method, Object[] arguments) {
        return evaluate(source, method, arguments, Map.of());
    }

    /**
     * Evaluates an expression with method parameters and caller-supplied variables.
     *
     * @param source SpEL expression
     * @param method method whose parameters provide the evaluation context
     * @param arguments invocation arguments in declaration order
     * @param variables additional named values exposed to the expression
     * @return expression result
     */
    public Object evaluate(String source, Method method, Object[] arguments, Map<String, ?> variables) {
        return expression(source).getValue(context(method, arguments, variables));
    }

    /**
     * Evaluates an expression and converts its result to the requested type.
     *
     * @param source SpEL expression
     * @param resultType expected result type
     * @param method method whose parameters provide the evaluation context
     * @param arguments invocation arguments in declaration order
     * @param variables additional named values exposed to the expression
     * @param <T> expected result type
     * @return converted expression result
     */
    public <T> T evaluate(
            String source, Class<T> resultType, Method method, Object[] arguments, Map<String, ?> variables) {
        Objects.requireNonNull(resultType, "resultType");
        return expression(source).getValue(context(method, arguments, variables), resultType);
    }

    /**
     * Returns an immutable case-insensitive copy of HTTP headers.
     *
     * @param headers source header map
     * @return headers addressable without regard to key case
     */
    public static Map<String, String> caseInsensitiveHeaders(Map<String, String> headers) {
        TreeMap<String, String> normalized = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        normalized.putAll(Objects.requireNonNull(headers, "headers"));
        return Collections.unmodifiableMap(normalized);
    }

    private Expression expression(String source) {
        Objects.requireNonNull(source, "source");
        if (source.isBlank()) {
            throw new IllegalArgumentException("SpEL expression must not be blank");
        }
        return expressions.computeIfAbsent(source, parser::parseExpression);
    }

    private EvaluationContext context(Method method, Object[] arguments, Map<String, ?> variables) {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(variables, "variables");
        Object[] args = arguments == null ? new Object[0] : arguments;
        if (method.getParameterCount() != args.length) {
            throw new IllegalArgumentException("Argument count does not match method " + method.toGenericString());
        }

        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setTypeLocator(typeLocator);
        String[] names = parameterNames.getParameterNames(method);
        for (int i = 0; i < args.length; i++) {
            context.setVariable("p" + i, args[i]);
            context.setVariable("a" + i, args[i]);
            if (names != null) {
                context.setVariable(names[i], args[i]);
            }
        }
        variables.forEach((name, value) -> {
            Objects.requireNonNull(name, "variable name");
            Object normalizedValue = "headers".equals(name) && value instanceof Map<?, ?> map
                    ? normalizeHeaders(map)
                    : value;
            context.setVariable(name, normalizedValue);
        });
        return context;
    }

    private static Map<String, String> normalizeHeaders(Map<?, ?> headers) {
        TreeMap<String, String> normalized = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach((key, value) -> normalized.put(
                Objects.toString(key),
                value == null ? null : value.toString()));
        return Collections.unmodifiableMap(normalized);
    }

    /** Restricts expression type references that could create processes or scripts. */
    private static final class RestrictedTypeLocator implements TypeLocator {
        private final StandardTypeLocator delegate = new StandardTypeLocator();

        @Override
        public Class<?> findType(String typeName) throws EvaluationException {
            if (BLOCKED_TYPES.contains(typeName)) {
                throw new SpelEvaluationException(
                        org.springframework.expression.spel.SpelMessage.TYPE_NOT_FOUND, typeName);
            }
            return delegate.findType(typeName);
        }
    }
}
