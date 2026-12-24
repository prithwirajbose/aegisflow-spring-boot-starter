package io.github.aegisflow.autoconfigure;

import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.web.AegisRequestCachingFilter;
import io.github.aegisflow.web.AegisWebProtectionInterceptor;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registers Spring MVC protections and request-body caching when web dependencies are present. */
@AutoConfiguration(after = AegisFlowAutoConfiguration.class)
@ConditionalOnClass(name = {
        "org.springframework.web.servlet.config.annotation.WebMvcConfigurer",
        "com.fasterxml.jackson.databind.ObjectMapper",
        "jakarta.servlet.Filter"
})
@ConditionalOnBean(AegisStore.class)
@ConditionalOnProperty(prefix = "aegisflow", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AegisFlowWebAutoConfiguration implements WebMvcConfigurer {
    private final ObjectProvider<AegisWebProtectionInterceptor> interceptorProvider;

    /**
     * Creates web auto-configuration with an optional protection interceptor.
     *
     * @param interceptorProvider provider for the conditionally created interceptor
     */
    public AegisFlowWebAutoConfiguration(ObjectProvider<AegisWebProtectionInterceptor> interceptorProvider) {
        this.interceptorProvider = interceptorProvider;
    }

    @Bean
    @ConditionalOnMissingBean
    AegisWebProtectionInterceptor aegisWebProtectionInterceptor(
            AegisStore store,
            AegisFlowProperties properties,
            io.github.aegisflow.spel.AegisSpelEvaluator spel,
            com.fasterxml.jackson.databind.ObjectMapper objectMapper,
            org.springframework.core.env.Environment environment,
            ObjectProvider<Clock> clockProvider) {
        return new AegisWebProtectionInterceptor(
                store, properties, spel, objectMapper, environment, clockProvider.getIfAvailable(Clock::systemUTC));
    }

    @Bean
    @ConditionalOnMissingBean(name = "aegisRequestCachingFilter")
    AegisRequestCachingFilter aegisRequestCachingFilter(AegisFlowProperties properties, AegisStore store) {
        return new AegisRequestCachingFilter(properties, store);
    }

    @Bean
    @ConditionalOnBean(AegisRequestCachingFilter.class)
    @ConditionalOnMissingBean(name = "aegisRequestCachingFilterRegistration")
    org.springframework.boot.web.servlet.FilterRegistrationBean<AegisRequestCachingFilter>
            aegisRequestCachingFilterRegistration(
                    AegisRequestCachingFilter filter, AegisFlowProperties properties) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setName("aegisRequestCachingFilter");
        registration.setOrder(properties.getWeb().getFilterOrder());
        return registration;
    }

    /** Adds the AegisFlow protection interceptor when its required beans are available. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        AegisWebProtectionInterceptor interceptor = interceptorProvider.getIfAvailable();
        if (interceptor != null) {
            registry.addInterceptor(interceptor);
        }
    }
}
