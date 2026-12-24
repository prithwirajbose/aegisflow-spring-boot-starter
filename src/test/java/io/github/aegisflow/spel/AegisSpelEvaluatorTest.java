package io.github.aegisflow.spel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AegisSpelEvaluatorTest {
    private final AegisSpelEvaluator evaluator = new AegisSpelEvaluator();
    private Method orderMethod;

    @BeforeEach
    void setUp() throws NoSuchMethodException {
        orderMethod = getClass().getDeclaredMethod("order", String.class, int.class);
    }

    @Test
    void exposesParameterNamesAliasesAndExplicitVariables() {
        Object result = evaluator.evaluate(
                "#orderId + ':' + #p1 + ':' + #a0 + ':' + #result",
                orderMethod,
                new Object[] {"ord-7", 3},
                Map.of("result", "accepted"));

        assertThat(result).isEqualTo("ord-7:3:ord-7:accepted");
    }

    @Test
    void exposesHeadersAsCaseInsensitiveMap() {
        Object result = evaluator.evaluate(
                "#headers['X-Request-Id']",
                orderMethod,
                new Object[] {"ord-7", 3},
                Map.of("headers", Map.of("x-request-id", "req-42")));

        assertThat(result).isEqualTo("req-42");
    }

    @Test
    void blocksDangerousTypeLookups() {
        assertThatThrownBy(() -> evaluator.evaluate(
                "T(java.lang.Runtime).getRuntime()",
                orderMethod,
                new Object[] {"ord-7", 3}))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void rejectsBlankExpressionsAndMismatchedArguments() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> evaluator.evaluate(" ", orderMethod, new Object[] {"ord-7", 3}));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> evaluator.evaluate("#p0", orderMethod, new Object[] {"ord-7"}));
    }

    private String order(String orderId, int quantity) {
        return orderId + quantity;
    }
}
