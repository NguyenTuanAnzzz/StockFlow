package com.stockflow.common.error;

import java.util.List;

/** Lỗi nghiệp vụ có mã; GlobalExceptionHandler chuyển thành ErrorResponse. */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final Long retryAfterSeconds;
    private final List<ErrorResponse.FieldError> fieldErrors;

    public ApiException(ErrorCode code) {
        this(code, code.defaultMessage(), null, null);
    }

    public ApiException(ErrorCode code, String message) {
        this(code, message, null, null);
    }

    private ApiException(ErrorCode code, String message, Long retryAfterSeconds,
            List<ErrorResponse.FieldError> fieldErrors) {
        super(message);
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
        this.fieldErrors = fieldErrors;
    }

    /** LOGIN_BLOCKED kèm số giây còn phải chờ. */
    public static ApiException loginBlocked(long retryAfterSeconds) {
        return new ApiException(ErrorCode.LOGIN_BLOCKED, ErrorCode.LOGIN_BLOCKED.defaultMessage(), retryAfterSeconds,
                null);
    }

    /** Lỗi gắn với một trường cụ thể, ví dụ khoảng thời gian ngược. */
    public static ApiException fieldError(ErrorCode code, String field, String message) {
        return new ApiException(code, code.defaultMessage(), null,
                List.of(new ErrorResponse.FieldError(field, message)));
    }

    /** Nhiều trường cùng lỗi, ví dụ mọi dòng hàng không đủ tồn; message riêng cho cả phiếu. */
    public static ApiException fieldErrors(ErrorCode code, String message, List<ErrorResponse.FieldError> fieldErrors) {
        return new ApiException(code, message, null, List.copyOf(fieldErrors));
    }

    public ErrorCode getCode() {
        return code;
    }

    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public List<ErrorResponse.FieldError> getFieldErrors() {
        return fieldErrors;
    }
}
