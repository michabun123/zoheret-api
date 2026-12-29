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
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.time.Duration;

/**
 * Limits sign-in attempts and writes per client address. Counters live in memory, so with several
 * replicas each one counts on its own; move them to Redis when that matters.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(50_000).expireAfterAccess(Duration.ofHours(1)).build();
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
        // Decoded, so an encoded letter in the address cannot reach the looser limit
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        String address = request.getRemoteAddr();
        Bucket bucket;
        if (path.equals("/api/v1/auth/codes")) {
            // Every code is a paid message
            bucket = buckets.get("codes:" + address, k -> bucket(limits.codesPerHour(), Duration.ofHours(1)));
        } else if (path.equals("/api/v1/auth/phone")) {
            // Counted apart, so that typing a number does not use up sign-in attempts
            bucket = buckets.get("phone:" + address, k -> bucket(limits.authPerMinute(), Duration.ofMinutes(1)));
        } else if (path.startsWith("/api/v1/auth/")) {
            bucket = buckets.get("auth:" + address, k -> bucket(limits.authPerMinute(), Duration.ofMinutes(1)));
        } else {
            bucket = buckets.get("write:" + address, k -> bucket(limits.writesPerMinute(), Duration.ofMinutes(1)));
        }
        if (bucket.tryConsume(1)) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(ErrorCode.RATE_LIMITED.status().value());
        response.setHeader("Retry-After", "60");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), ErrorResponse.of(ErrorCode.RATE_LIMITED, "Too many attempts, wait a little"));
    }

    private static Bucket bucket(int capacity, Duration period) {
        return Bucket.builder().addLimit(l -> l.capacity(capacity).refillGreedy(capacity, period)).build();
    }
}
