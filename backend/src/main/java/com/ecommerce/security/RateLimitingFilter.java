package com.ecommerce.security;

import com.ecommerce.dto.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lightweight, memory-bounded in-process rate limiter tailored for single-instance
 * deployments (such as Render Free's 512 MB tier). Relies strictly on
 * {@link HttpServletRequest#getRemoteAddr()}, which embedded Tomcat populates safely from
 * trusted internal proxies when {@code server.forward-headers-strategy=native} is enabled.
 */
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final JsonMapper jsonMapper;
    private final Clock clock;
    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();

    public RateLimitingFilter(RateLimitProperties properties, JsonMapper jsonMapper) {
        this(properties, jsonMapper, Clock.systemUTC());
    }

    public RateLimitingFilter(RateLimitProperties properties, JsonMapper jsonMapper, Clock clock) {
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!properties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        RateRule rule = resolveRule(request);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = normalizeRemoteAddr(request.getRemoteAddr());
        String key = rule.bucketName() + ":" + clientIp;
        long nowSeconds = clock.instant().getEpochSecond();
        long windowSeconds = properties.getWindowSeconds();

        if (buckets.size() >= properties.getMaxBuckets()) {
            evictIfNeeded(nowSeconds, windowSeconds);
        }

        if (!buckets.containsKey(key) && buckets.size() >= properties.getMaxBuckets()) {
            writeRateLimitError(response, request, rule.retryMessage(), windowSeconds);
            return;
        }

        int[] attemptHolder = new int[1];
        WindowCounter counter = buckets.compute(key, (k, existing) -> {
            if (existing == null || nowSeconds - existing.windowStartEpochSeconds >= windowSeconds) {
                attemptHolder[0] = 1;
                return new WindowCounter(nowSeconds);
            }
            attemptHolder[0] = existing.count.incrementAndGet();
            return existing;
        });

        if (attemptHolder[0] > rule.maxRequests()) {
            long retryAfter = Math.max(1L, windowSeconds - (nowSeconds - counter.windowStartEpochSeconds));
            writeRateLimitError(response, request, rule.retryMessage(), retryAfter);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private RateRule resolveRule(HttpServletRequest request) {
        String method = request.getMethod();
        String path = extractPath(request);

        if (HttpMethod.OPTIONS.matches(method)) {
            return null;
        }

        if (HttpMethod.POST.matches(method)) {
            if ("/api/auth/login".equals(path)) {
                return new RateRule(
                        "auth-login",
                        properties.getLoginMaxRequests(),
                        "Too many login attempts. Please wait a moment and try again."
                );
            }
            if ("/api/auth/register".equals(path)) {
                return new RateRule(
                        "auth-register",
                        properties.getRegisterMaxRequests(),
                        "Too many registration attempts. Please wait a moment and try again."
                );
            }
            if ("/api/seller/register".equals(path)) {
                return new RateRule(
                        "seller-register",
                        properties.getRegisterMaxRequests(),
                        "Too many seller registration attempts. Please wait a moment and try again."
                );
            }
            if ("/api/seller/kyc".equals(path)) {
                return new RateRule(
                        "seller-kyc-upload",
                        properties.getKycUploadMaxRequests(),
                        "Too many KYC upload attempts. Please wait a moment and try again."
                );
            }
            if (isSellerProductImageUploadPath(path)) {
                return new RateRule(
                        "seller-product-image-upload",
                        properties.getProductImageUploadMaxRequests(),
                        "Too many product image upload attempts. Please wait a moment and try again."
                );
            }
            if ("/api/orders/lookup".equals(path)) {
                return new RateRule(
                        "order-lookup",
                        properties.getOrderLookupMaxRequests(),
                        "Too many order lookup requests. Please wait a moment and try again."
                );
            }
            if ("/api/orders".equals(path) || isClientPaymentWritePath(path)) {
                return new RateRule(
                        "checkout-payment",
                        properties.getCheckoutPaymentMaxRequests(),
                        "Too many checkout or payment requests. Please wait a moment and try again."
                );
            }
            if ("/api/admin/account/change-password".equals(path)) {
                return new RateRule(
                        "admin-password-change",
                        properties.getPasswordChangeMaxRequests(),
                        "Too many password change attempts. Please wait a moment and try again."
                );
            }
        }

        if (HttpMethod.PUT.matches(method) && isSellerProductImageReplacePath(path)) {
            return new RateRule(
                    "seller-product-image-upload",
                    properties.getProductImageUploadMaxRequests(),
                    "Too many product image upload attempts. Please wait a moment and try again."
            );
        }

        if (HttpMethod.GET.matches(method) && isGuestOrderGetPath(path) && !isAuthenticatedRequest()) {
            return new RateRule(
                    "order-lookup",
                    properties.getOrderLookupMaxRequests(),
                    "Too many order lookup requests. Please wait a moment and try again."
            );
        }

        return null;
    }

    private static boolean isSellerProductImageUploadPath(String path) {
        return path.startsWith("/api/seller/products/") && path.endsWith("/images");
    }

    private static boolean isSellerProductImageReplacePath(String path) {
        return path.startsWith("/api/seller/products/") && path.contains("/images/") && !path.endsWith("/order");
    }

    private static boolean isClientPaymentWritePath(String path) {
        if ("/api/payments/webhook".equals(path)) {
            return false;
        }
        return "/api/payments/create-order".equals(path)
                || "/api/payments/verify".equals(path)
                || "/api/payments/failure".equals(path)
                || (path.startsWith("/api/payments/orders/") && path.endsWith("/cancel"));
    }

    private static boolean isGuestOrderGetPath(String path) {
        if (!path.startsWith("/api/orders/")) {
            return false;
        }
        String suffix = path.substring("/api/orders/".length());
        return !suffix.isEmpty() && !suffix.contains("/") && !"my-orders".equals(suffix);
    }

    private static boolean isAuthenticatedRequest() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    private static String extractPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath != null && !servletPath.isEmpty()) {
            return servletPath;
        }
        String uri = request.getRequestURI();
        return uri == null ? "" : uri;
    }

    private static String normalizeRemoteAddr(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "unknown";
        }
        return remoteAddr.trim();
    }

    private void evictIfNeeded(long nowSeconds, long windowSeconds) {
        buckets.entrySet().removeIf(entry -> nowSeconds - entry.getValue().windowStartEpochSeconds >= windowSeconds);
        int overflow = buckets.size() - properties.getMaxBuckets() + 1;
        if (overflow > 0) {
            Iterator<Map.Entry<String, WindowCounter>> iterator = buckets.entrySet().iterator();
            while (iterator.hasNext() && overflow > 0) {
                iterator.next();
                iterator.remove();
                overflow--;
            }
        }
    }

    private void writeRateLimitError(
            HttpServletResponse response,
            HttpServletRequest request,
            String message,
            long retryAfterSeconds
    ) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiErrorResponse error = new ApiErrorResponse(
                clock.instant(),
                HttpStatus.TOO_MANY_REQUESTS.value(),
                HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                message,
                request.getRequestURI()
        );
        jsonMapper.writeValue(response.getOutputStream(), error);
    }

    int getBucketCount() {
        return buckets.size();
    }

    private record RateRule(String bucketName, int maxRequests, String retryMessage) {
    }

    private static final class WindowCounter {
        private final long windowStartEpochSeconds;
        private final AtomicInteger count;

        private WindowCounter(long windowStartEpochSeconds) {
            this.windowStartEpochSeconds = windowStartEpochSeconds;
            this.count = new AtomicInteger(1);
        }
    }
}
