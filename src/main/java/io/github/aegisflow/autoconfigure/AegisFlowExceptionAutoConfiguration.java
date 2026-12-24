package io.github.aegisflow.autoconfigure;

import io.github.aegisflow.exception.AegisExceptionHandler;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/** Registers the optional RFC 7807 handler for AegisFlow web exceptions. */
@AutoConfiguration(after = AegisFlowAutoConfiguration.class)
@ConditionalOnClass(name = {
        "org.springframework.web.bind.annotation.RestControllerAdvice",
        "org.springframework.http.ProblemDetail"
})
@ConditionalOnProperty(prefix = "aegisflow", name = {"enabled", "web.default-exception-handler"},
        havingValue = "true", matchIfMissing = true)
public class AegisFlowExceptionAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    AegisExceptionHandler aegisExceptionHandler(ObjectProvider<Clock> clockProvider) {
        return new AegisExceptionHandler(clockProvider.getIfAvailable(Clock::systemUTC));
    }
}
