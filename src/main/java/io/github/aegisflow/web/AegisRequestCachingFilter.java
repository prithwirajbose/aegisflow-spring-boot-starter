package io.github.aegisflow.web;

import io.github.aegisflow.autoconfigure.AegisFlowProperties;
import io.github.aegisflow.store.AegisStore;
import io.github.aegisflow.store.StoreException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/** Caches eligible request bodies and response bytes for web protections such as idempotency replay. */
public final class AegisRequestCachingFilter extends OncePerRequestFilter {
    /** Request attribute containing the response wrapper used for replay capture. */
    public static final String RESPONSE_WRAPPER_ATTRIBUTE =
            AegisRequestCachingFilter.class.getName() + ".response";
    /** Request attribute containing the active idempotency lock key. */
    public static final String IDEMPOTENCY_LOCK_ATTRIBUTE =
            AegisRequestCachingFilter.class.getName() + ".idempotencyLock";
    /** Request attribute indicating that the idempotency result was committed. */
    public static final String IDEMPOTENCY_COMPLETED_ATTRIBUTE =
            AegisRequestCachingFilter.class.getName() + ".idempotencyCompleted";

    private static final Logger LOGGER = LoggerFactory.getLogger(AegisRequestCachingFilter.class);

    private final long maxBodySize;
    private final AegisStore store;

    /**
     * Creates the filter using the configured request-body limit and state store.
     *
     * @param properties web settings containing the maximum cached body size
     * @param store store used to clean up incomplete idempotency markers
     */
    public AegisRequestCachingFilter(AegisFlowProperties properties, AegisStore store) {
        this.maxBodySize = properties.getWeb().getMaxCachedBodySize();
        this.store = store;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        HttpServletRequest wrappedRequest = cacheable(request)
                ? new CachedBodyHttpServletRequest(request, request.getInputStream().readNBytes(
                        Math.toIntExact(request.getContentLengthLong())))
                : request;
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        wrappedRequest.setAttribute(RESPONSE_WRAPPER_ATTRIBUTE, wrappedResponse);
        try {
            filterChain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            Object lockKey = wrappedRequest.getAttribute(IDEMPOTENCY_LOCK_ATTRIBUTE);
            Object completed = wrappedRequest.getAttribute(IDEMPOTENCY_COMPLETED_ATTRIBUTE);
            if (lockKey instanceof String key && !Boolean.TRUE.equals(completed)) {
                try {
                    store.delete(key);
                } catch (StoreException failure) {
                    LOGGER.error("idempotency marker cleanup failed key={}", key, failure);
                }
            }
            wrappedResponse.copyBodyToResponse();
        }
    }

    private boolean cacheable(HttpServletRequest request) {
        String method = request.getMethod().toUpperCase(Locale.ROOT);
        if (!("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method))) {
            return false;
        }
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
            return false;
        }
        long length = request.getContentLengthLong();
        return length > 0 && length <= maxBodySize && length <= Integer.MAX_VALUE;
    }
}
