package com.mnjlabs.zoheret.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.mnjlabs.zoheret.domain.UiLanguage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

/** Sends nothing: the code is shown in the app instead. It proves nothing about the phone, so never use it with real users. */
@Component
@ConditionalOnProperty(name = "app.sms.provider", havingValue = "test")
public class TestCodeSender implements CodeSender {
    private static final Logger log = LoggerFactory.getLogger(TestCodeSender.class);

    private record Pending(String code, int failures) {
    }

    private final SecureRandom random = new SecureRandom();
    private final Cache<String, Pending> pending = Caffeine.newBuilder()
            .maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(VALID_MINUTES)).build();

    public TestCodeSender() {
        log.warn("SMS TEST MODE: no messages are sent and codes are shown on the screen. Not for real users");
    }

    @Override
    public Sent send(String phone, UiLanguage language) {
        String code = "%06d".formatted(random.nextInt(1_000_000));
        pending.put(phone, new Pending(code, 0));
        return new Sent(Channel.SMS, code);
    }

    @Override
    public Check check(String phone, String code) {
        AtomicReference<Check> result = new AtomicReference<>(Check.WRONG);
        pending.asMap().computeIfPresent(phone, (k, p) -> {
            if (p.failures() >= MAX_TRIES) {
                result.set(Check.LOCKED);
                return p;
            }
            if (p.code().equals(code)) {
                result.set(Check.VALID);
                return null;
            }
            return new Pending(p.code(), p.failures() + 1);
        });
        return result.get();
    }
}
