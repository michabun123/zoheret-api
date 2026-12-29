package com.mnjlabs.zoheret.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Blocks a phone number for a while after many wrong passwords, whatever address they come from. */
@Component
public class LoginAttempts {
    private static final int MAX_FAILURES = 10;

    private final Cache<String, Integer> failures = Caffeine.newBuilder()
            .maximumSize(100_000).expireAfterWrite(Duration.ofMinutes(15)).build();

    public boolean blocked(String phone) {
        Integer count = failures.getIfPresent(phone);
        return count != null && count >= MAX_FAILURES;
    }

    public void failed(String phone) {
        failures.asMap().merge(phone, 1, Integer::sum);
    }

    public void succeeded(String phone) {
        failures.invalidate(phone);
    }
}
