package com.stockflow.common.error;

/** Lỗi nghiệp vụ có mã; GlobalExceptionHandler chuyển thành ErrorResponse. */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final Long retryAfterSeconds;

    public ApiException(ErrorCode code) {
        this(code, code.defaultMessage(), null);
    }

    public ApiException(ErrorCode code, String message) {
        this(code, message, null);
    }

    private ApiException(ErrorCode code, String message, Long retryAfterSeconds) {
        super(message);
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /** LOGIN_BLOCKED kèm số giây còn phải chờ. */
    public static ApiException loginBlocked(long retryAfterSeconds) {
        return new ApiException(ErrorCode.LOGIN_BLOCKED, ErrorCode.LOGIN_BLOCKED.defaultMessage(), retryAfterSeconds);
    }

    public ErrorCode getCode() {
        return code;
    }

    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
