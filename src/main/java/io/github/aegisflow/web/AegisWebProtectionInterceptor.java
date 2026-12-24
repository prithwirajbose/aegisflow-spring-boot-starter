package io.github.aegisflow.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.aegisflow.annotation.web.DeprecateEndpoint;
import io.github.aegisflow.annotation.web.Idempotent;
import io.github.aegisflow.annotation.web.IpFilter;
import io.github.aegisflow.annotation.web.PreventReplay;
import io.github.aegisflow.annotation.web.RateLimit;
import io.github.aegisflow.annotation.web.VerifyHmac;
import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import io.github.aegisflow.exception.ConcurrentRequestException;
import io.github.aegisflow.exception.IdempotencyPayloadMismatchException;
import io.github.aegisflow.exception.InvalidSignatureException;
import io.github.aegisflow.exception.IpBlockedException;
import io.github.aegisflow.exception.MissingIdempotencyKeyException;
import io.github.aegisflow.exception.RateLimitExceededException;
import io.github.aegisflow.exception.ReplayAttackException;
import io.github.aegisflow.spel.AegisSpelEvaluator;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.StoreException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.env.Environment;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingResponseWrapper;

/** Enforces endpoint-level signing, replay, idempotency, rate-limit, IP, and deprecation policies. */
public final class AegisWebProtectionInterceptor implements HandlerInterceptor {
    private static final Logger LOGGER = LoggerFactory.getLogger(AegisWebProtectionInterceptor.class);
    private static final String IDEMPOTENCY_STATE_ATTRIBUTE =
            AegisWebProtectionInterceptor.class.getName() + ".state";
    private static final List<String> UNSAFE_REPLAY_HEADERS = List.of(
            "connection", "transfer-encoding", "keep-alive", "upgrade", "content-length", "set-cookie");

    private final AegisStore store;
    private final AegisFlowProperties properties;
    private final AegisSpelEvaluator spel;
    private final ObjectMapper objectMapper;
    private final Environment environment;
    private final Clock clock;

