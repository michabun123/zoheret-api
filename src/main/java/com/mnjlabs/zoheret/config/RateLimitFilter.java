package com.mnjlabs.zoheret.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.mnjlabs.zoheret.dto.ErrorResponse;
import com.mnjlabs.zoheret.exception.ErrorCode;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Limits sign-in attempts and writes per client address. Counters live in memory, so with several
 * replicas each one counts on its own; move them to Redis when that matters.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(50_000).expireAfterAccess(Duration.ofMinutes(5)).build();
    private final AppProperties.RateLimit limits;
    private final ObjectMapper json;

    public RateLimitFilter(AppProperties properties, ObjectMapper json) {
        this.limits = properties.rateLimit();
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return HttpMethod.GET.matches(request.getMethod()) || HttpMethod.OPTIONS.matches(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean auth = request.getRequestURI().startsWith("/api/v1/auth/");
        int perMinute = auth ? limits.authPerMinute() : limits.writesPerMinute();
        Bucket bucket = buckets.get((auth ? "auth:" : "write:") + request.getRemoteAddr(), k -> perMinuteBucket(perMinute));
        if (bucket.tryConsume(1)) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(ErrorCode.RATE_LIMITED.status().value());
        response.setHeader("Retry-After", "60");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), ErrorResponse.of(ErrorCode.RATE_LIMITED, "Too many attempts, wait a minute"));
    }

    private static Bucket perMinuteBucket(int capacity) {
        return Bucket.builder().addLimit(l -> l.capacity(capacity).refillGreedy(capacity, Duration.ofMinutes(1))).build();
    }
}
