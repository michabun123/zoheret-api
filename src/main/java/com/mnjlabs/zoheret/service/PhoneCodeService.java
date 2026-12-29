package com.mnjlabs.zoheret.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.mnjlabs.zoheret.config.AppProperties;
import com.mnjlabs.zoheret.domain.UiLanguage;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

/**
 * Guards the paid code service: every message costs money, so nobody may send many of them.
 * Counters live in memory, like the other limits, and each replica counts on its own.
 */
@Service
public class PhoneCodeService {
    public static final int RESEND_SECONDS = 60;
    private static final int PER_PHONE_AND_HOUR = 5;
    private static final Logger log = LoggerFactory.getLogger(PhoneCodeService.class);

    private final CodeSender sender;
    private final int dailyLimit;
    private final Clock clock;
    private final Cache<String, Boolean> justSent = Caffeine.newBuilder()
            .maximumSize(100_000).expireAfterWrite(Duration.ofSeconds(RESEND_SECONDS)).build();
    private final Cache<String, Integer> hourly = Caffeine.newBuilder()
            .maximumSize(100_000).expireAfterWrite(Duration.ofHours(1)).build();
    private LocalDate day = LocalDate.MIN;
    private int sentToday;

    public PhoneCodeService(CodeSender sender, AppProperties properties, Clock clock) {
        this.sender = sender;
        this.dailyLimit = properties.sms().dailyLimit();
        this.clock = clock;
    }

    public CodeSender.Sent send(String phone, UiLanguage language) {
        if (!phone.startsWith("+972")) {
            throw new ApiException(ErrorCode.PHONE_NOT_SUPPORTED, "Codes are sent to Israeli phone numbers only");
        }
        if (hourly.asMap().getOrDefault(phone, 0) >= PER_PHONE_AND_HOUR
                || justSent.asMap().putIfAbsent(phone, true) != null) {
            throw new ApiException(ErrorCode.RATE_LIMITED, "A code was just sent, wait a little");
        }
        try {
            countToday();
            CodeSender.Sent sent = sender.send(phone, language);
            hourly.asMap().merge(phone, 1, Integer::sum);
            return sent;
        } catch (RuntimeException e) {
            // Nothing was sent, so the person may try again at once
            justSent.invalidate(phone);
            throw e;
        }
    }

    /** Returns normally only when the code is right. */
    public void verify(String phone, String code) {
        switch (sender.check(phone, code)) {
            case VALID -> justSent.invalidate(phone);
            case WRONG -> throw new ApiException(ErrorCode.CODE_WRONG, "The code is wrong or has expired");
            case LOCKED -> throw new ApiException(ErrorCode.CODE_LOCKED, "Too many wrong codes, ask for a new one");
        }
    }

    public boolean testMode() {
        return sender instanceof TestCodeSender;
    }

    private synchronized void countToday() {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            sentToday = 0;
        }
        if (sentToday >= dailyLimit) {
            log.error("The daily limit of {} codes is reached (SMS_DAILY_LIMIT)", dailyLimit);
            throw new ApiException(ErrorCode.SMS_UNAVAILABLE, "Codes cannot be sent now, try again later");
        }
        sentToday++;
    }
}
