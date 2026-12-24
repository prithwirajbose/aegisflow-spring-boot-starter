package io.github.aegisflow.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.aegisflow.spel.AegisSpelEvaluator;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.memory.InMemoryAegisStore;
import io.github.aegisflow.web.AegisRequestCachingFilter;
import io.github.aegisflow.web.AegisWebProtectionInterceptor;
import io.github.aegisflow.masking.AegisMaskingJacksonModule;
import io.github.aegisflow.exception.AegisExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AegisFlowAutoConfigurationTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withConfiguration(AutoConfigurations.of(
                    AegisFlowAutoConfiguration.class,
                    AegisFlowWebAutoConfiguration.class,
                    AegisFlowExceptionAutoConfiguration.class));

    @Test
    void createsDefaultStoreAndEvaluator() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(AegisStore.class);
            assertThat(context).hasSingleBean(InMemoryAegisStore.class);
            assertThat(context).hasSingleBean(AegisSpelEvaluator.class);
            assertThat(context).hasSingleBean(AegisWebProtectionInterceptor.class);
            assertThat(context).hasSingleBean(AegisRequestCachingFilter.class);
            assertThat(context).hasSingleBean(AegisExceptionHandler.class);
            assertThat(context).hasSingleBean(AegisMaskingJacksonModule.class);
            assertThat(context).hasSingleBean(FilterRegistrationBean.class);
        });
    }

    @Test
    void bindsMemoryCapacityAndCanDisableTheStarter() {
        contextRunner
                .withPropertyValues(
                        "aegisflow.store.memory.max-entries=42",
                        "aegisflow.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(AegisStore.class);
                    assertThat(context).doesNotHaveBean(AegisSpelEvaluator.class);
                });
    }

    @Test
    void leavesStoreCreationToOtherAdaptersWhenConfiguredStoreIsNotMemory() {
        contextRunner.withPropertyValues("aegisflow.store.type=redis").run(context -> {
            assertThat(context).doesNotHaveBean(AegisStore.class);
            assertThat(context).hasSingleBean(AegisSpelEvaluator.class);
        });
    }

    @Test
    void rejectsUnsafeJdbcTableNameDuringPropertyBinding() {
        contextRunner
                .withPropertyValues("aegisflow.store.jdbc.table-name=aegis_store;DROP")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseInstanceOf(IllegalArgumentException.class);
                });
    }
}
