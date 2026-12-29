package com.mnjlabs.zoheret.exception;

/** An expected failure that is reported to the caller with a stable code. */
public class ApiException extends RuntimeException {
    private final ErrorCode code;

    public ApiException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
