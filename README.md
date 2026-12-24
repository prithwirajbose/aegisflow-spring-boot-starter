# AegisFlow Spring Boot Starter

AegisFlow adds declarative HTTP protection, execution resilience, PII masking, and audit diffs to Spring Boot 3 applications. It targets Java 17 and Spring Boot 3.2 or newer.

## Install

Maven:

```xml
<dependency>
    <groupId>io.github.prithwirajbose</groupId>
    <artifactId>aegisflow-spring-boot-starter</artifactId>
    <version>0.1.0</version>
</dependency>
```

Gradle:

```groovy
implementation 'io.github.prithwirajbose:aegisflow-spring-boot-starter:0.1.0'
```

## Quick start

The starter configures a bounded in-memory store by default. Add an annotation to an existing Spring bean:

```java
@Service
class OrderService {
    @SingleFlight
    public Order findOrder(String orderId) {
        // Load the order
    }
}
```

For web endpoints, idempotency, rate limits, HMAC verification, replay detection, IP filtering, and endpoint deprecation are available when Spring MVC is on the classpath:

```java
@PostMapping("/orders")
@Idempotent
@VerifyHmac(secretProperty = "${aegisflow.hmac.secret}")
Order createOrder(@RequestBody CreateOrder request) {
    // Create the order
}
```

## Features

* **HTTP controls:** `@Idempotent`, `@RateLimit` (fixed window and token bucket), `@VerifyHmac`, `@PreventReplay`, `@Sanitize`, `@DeprecateEndpoint`, and CIDR-aware `@IpFilter`.
* **Privacy and audit:** `@Mask` includes full/last-four credit-card and bank-account strategies plus country-specific identifier families for 100 countries (`US_SSN`, `IN_AADHAAR`, `GB_PASSPORT`, `AU_TFN`, `NZ_IRD`, `CL_RUN`, and more); `@LogIgnore`, `@AuditIgnore`, and `AuditDiffEngine` support records, POJOs, maps, lists, and cyclic object graphs.
* **Execution resilience:** `@RetryResult`, `@SingleFlight`, `@Fallback`, `@Timeout`, `@MaxConcurrency`, `@SwallowException`, and `@DistributedLock`.
* **Observability:** `@LogExecution` masks object fields before logging and records `aegisflow.execution` timers when Micrometer is available.
* **Storage:** Caffeine-backed memory storage by default, with Redis and JDBC adapters when their corresponding Spring integrations are present.

## Configuration

```yaml
aegisflow:
  enabled: true
  store:
    type: memory # memory, redis, or jdbc
    key-prefix: "aegis:"
    fail-open: false
    memory:
      max-entries: 100000
    jdbc:
      table-name: aegis_store
      auto-create-table: true
      cleanup-interval: 5m
  masking:
    default-char: "*"
  web:
    filter-order: -2147483638
    default-exception-handler: true
    trust-forwarded-headers: false
    max-cached-body-size: 1048576
```

For Redis, include Spring Boot's data Redis starter and configure its connection as usual. For JDBC, include `spring-jdbc`, configure a `DataSource` and `PlatformTransactionManager`, and set `aegisflow.store.type=jdbc`. The JDBC table name accepts only ASCII letters, digits, and underscores.

Request body caching is limited to `POST`, `PUT`, and `PATCH` requests with a known positive `Content-Length` no larger than `max-cached-body-size`. Multipart requests and requests without a known bounded length are not buffered; HMAC verification fails closed if a non-empty body could not be cached.

`trust-forwarded-headers` is disabled by default. Enable it only when the application is behind a trusted proxy that sanitizes the forwarded header.

Store-backed controls fail closed by default. Set `aegisflow.store.fail-open=true` only when accepting duplicate execution or missing limits during a store outage is an explicit application decision. HMAC verification, replay checks, and IP rules remain fail closed.

## Build and tests

Run unit tests and the normal build:

```shell
mvn -B verify
```

Container-backed Redis and PostgreSQL integration tests run through Maven Failsafe during `verify`. They are skipped when Docker is unavailable.

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
