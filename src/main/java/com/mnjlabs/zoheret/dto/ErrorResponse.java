package com.mnjlabs.zoheret.dto;

import com.mnjlabs.zoheret.exception.ErrorCode;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(int status, String error, String code, String message, Map<String, String> fields,
                            Instant timestamp) {

    public static ErrorResponse of(ErrorCode code, String message, Map<String, String> fields) {
        return new ErrorResponse(code.status().value(), code.status().getReasonPhrase(), code.name(), message, fields,
                Instant.now());
    }

    public static ErrorResponse of(ErrorCode code, String message) {
        return of(code, message, Map.of());
    }
}
