package com.pulseroute.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;

    private static final class WindowBucket {
        volatile long windowStartMs;
        final AtomicInteger counter = new AtomicInteger(0);

        WindowBucket(long windowStartMs) {
            this.windowStartMs = windowStartMs;
        }
    }

    private final ConcurrentHashMap<String, WindowBucket> buckets = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private volatile int maxRequestsPerMinute;

    public RateLimitingFilter(PulseRouteProperties properties, ObjectMapper objectMapper) {
        this.maxRequestsPerMinute = Math.max(10, properties.getSecurity().getRateLimitPerMinute());
        this.objectMapper = objectMapper;
    }

    public void setMaxRequestsPerMinute(int maxRequestsPerMinute) {
        this.maxRequestsPerMinute = Math.max(1, maxRequestsPerMinute);
    }

    public int getMaxRequestsPerMinute() {
        return maxRequestsPerMinute;
    }

    public void resetBuckets() {
        buckets.clear();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path != null && path.startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String clientKey = resolveClientKey(request);
        long now = System.currentTimeMillis();
        WindowBucket bucket = buckets.computeIfAbsent(clientKey, k -> new WindowBucket(now));

        int currentCount;
        synchronized (bucket) {
            if (now - bucket.windowStartMs >= WINDOW_MS) {
                bucket.windowStartMs = now;
                bucket.counter.set(0);
            }
            currentCount = bucket.counter.incrementAndGet();
        }

        if (currentCount > maxRequestsPerMinute) {
            response.setStatus(429);
            response.setCharacterEncoding("UTF-8");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Retry-After", "60");
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", "RATE_LIMIT_EXCEEDED");
            err.put("message", "Too many requests; rate limit is " + maxRequestsPerMinute + " requests/minute");
            err.put("correlationId", CorrelationIdHolder.getOrGenerate());
            err.put("timestamp", Instant.now().toString());
            err.put("details", List.of("Client bucket exhausted"));
            response.getWriter().write(objectMapper.writeValueAsString(err));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveClientKey(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.length() > 16) {
            return "tok:" + Integer.toHexString(auth.hashCode());
        }
        String ip = request.getRemoteAddr();
        return "ip:" + (ip == null ? "local" : ip);
    }
}
