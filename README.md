# AegisFlow (`aegisflow-spring-boot-starter`)

[![Java 17+](https://shields.io)](https://openjdk.org)
[![Spring Boot 3](https://shields.io)](https://spring.io)
[![License](https://shields.io)](LICENSE)

> **End-to-end API security, traffic resilience, PII governance, and execution flow control for Spring Boot 3.**

**AegisFlow** eliminates repetitive backend boilerplate by unifying HTTP edge protection and service-layer resilience into a single, zero-config Spring Boot starter. Start locally with zero external dependencies (In-Memory/Caffeine) and scale horizontally to **Redis** or **JDBC** with a single property change.

---

## Core Capabilities

* **Edge & Traffic Shield:** `@Idempotent`, `@RateLimit`, `@VerifyHmac`, `@PreventReplay`, `@Sanitize`, `@DeprecateEndpoint`, and `@IpFilter`
* **Data Privacy & Governance:** `@Mask` (unified across Jackson JSON responses, logs, and audits) and `@AuditDiff`
* **Resilient Execution & Flow:** `@RetryResult` (SpEL return-value retries), `@SingleFlight` (request coalescing), `@Fallback`, `@Timeout`, `@MaxConcurrency`, `@SwallowException`, and `@DistributedLock`
* **Observability:** `@LogExecution` with automatic PII redaction and Micrometer metrics

---

## Project Status

🚧 **Active Development (`v1.0.0-SNAPSHOT`)** — Core architecture and Milestone 1 implementation in progress.

---

## Author & Links

* **Author:** Prithwiraj Bose — [sribasu.com](https://sribasu.com)
* **Topics:** `spring-boot` · `spring-boot-starter` · `java` · `resilience` · `idempotency` · `rate-limiting` · `data-masking` · `aop` · `redis` · `maven-central`

---

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
