package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.domain.UiLanguage;

/** A service that sends one-time codes to Israeli phones and checks them. Replace it to change the SMS company. */
public interface CodeSender {
    int CODE_LENGTH = 6;
    int VALID_MINUTES = 10;
    int MAX_TRIES = 5;

    /** @param phone in the form +972501234567 */
    Sent send(String phone, UiLanguage language);

    /** A correct code works once. */
    Check check(String phone, String code);

    /** @param testCode the code itself, in test mode only; otherwise null */
    record Sent(Channel channel, String testCode) {
    }

    enum Channel { SMS, CALL }

    enum Check { VALID, WRONG, LOCKED }
}
