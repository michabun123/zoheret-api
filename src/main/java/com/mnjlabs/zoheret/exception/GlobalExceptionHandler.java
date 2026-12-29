package com.mnjlabs.zoheret.exception;

import com.mnjlabs.zoheret.dto.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.stream.Collectors;

/** The only place where exceptions become JSON. Unexpected ones are logged and never leak details. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> handleApi(ApiException e) {
        return respond(e.code(), e.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleDenied(AccessDeniedException e) {
        return respond(ErrorCode.FORBIDDEN, "This action is not available for your account");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> handleStale(OptimisticLockingFailureException e) {
        return respond(ErrorCode.STATUS_CHANGED, "The request was changed by someone else, please reload");
    }

    /** Unique indexes are the last line of defence when two identical calls race past the service checks. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> handleIntegrity(DataIntegrityViolationException e) {
        log.warn("Data conflict: {}", e.getMostSpecificCause().getMessage().lines().findFirst().orElse(""));
        return respond(ErrorCode.DUPLICATE_REQUEST, "This was already saved");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception e) {
        log.error("Unexpected error", e);
        return respond(ErrorCode.INTERNAL, "Something went wrong");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(f -> f.getField(), f -> String.valueOf(f.getDefaultMessage()), (a, b) -> a));
        return ResponseEntity.badRequest().body(ErrorResponse.of(ErrorCode.VALIDATION, "Some fields are not valid", fields));
    }

    /** Framework errors (bad JSON, missing parameter, wrong method, unknown path) in the same shape. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        ErrorCode code = status.value() == 404 ? ErrorCode.NOT_FOUND
                : status.is5xxServerError() ? ErrorCode.INTERNAL : ErrorCode.VALIDATION;
        ErrorResponse base = ErrorResponse.of(code, "The request could not be processed");
        return ResponseEntity.status(status).headers(headers).body(new ErrorResponse(status.value(), base.error(),
                base.code(), base.message(), base.fields(), base.timestamp()));
    }

    private static ResponseEntity<Object> respond(ErrorCode code, String message) {
        return ResponseEntity.status(code.status()).body(ErrorResponse.of(code, message));
    }
}
