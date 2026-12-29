package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;

/** Turns what people type (050-123-4567, +972 50 1234567) into one international form. */
public final class Phones {
    private Phones() {
    }

    public static String normalize(String raw) {
        String s = raw == null ? "" : raw.replaceAll("[\\s().\\-]", "");
        if (s.startsWith("00")) {
            s = "+" + s.substring(2);
        } else if (s.startsWith("0")) {
            s = "+972" + s.substring(1);
        } else if (s.startsWith("972")) {
            s = "+" + s;
        }
        if (s.startsWith("+9720")) {
            s = "+972" + s.substring(5);
        }
        boolean valid = s.startsWith("+972") ? s.matches("\\+972[2-9]\\d{7,8}") : s.matches("\\+[1-9]\\d{8,14}");
        if (!valid) {
            throw new ApiException(ErrorCode.PHONE_INVALID, "The phone number is not valid");
        }
        return s;
    }

    public static String normalizeOr(String raw, String fallback) {
        return raw == null || raw.isBlank() ? fallback : normalize(raw);
    }
}
