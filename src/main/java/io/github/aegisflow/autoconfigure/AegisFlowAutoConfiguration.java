package io.github.aegisflow.autoconfigure;

import java.time.Clock;

import io.github.aegisflow.spel.AegisSpelEvaluator;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.memory.InMemoryAegisStore;
import io.github.aegisflow.audit.AuditDiffEngine;
import io.github.aegisflow.aspect.LogExecutionAspect;
import io.github.aegisflow.aspect.RetryResultAspect;
import io.github.aegisflow.aspect.SingleFlightAspect;
import io.github.aegisflow.aspect.FallbackAspect;
import io.github.aegisflow.aspect.TimeoutAspect;
import io.github.aegisflow.aspect.MaxConcurrencyAspect;
import io.github.aegisflow.aspect.SwallowExceptionAspect;
import io.github.aegisflow.aspect.DistributedLockAspect;
import io.github.aegisflow.masking.AegisMasker;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;

/** Registers AegisFlow core beans and the configured store adapter. */
@AutoConfiguration
@EnableConfigurationProperties(AegisFlowProperties.class)
@ConditionalOnProperty(prefix = "aegisflow", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AegisFlowAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    AegisSpelEvaluator aegisSpelEvaluator() {
        return new AegisSpelEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    AegisMasker aegisMasker(AegisFlowProperties properties) {
        return new AegisMasker(properties.getMasking().getDefaultChar());
    }

    @Bean
    @ConditionalOnMissingBean
    AuditDiffEngine auditDiffEngine(AegisMasker masker, AegisFlowProperties properties) {
        return new AuditDiffEngine(masker, properties.getMasking().getDefaultChar());
    }

    @Bean
    @ConditionalOnMissingBean
    RetryResultAspect retryResultAspect(AegisSpelEvaluator spel) {
        return new RetryResultAspect(spel);
    }

    @Bean
    @ConditionalOnMissingBean
    SingleFlightAspect singleFlightAspect(AegisSpelEvaluator spel) {
        return new SingleFlightAspect(spel);
    }

    @Bean
    @ConditionalOnMissingBean
    FallbackAspect fallbackAspect() {
        return new FallbackAspect();
    }

    @Bean
    @ConditionalOnMissingBean
    TimeoutAspect timeoutAspect() {
        return new TimeoutAspect();
    }

    @Bean
    @ConditionalOnMissingBean
    MaxConcurrencyAspect maxConcurrencyAspect() {
        return new MaxConcurrencyAspect();
    }

    @Bean
    @ConditionalOnMissingBean
    SwallowExceptionAspect swallowExceptionAspect(AegisSpelEvaluator spel) {
        return new SwallowExceptionAspect(spel);
    }

    @Bean
    @ConditionalOnBean(AegisStore.class)
    @ConditionalOnMissingBean
    DistributedLockAspect distributedLockAspect(
            AegisStore store, AegisSpelEvaluator spel, AegisFlowProperties properties) {
        return new DistributedLockAspect(store, spel, properties);
    }

    @Bean
    @ConditionalOnMissingBean(AegisStore.class)
    @ConditionalOnProperty(prefix = "aegisflow.store", name = "type", havingValue = "memory", matchIfMissing = true)
    InMemoryAegisStore inMemoryAegisStore(
            AegisFlowProperties properties, ObjectProvider<Clock> clockProvider) {
        return new InMemoryAegisStore(
                properties.getStore().getMemory().getMaxEntries(),
                clockProvider.getIfAvailable(Clock::systemUTC),
                properties.getStore().getKeyPrefix());
    }

    /** Registers Jackson integration when Jackson is present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.fasterxml.jackson.databind.ObjectMapper")
    static class JacksonMaskingConfiguration {
        @Bean
        @ConditionalOnMissingBean(name = "aegisFlowMaskingModule")
        com.fasterxml.jackson.databind.Module aegisFlowMaskingModule(
                AegisMasker masker,
                io.github.aegisflow.autoconfigure.AegisFlowProperties properties) {
            return new io.github.aegisflow.masking.AegisMaskingJacksonModule(masker, properties);
        }
    }

    /** Registers execution logging and metrics integration when Micrometer is present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
    static class MicrometerConfiguration {
        @Bean
        @ConditionalOnMissingBean
        LogExecutionAspect logExecutionAspect(
                AegisMasker masker,
                ObjectProvider<io.micrometer.core.instrument.MeterRegistry> meterRegistry) {
            return new LogExecutionAspect(masker, meterRegistry);
        }
    }

    /** Registers the Redis store adapter when Redis is selected and available. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.data.redis.core.StringRedisTemplate")
    @ConditionalOnBean(org.springframework.data.redis.core.StringRedisTemplate.class)
    @ConditionalOnProperty(prefix = "aegisflow.store", name = "type", havingValue = "redis")
    static class RedisStoreConfiguration {
        @Bean
        @ConditionalOnMissingBean(AegisStore.class)
        io.github.aegisflow.store.redis.RedisAegisStore redisAegisStore(
                org.springframework.data.redis.core.StringRedisTemplate redis,
                AegisFlowProperties properties) {
            return new io.github.aegisflow.store.redis.RedisAegisStore(redis, properties);
        }
    }

    /** Registers the JDBC store adapter when JDBC is selected and available. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.jdbc.core.JdbcTemplate")
    @ConditionalOnBean(org.springframework.jdbc.core.JdbcTemplate.class)
    @ConditionalOnProperty(prefix = "aegisflow.store", name = "type", havingValue = "jdbc")
    static class JdbcStoreConfiguration {
        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean(AegisStore.class)
        io.github.aegisflow.store.jdbc.JdbcAegisStore jdbcAegisStore(
                org.springframework.jdbc.core.JdbcTemplate jdbc,
                ObjectProvider<org.springframework.transaction.PlatformTransactionManager> transactions,
                AegisFlowProperties properties,
                ObjectProvider<Clock> clockProvider) {
            return new io.github.aegisflow.store.jdbc.JdbcAegisStore(
                    jdbc, transactions.getIfAvailable(), properties, clockProvider.getIfAvailable(Clock::systemUTC));
        }
    }

}
