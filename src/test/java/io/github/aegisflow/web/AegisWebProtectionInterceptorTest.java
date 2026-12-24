package io.github.aegisflow.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import io.github.aegisflow.exception.RateLimitExceededException;
import io.github.aegisflow.exception.ReplayAttackException;
import io.github.aegisflow.spel.AegisSpelEvaluator;
import io.github.aegisflow.store.memory.InMemoryAegisStore;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.util.ContentCachingResponseWrapper;

class AegisWebProtectionInterceptorTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private AegisFlowProperties properties;
    private InMemoryAegisStore store;
    private AegisWebProtectionInterceptor interceptor;
    private final Controller controller = new Controller();

    @BeforeEach
    void setUp() {
        properties = new AegisFlowProperties();
        store = new InMemoryAegisStore(100, new MutableClock(NOW));
        MockEnvironment environment = new MockEnvironment().withProperty("client.secret", "secret-value");
        interceptor = new AegisWebProtectionInterceptor(
                store, properties, new AegisSpelEvaluator(), new ObjectMapper(), environment, new MutableClock(NOW));
    }

    @Test
    void idempotencyReplaysExactStatusBodyAndHeadersAndRejectsPayloadReuse() throws Exception {
        HandlerMethod method = method("idempotent");
        CachedBodyHttpServletRequest first = cached(
                request("POST", "/orders", "Idempotency-Key", "order-7", "payload"), "payload");
        ContentCachingResponseWrapper firstResponse = response(first);
        assertThat(interceptor.preHandle(first, firstResponse, method)).isTrue();
        firstResponse.setStatus(201);
        firstResponse.setHeader("Location", "/orders/7");
        firstResponse.getOutputStream().write("created".getBytes(StandardCharsets.UTF_8));
        interceptor.afterCompletion(first, firstResponse, method, null);

        CachedBodyHttpServletRequest replay = cached(
                request("POST", "/orders", "Idempotency-Key", "order-7", "payload"), "payload");
        ContentCachingResponseWrapper replayResponse = response(replay);
        assertThat(interceptor.preHandle(replay, replayResponse, method)).isFalse();
        assertThat(replayResponse.getStatus()).isEqualTo(201);
        assertThat(replayResponse.getHeader("Location")).isEqualTo("/orders/7");
        assertThat(new String(replayResponse.getContentAsByteArray(), StandardCharsets.UTF_8)).isEqualTo("created");

        CachedBodyHttpServletRequest mismatch = cached(
                request("POST", "/orders", "Idempotency-Key", "order-7", "different"), "different");
        assertThatThrownBy(() -> interceptor.preHandle(mismatch, response(mismatch), method))
                .isInstanceOf(IdempotencyPayloadMismatchException.class);
    }

    @Test
    void concurrentIdempotencyRequestsReturnConflict() throws Exception {
        HandlerMethod method = method("idempotent");
        CachedBodyHttpServletRequest first = cached(
                request("POST", "/orders", "Idempotency-Key", "same", "payload"), "payload");
        assertThat(interceptor.preHandle(first, response(first), method)).isTrue();

        CachedBodyHttpServletRequest second = cached(
                request("POST", "/orders", "Idempotency-Key", "same", "payload"), "payload");
        assertThatThrownBy(() -> interceptor.preHandle(second, response(second), method))
                .isInstanceOf(ConcurrentRequestException.class);
    }

    @Test
    void verifiesHmacOverCachedBytesAndRejectsMismatches() throws Exception {
        HandlerMethod method = method("signed");
        String signature = hmac("secret-value", "payload");
        CachedBodyHttpServletRequest valid = cached(
                request("POST", "/signed", "X-Signature", "sha256=" + signature, "payload"), "payload");
        assertThat(interceptor.preHandle(valid, response(valid), method)).isTrue();

        CachedBodyHttpServletRequest invalid = cached(
                request("POST", "/signed", "X-Signature", "sha256=deadbeef", "payload"), "payload");
        assertThatThrownBy(() -> interceptor.preHandle(invalid, response(invalid), method))
                .isInstanceOf(InvalidSignatureException.class);
    }

    @Test
    void preventsDuplicateNonceAndBlocksDeniedIps() throws Exception {
        HandlerMethod replayMethod = method("replayProtected");
        MockHttpServletRequest first = request("POST", "/replay", "X-Timestamp",
                Long.toString(NOW.getEpochSecond()), "");
        first.addHeader("X-Nonce", "nonce-1");
        assertThat(interceptor.preHandle(first, response(first), replayMethod)).isTrue();
        MockHttpServletRequest duplicate = request("POST", "/replay", "X-Timestamp",
                Long.toString(NOW.getEpochSecond()), "");
        duplicate.addHeader("X-Nonce", "nonce-1");
        assertThatThrownBy(() -> interceptor.preHandle(duplicate, response(duplicate), replayMethod))
                .isInstanceOf(ReplayAttackException.class);

        MockHttpServletRequest denied = request("GET", "/blocked", null, null, "");
        denied.setRemoteAddr("10.2.3.4");
        assertThatThrownBy(() -> interceptor.preHandle(denied, response(denied), method("blocked")))
                .isInstanceOf(IpBlockedException.class);
    }

    @Test
    void rateLimitsRequestsAndAddsRequiredHeaders() throws Exception {
        HandlerMethod method = method("limited");
        MockHttpServletRequest first = request("GET", "/limited", null, null, "");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(first, firstResponse, method)).isTrue();
        assertThat(firstResponse.getHeader("X-RateLimit-Limit")).isEqualTo("1");
        assertThat(firstResponse.getHeader("X-RateLimit-Remaining")).isEqualTo("0");

        MockHttpServletRequest second = request("GET", "/limited", null, null, "");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        assertThatThrownBy(() -> interceptor.preHandle(second, secondResponse, method))
                .isInstanceOf(RateLimitExceededException.class);
        assertThat(secondResponse.getHeader("Retry-After")).isEqualTo("30");
    }

    @Test
    void setsDeprecationHeaders() throws Exception {
        MockHttpServletRequest request = request("GET", "/old", null, null, "");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, method("deprecated"))).isTrue();
        assertThat(response.getHeader("Deprecation")).isEqualTo("@1767225600");
        assertThat(response.getHeader("Sunset")).isNotBlank();
        assertThat(response.getHeader("Link")).contains("rel=\"successor-version\"");
    }

    private HandlerMethod method(String name) throws NoSuchMethodException {
        return new HandlerMethod(controller, Controller.class.getDeclaredMethod(name));
    }

    private static MockHttpServletRequest request(
            String method, String path, String header, String value, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod(method);
        request.setRequestURI(path);
        request.setRemoteAddr("192.0.2.5");
        if (header != null) {
            request.addHeader(header, value);
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        request.setContent(bytes);
        request.setContentType("application/json");
        return request;
    }

    private static ContentCachingResponseWrapper response(jakarta.servlet.http.HttpServletRequest request) {
        ContentCachingResponseWrapper response =
                new ContentCachingResponseWrapper(new MockHttpServletResponse());
        request.setAttribute(AegisRequestCachingFilter.RESPONSE_WRAPPER_ATTRIBUTE, response);
        return response;
    }

    private static CachedBodyHttpServletRequest cached(MockHttpServletRequest request, String body) {
        return new CachedBodyHttpServletRequest(request, body.getBytes(StandardCharsets.UTF_8));
    }

    private static String hmac(String secret, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return java.util.HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    static class Controller {
        @Idempotent
        public void idempotent() {}

        @VerifyHmac(secretProperty = "${client.secret}")
        public void signed() {}

        @PreventReplay(requireNonce = true)
        public void replayProtected() {}

        @IpFilter(deny = "10.0.0.0/8")
        public void blocked() {}

        @RateLimit(requests = 1, perSeconds = 30)
        public void limited() {}

        @DeprecateEndpoint(since = "2026-01-01T00:00:00Z",
                sunsetDate = "2027-01-01T00:00:00Z", replacement = "/v2/orders")
        public void deprecated() {}
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> instant;
        private MutableClock(Instant initial) { instant = new AtomicReference<>(initial); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant.get(); }
    }
}
