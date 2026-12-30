package com.mnjlabs.zoheret.exception;

import org.springframework.http.HttpStatus;

/** Stable codes the frontend translates; the HTTP status belongs to the code. */
public enum ErrorCode {
    VALIDATION(HttpStatus.BAD_REQUEST),
    PHONE_INVALID(HttpStatus.BAD_REQUEST),
    PHONE_NOT_SUPPORTED(HttpStatus.BAD_REQUEST),
    NAME_MISSING(HttpStatus.BAD_REQUEST),
    CODE_WRONG(HttpStatus.BAD_REQUEST),
    CITY_UNKNOWN(HttpStatus.BAD_REQUEST),
    DATE_IN_PAST(HttpStatus.BAD_REQUEST),
    BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    PHONE_UNKNOWN(HttpStatus.NOT_FOUND),
    PHONE_TAKEN(HttpStatus.CONFLICT),
    CLEANER_UNAVAILABLE(HttpStatus.CONFLICT),
    DUPLICATE_REQUEST(HttpStatus.CONFLICT),
    TOO_MANY_PENDING(HttpStatus.CONFLICT),
    STATUS_CHANGED(HttpStatus.CONFLICT),
    TIME_CONFLICT(HttpStatus.CONFLICT),
    RATING_NOT_OPEN(HttpStatus.CONFLICT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    CODE_LOCKED(HttpStatus.TOO_MANY_REQUESTS),
    SMS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    INTERNAL(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
