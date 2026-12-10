package com.stockflow.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;

/** Khung JSON lỗi chung (contracts/auth-api.md, constitution IV). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        String code,
        String message,
        List<FieldError> fieldErrors,
        Long retryAfterSeconds,
        Instant timestamp,
        String path) {

    public record FieldError(String field, String message) {
    }

    public static ErrorResponse of(ErrorCode code, String message, String path) {
        return new ErrorResponse(code.name(), message, null, null, Instant.now(), path);
    }

    public static ErrorResponse of(ErrorCode code, String path) {
        return of(code, code.defaultMessage(), path);
    }
}