    /**
     * Creates the MVC interceptor with its store, configuration, expression engine, and request context.
     *
     * @param store shared state for idempotency, replay prevention, and rate limiting
     * @param properties AegisFlow settings
     * @param spel evaluator for annotation key expressions
     * @param objectMapper serializer used for idempotent response caching
     * @param environment source of HMAC secret properties
     * @param clock clock used for timestamp validation and expiry calculations
     */
    public AegisWebProtectionInterceptor(
            AegisStore store,
            AegisFlowProperties properties,
            AegisSpelEvaluator spel,
            ObjectMapper objectMapper,
            Environment environment,
            Clock clock) {
        this.store = store;
        this.properties = properties;
        this.spel = spel;
        this.objectMapper = objectMapper;
        this.environment = environment;
        this.clock = clock;
    }
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        Map<String, Object> variables = webVariables(request);
        VerifyHmac hmac = annotation(handlerMethod, VerifyHmac.class);
        if (hmac != null) {
            verifyHmac(hmac, request);
        }
        PreventReplay preventReplay = annotation(handlerMethod, PreventReplay.class);
        if (preventReplay != null) {
            preventReplay(preventReplay, request);
        }
        IpFilter ipFilter = annotation(handlerMethod, IpFilter.class);
        if (ipFilter != null) {
            filterIp(ipFilter, clientIp(request));
        }
        RateLimit rateLimit = annotation(handlerMethod, RateLimit.class);
        if (rateLimit != null) {
            applyRateLimit(rateLimit, handlerMethod, request, response, variables);
        }
        DeprecateEndpoint deprecation = annotation(handlerMethod, DeprecateEndpoint.class);
        if (deprecation != null) {
            deprecate(deprecation, response);
        }
        Idempotent idempotent = annotation(handlerMethod, Idempotent.class);
        return idempotent == null || applyIdempotency(idempotent, handlerMethod, request, response, variables);
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
        Object stateValue = request.getAttribute(IDEMPOTENCY_STATE_ATTRIBUTE);
        if (!(stateValue instanceof IdempotencyState state)) {
            return;
        }
        try {
            if (exception != null || response.getStatus() >= 500) {
                store.delete(state.storeKey());
                return;
            }
            Object wrapperValue = request.getAttribute(AegisRequestCachingFilter.RESPONSE_WRAPPER_ATTRIBUTE);
            if (!(wrapperValue instanceof ContentCachingResponseWrapper cachedResponse)) {
                store.delete(state.storeKey());
                return;
            }
            byte[] body = cachedResponse.getContentAsByteArray();
            Map<String, List<String>> headers = safeHeaders(cachedResponse);
            String bodyHash = sha256(body);
            CachedResponse entry = new CachedResponse(
                    cachedResponse.getStatus(), headers, state.bodyHash(), bodyHash,
                    Base64.getEncoder().encodeToString(body));
            store.put(state.storeKey(), objectMapper.writeValueAsString(entry),
                    Duration.ofSeconds(state.ttlSeconds()));
        } catch (StoreException | JsonProcessingException failure) {
            LOGGER.error("idempotency response could not be cached key={}", state.storeKey(), failure);
            try {
                store.delete(state.storeKey());
            } catch (StoreException cleanupFailure) {
                LOGGER.error("idempotency marker cleanup failed key={}", state.storeKey(), cleanupFailure);
            }
        } finally {
            request.setAttribute(AegisRequestCachingFilter.IDEMPOTENCY_COMPLETED_ATTRIBUTE, true);
        }
    }

    private boolean applyIdempotency(
            Idempotent annotation,
            HandlerMethod method,
            HttpServletRequest request,
            HttpServletResponse response,
            Map<String, Object> variables) throws IOException {
        Object expressionKey = annotation.keyExpression().isBlank()
                ? null
                : spel.evaluate(annotation.keyExpression(), method.getMethod(),
                        methodArguments(method, request), variables);
        String id = annotation.keyExpression().isBlank()
                ? request.getHeader(annotation.headerName())
                : expressionKey == null ? null : expressionKey.toString();
        if (id == null || id.isBlank()) {
            if (annotation.required()) {
                throw new MissingIdempotencyKeyException("Missing idempotency key");
            }
            return true;
        }
        if (annotation.ttlSeconds() <= 0) {
            throw new IllegalArgumentException("@Idempotent ttlSeconds must be greater than zero");
        }
        String bodyHash = annotation.includeBodyHash() ? sha256(body(request)) : "";
        String key = "idemp:"
                + request.getMethod() + ":" + request.getRequestURI() + ":" + id;
        try {
            if (store.putIfAbsent(key, "IN_PROGRESS", Duration.ofSeconds(30))) {
                request.setAttribute(AegisRequestCachingFilter.IDEMPOTENCY_LOCK_ATTRIBUTE, key);
                request.setAttribute(IDEMPOTENCY_STATE_ATTRIBUTE,
                        new IdempotencyState(key, bodyHash, annotation.ttlSeconds()));
                return true;
            }
            String existing = store.get(key).orElse(null);
            if (existing == null) {
                if (store.putIfAbsent(key, "IN_PROGRESS", Duration.ofSeconds(30))) {
                    request.setAttribute(AegisRequestCachingFilter.IDEMPOTENCY_LOCK_ATTRIBUTE, key);
                    request.setAttribute(IDEMPOTENCY_STATE_ATTRIBUTE,
                            new IdempotencyState(key, bodyHash, annotation.ttlSeconds()));
                    return true;
                }
                existing = store.get(key).orElse("IN_PROGRESS");
            }
            if ("IN_PROGRESS".equals(existing)) {
                throw new ConcurrentRequestException("A request with this idempotency key is in progress");
            }
            CachedResponse cached = objectMapper.readValue(existing, CachedResponse.class);
            if (!cached.requestBodyHash().equals(bodyHash)) {
                throw new IdempotencyPayloadMismatchException("Idempotency key was already used with a different payload");
            }
            replay(cached, response);
            request.setAttribute(AegisRequestCachingFilter.IDEMPOTENCY_COMPLETED_ATTRIBUTE, true);
            return false;
        } catch (StoreException failure) {
            if (properties.getStore().isFailOpen()) {
                LOGGER.warn("idempotency store unavailable; proceeding without idempotency");
                return true;
            }
            throw failure;
        }
    }

    private static Object[] methodArguments(HandlerMethod method, HttpServletRequest request) {
        Object[] arguments = new Object[method.getMethod().getParameterCount()];
        String[] names = new DefaultParameterNameDiscoverer().getParameterNames(method.getMethod());
        if (names == null) {
            return arguments;
        }
        Object pathVariables = request.getAttribute(
                org.springframework.web.servlet.HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        Map<?, ?> paths = pathVariables instanceof Map<?, ?> map ? map : Map.of();
        for (int i = 0; i < names.length; i++) {
            Object value = paths.get(names[i]);
            if (value == null) {
                value = request.getParameter(names[i]);
            }
            arguments[i] = value;
        }
        return arguments;
    }

    private void replay(CachedResponse cached, HttpServletResponse response) throws IOException {
        response.setStatus(cached.status());
        cached.headers().forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));
        response.getOutputStream().write(Base64.getDecoder().decode(cached.bodyBase64()));
    }

    private void verifyHmac(VerifyHmac annotation, HttpServletRequest request) {
        String header = request.getHeader(annotation.headerName());
        if (header == null || header.isBlank()) {
            throw new InvalidSignatureException("Missing request signature");
        }
        String secret = environment.resolveRequiredPlaceholders(annotation.secretProperty());
        String signature = header.startsWith(annotation.prefix())
                ? header.substring(annotation.prefix().length())
                : header;
        byte[] body = body(request);
        try {
            Mac mac = Mac.getInstance(annotation.algorithm());
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), annotation.algorithm()));
            byte[] expected = mac.doFinal(body);
            byte[] supplied;
            try {
                supplied = HexFormat.of().parseHex(signature);
            } catch (IllegalArgumentException notHex) {
                try {
                    supplied = Base64.getDecoder().decode(signature);
                } catch (IllegalArgumentException notBase64) {
                    throw new InvalidSignatureException("Malformed request signature");
                }
            }
            if (!MessageDigest.isEqual(expected, supplied)) {
                throw new InvalidSignatureException("Invalid request signature");
            }
        } catch (GeneralSecurityException ex) {
            throw new InvalidSignatureException("Cannot verify request signature: " + ex.getMessage());
        }
    }

    private void preventReplay(PreventReplay annotation, HttpServletRequest request) {
        String rawTimestamp = request.getHeader(annotation.headerName());
        if (rawTimestamp == null || rawTimestamp.isBlank() || annotation.maxDriftSeconds() <= 0) {
            throw new ReplayAttackException("Missing or invalid request timestamp");
        }
        Instant timestamp;
        try {
            timestamp = switch (annotation.format()) {
                case EPOCH_SECONDS -> Instant.ofEpochSecond(Long.parseLong(rawTimestamp));
                case EPOCH_MILLIS -> Instant.ofEpochMilli(Long.parseLong(rawTimestamp));
                case ISO_8601 -> Instant.parse(rawTimestamp);
            };
        } catch (RuntimeException ex) {
            throw new ReplayAttackException("Invalid request timestamp");
        }
        long drift = Math.abs(Duration.between(timestamp, clock.instant()).getSeconds());
        if (drift > annotation.maxDriftSeconds()) {
            throw new ReplayAttackException("Request timestamp is outside the permitted window");
        }
        String nonce = request.getHeader(annotation.nonceHeaderName());
        if ((nonce == null || nonce.isBlank()) && annotation.requireNonce()) {
            throw new ReplayAttackException("Missing request nonce");
        }
        if (nonce != null && !nonce.isBlank()) {
            try {
                if (!store.putIfAbsent("nonce:" + nonce,
                        "1", Duration.ofSeconds(Math.multiplyExact(annotation.maxDriftSeconds(), 2)))) {
                    throw new ReplayAttackException("Request nonce has already been used");
                }
            } catch (StoreException failure) {
                throw failure;
            }
        }
    }

    private void filterIp(IpFilter annotation, String clientIp) {
        for (String deny : annotation.deny()) {
            if (new CidrMatcher(deny).matches(clientIp)) {
                throw new IpBlockedException("Client IP is denied");
            }
        }
        if (annotation.allow().length > 0) {
            for (String allow : annotation.allow()) {
                if (new CidrMatcher(allow).matches(clientIp)) {
                    return;
                }
            }
            throw new IpBlockedException("Client IP is not allowed");
        }
    }

    private void applyRateLimit(
            RateLimit limit,
            HandlerMethod method,
            HttpServletRequest request,
            HttpServletResponse response,
            Map<String, Object> variables) {
        if (limit.requests() <= 0 || limit.perSeconds() <= 0) {
            throw new IllegalArgumentException("Invalid @RateLimit configuration");
        }
        Object keyValue = limit.keyExpression().isBlank()
                ? clientIp(request)
                : spel.evaluate(limit.keyExpression(), method.getMethod(), methodArguments(method, request), variables);
        if (keyValue == null || keyValue.toString().isBlank()) {
            throw new IllegalArgumentException("@RateLimit key expression resolved to an empty key");
        }
        String key = "rate:" + keyValue + ":"
                + method.getMethod().toGenericString();
        long count;
        try {
            count = limit.strategy() == RateLimit.Strategy.FIXED_WINDOW
                    ? store.incrementAndGet(key, Duration.ofSeconds(limit.perSeconds()))
                    : consumeToken(limit, key);
        } catch (StoreException failure) {
            if (!properties.getStore().isFailOpen()) {
                throw failure;
            }
            LOGGER.warn("rate-limit store unavailable; proceeding without rate limit");
            response.setHeader("X-RateLimit-Limit", Integer.toString(limit.requests()));
            response.setHeader("X-RateLimit-Remaining", Integer.toString(limit.requests()));
            return;
        }
        long remaining = Math.max(0, limit.requests() - count);
        response.setHeader("X-RateLimit-Limit", Integer.toString(limit.requests()));
        response.setHeader("X-RateLimit-Remaining", Long.toString(remaining));
        if (count > limit.requests()) {
            response.setHeader("Retry-After", Long.toString(limit.perSeconds()));
            throw new RateLimitExceededException(limit.perSeconds());
        }
    }

    private long consumeToken(RateLimit limit, String key) {
        String lockKey = key + ":lock";
        String owner = UUID.randomUUID().toString();
        boolean locked = false;
        try {
            for (int attempt = 0; attempt < 20 && !locked; attempt++) {
                locked = store.tryAcquireLock(lockKey, owner, Duration.ofSeconds(1));
                if (!locked) {
                    TimeUnit.MILLISECONDS.sleep(5);
                }
            }
            if (!locked) {
                throw new StoreException("Could not acquire token-bucket update lock");
            }
            long now = clock.millis();
            String state = store.get(key).orElse(null);
            double tokens = limit.requests();
            long updatedAt = now;
            if (state != null) {
                String[] parts = state.split("\\|", -1);
                if (parts.length != 2) {
                    throw new StoreException("Invalid token-bucket state");
                }
                tokens = Double.parseDouble(parts[0]);
                updatedAt = Long.parseLong(parts[1]);
            }
            double refill = Math.max(0, now - updatedAt) * (double) limit.requests()
                    / TimeUnit.SECONDS.toMillis(limit.perSeconds());
            tokens = Math.min(limit.requests(), tokens + refill);
            if (tokens >= 1) {
                tokens -= 1;
            }
            store.put(key, tokens + "|" + now, Duration.ofSeconds(Math.multiplyExact(limit.perSeconds(), 2)));
            return tokens >= 0 ? limit.requests() - (long) Math.floor(tokens) : limit.requests() + 1L;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new StoreException("Interrupted while updating token bucket", interrupted);
        } finally {
            if (locked) {
                store.releaseLock(lockKey, owner);
            }
        }
    }

    private void deprecate(DeprecateEndpoint annotation, HttpServletResponse response) {
        String value = "true";
        if (!annotation.since().isBlank()) {
            try {
                value = "@" + Instant.parse(annotation.since()).getEpochSecond();
            } catch (DateTimeParseException ignored) {
                try {
                    value = "@" + Long.parseLong(annotation.since());
                } catch (NumberFormatException ignoredNumber) {
                    value = "true";
                }
            }
        }
        response.setHeader("Deprecation", value);
        if (!annotation.sunsetDate().isBlank()) {
            try {
                Instant sunset = Instant.parse(annotation.sunsetDate());
                response.setHeader("Sunset", DateTimeFormatter.RFC_1123_DATE_TIME.format(sunset.atZone(ZoneOffset.UTC)));
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("sunsetDate must be an ISO-8601 instant", ex);
            }
        }
        String successor = !annotation.link().isBlank() ? annotation.link() : annotation.replacement();
        if (!successor.isBlank()) {
            response.addHeader(HttpHeaders.LINK, "<" + successor + ">; rel=\"successor-version\"");
        }
        LOGGER.warn("deprecated_endpoint since={} sunset={} replacement={}",
                annotation.since(), annotation.sunsetDate(), successor);
    }

    private byte[] body(HttpServletRequest request) {
        if (request instanceof CachedBodyHttpServletRequest cached) {
            return cached.getCachedBody();
        }
        if (request.getContentLengthLong() > 0) {
            throw new InvalidSignatureException("Request body exceeds the configured cache size");
        }
        return new byte[0];
    }

    private String clientIp(HttpServletRequest request) {
        if (properties.getWeb().isTrustForwardedHeaders()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",", 2)[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    private Map<String, Object> webVariables(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            headers.put(name, request.getHeader(name));
        }
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("headers", headers);
        variables.put("clientIp", clientIp(request));
        variables.put("method", request.getMethod());
        variables.put("path", request.getRequestURI());
        return variables;
    }

    private static String sha256(byte[] body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static Map<String, List<String>> safeHeaders(HttpServletResponse response) {
        Map<String, List<String>> safe = new LinkedHashMap<>();
        for (String name : response.getHeaderNames()) {
            if (UNSAFE_REPLAY_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                continue;
            }
            safe.put(name, new ArrayList<>(response.getHeaders(name)));
        }
        return safe;
    }

    private static <A extends java.lang.annotation.Annotation> A annotation(HandlerMethod method, Class<A> type) {
        A annotation = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), type);
        return annotation != null ? annotation : AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), type);
    }

    /** Per-request data needed to validate and complete an idempotency operation. */
    private record IdempotencyState(String storeKey, String bodyHash, long ttlSeconds) {
    }

    /** Serialized response data retained for idempotent request replay. */
    private record CachedResponse(
            int status,
            Map<String, List<String>> headers,
            String requestBodyHash,
            String bodyHash,
            String bodyBase64) {
    }
}
