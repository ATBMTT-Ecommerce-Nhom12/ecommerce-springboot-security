package com.thietbi247.backend.config.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.util.ApiResponseUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * [AFTER - Task DoS] Bộ lọc giới hạn tần suất truy cập (Rate Limiting) theo thuật toán Token Bucket
 * lưu trữ trong bộ nhớ (in-memory) theo từng cặp IP + nhóm endpoint, có cơ chế dọn dẹp bucket hết hạn (TTL)
 * nhằm giảm thiểu tấn công vét cạn (brute-force) đăng nhập, lạm dụng AI và flood truy vấn thiết bị.
 */
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;

    // Ngưỡng tối đa token cho endpoint đăng nhập POST /api/auth/token (chống brute-force/DoS xác thực)
    private final int authTokenCapacity;
    // Ngưỡng tối đa token cho endpoint AI POST /api/chat_AI (chống cạn kiệt quota/CPU gọi model ngoài)
    private final int chatAiCapacity;
    // Ngưỡng tối đa token cho endpoint GET /api/admin/device/** (chống flood truy vấn danh sách/tìm kiếm)
    private final int deviceGetCapacity;
    // Chu kỳ nạp đầy lại bucket (giây)
    private final long refillPeriodSeconds;
    // Thời gian sống tối đa của mỗi bucket không hoạt động (ms) để tránh rò rỉ bộ nhớ khi bị IP-spray
    private final long bucketTtlMillis;

    // Bảng lưu bucket theo khóa "<ip>:<nhóm_endpoint>" đảm bảo an toàn đa luồng
    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    // Bộ đếm request để kích hoạt dọn dẹp định kỳ các bucket đã quá hạn TTL
    private final AtomicInteger requestCounter = new AtomicInteger(0);

    private static final int CLEANUP_EVERY_N_REQUESTS = 100;

    public RateLimitFilter(
            ObjectMapper objectMapper,
            int authTokenCapacity,
            int chatAiCapacity,
            int deviceGetCapacity,
            long refillPeriodSeconds,
            long bucketTtlMillis) {
        this.objectMapper = objectMapper;
        this.authTokenCapacity = Math.max(1, authTokenCapacity);
        this.chatAiCapacity = Math.max(1, chatAiCapacity);
        this.deviceGetCapacity = Math.max(1, deviceGetCapacity);
        this.refillPeriodSeconds = Math.max(1L, refillPeriodSeconds);
        this.bucketTtlMillis = Math.max(1000L, bucketTtlMillis);
    }

    /**
     * Bỏ qua kiểm tra rate limit đối với request CORS preflight (OPTIONS)
     * để trình duyệt không bị chặn trước khi gửi request chính thức.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return HttpMethod.OPTIONS.matches(request.getMethod());
    }

    /**
     * Kiểm tra nhóm endpoint mục tiêu, tiêu thụ 1 token trong bucket tương ứng của IP client.
     * Nếu hết token, trả về HTTP 429 Too Many Requests kèm header Retry-After và JSON chuẩn.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String method = request.getMethod();
        String path = resolveNormalizedPath(request);

        RateLimitRule rule = matchRule(method, path);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        // Lấy IP trực tiếp từ kết nối TCP (remoteAddr), không tin cậy mù quáng header X-Forwarded-For để tránh giả mạo IP vượt rate limit
        String clientIp = sanitizeForLog(request.getRemoteAddr());
        String bucketKey = clientIp + ":" + rule.groupName();

        long nowMillis = System.currentTimeMillis();
        long nowNanos = System.nanoTime();

        TokenBucket bucket = buckets.computeIfAbsent(
                bucketKey,
                key -> new TokenBucket(rule.capacity(), refillPeriodSeconds, nowNanos, nowMillis)
        );

        long retryAfterSeconds = bucket.tryConsume(nowNanos, nowMillis);
        cleanupExpiredBucketsIfNeeded(nowMillis);

        if (retryAfterSeconds > 0) {
            log.warn("Rate limit exceeded: group={}, ip={}, path={}, retryAfter={}s",
                    rule.groupName(), clientIp, sanitizeForLog(path), retryAfterSeconds);
            writeTooManyRequestsResponse(response, retryAfterSeconds);
            return;
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Xác định đường dẫn chuẩn hóa (không phụ thuộc context-path như /thietbi247).
     */
    private String resolveNormalizedPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath != null && !servletPath.isEmpty()) {
            return servletPath;
        }
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri != null ? uri : "";
    }

    /**
     * Ánh xạ method + path vào nhóm giới hạn tần suất bảo vệ DoS.
     */
    private RateLimitRule matchRule(String method, String path) {
        if (HttpMethod.POST.matches(method) && "/api/auth/token".equals(path)) {
            return new RateLimitRule("AUTH_TOKEN", authTokenCapacity);
        }
        if (HttpMethod.POST.matches(method) && "/api/chat_AI".equals(path)) {
            return new RateLimitRule("CHAT_AI", chatAiCapacity);
        }
        if (HttpMethod.GET.matches(method)
                && ("/api/admin/device".equals(path) || path.startsWith("/api/admin/device/"))) {
            return new RateLimitRule("DEVICE_GET", deviceGetCapacity);
        }
        return null;
    }

    /**
     * Dọn dẹp định kỳ các bucket không còn hoạt động quá thời gian TTL để giữ bộ nhớ ổn định.
     */
    private void cleanupExpiredBucketsIfNeeded(long nowMillis) {
        if (requestCounter.incrementAndGet() % CLEANUP_EVERY_N_REQUESTS != 0) {
            return;
        }
        buckets.entrySet().removeIf(entry -> (nowMillis - entry.getValue().getLastAccessMillis()) > bucketTtlMillis);
    }

    /**
     * Ghi phản hồi HTTP 429 chuẩn JSON từ ErrorCode.TOO_MANY_REQUESTS kèm header Retry-After.
     */
    private void writeTooManyRequestsResponse(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), ApiResponseUtil.error(ErrorCode.TOO_MANY_REQUESTS).getBody());
    }

    /**
     * Loại bỏ ký tự xuống dòng/điều khiển trước khi ghi log để phòng chống Log Forging (CRLF injection).
     */
    private String sanitizeForLog(String value) {
        if (value == null) {
            return "unknown";
        }
        return value.replaceAll("[\\r\\n\\t]", "_");
    }

    private record RateLimitRule(String groupName, int capacity) {
    }

    /**
     * Cấu trúc Token Bucket cho một khóa (IP + nhóm endpoint), đồng bộ hóa mức bucket.
     */
    private static final class TokenBucket {
        private final int capacity;
        private final double refillTokensPerNano;
        private double availableTokens;
        private long lastRefillNanos;
        private volatile long lastAccessMillis;

        private TokenBucket(int capacity, long refillPeriodSeconds, long nowNanos, long nowMillis) {
            this.capacity = capacity;
            this.refillTokensPerNano = (double) capacity / (refillPeriodSeconds * 1_000_000_000.0d);
            this.availableTokens = capacity;
            this.lastRefillNanos = nowNanos;
            this.lastAccessMillis = nowMillis;
        }

        /**
         * Nạp thêm token theo thời gian trôi qua và thử trừ 1 token.
         * @return 0 nếu được phép đi tiếp; > 0 là số giây cần đợi (Retry-After) nếu hết token.
         */
        private synchronized long tryConsume(long nowNanos, long nowMillis) {
            this.lastAccessMillis = nowMillis;
            long elapsedNanos = Math.max(0L, nowNanos - lastRefillNanos);
            if (elapsedNanos > 0) {
                double tokensToAdd = elapsedNanos * refillTokensPerNano;
                availableTokens = Math.min(capacity, availableTokens + tokensToAdd);
                lastRefillNanos = nowNanos;
            }

            if (availableTokens >= 1.0d) {
                availableTokens -= 1.0d;
                return 0L;
            }

            double missingTokens = 1.0d - availableTokens;
            long waitNanos = (long) Math.ceil(missingTokens / refillTokensPerNano);
            long waitSeconds = (long) Math.ceil(waitNanos / 1_000_000_000.0d);
            return Math.max(1L, waitSeconds);
        }

        private long getLastAccessMillis() {
            return lastAccessMillis;
        }
    }
}
