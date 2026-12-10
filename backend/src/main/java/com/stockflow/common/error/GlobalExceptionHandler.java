package com.stockflow.common.error;

import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Chuyển mọi lỗi thành ErrorResponse; không bao giờ trả stack trace hay dữ liệu nhạy cảm. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> handleApi(ApiException ex, HttpServletRequest request) {
        ErrorCode code = ex.getCode();
        ErrorResponse body = new ErrorResponse(code.name(), ex.getMessage(), ex.getFieldErrors(),
                ex.getRetryAfterSeconds(),
                Instant.now(), request.getRequestURI());
        return ResponseEntity.status(code.status()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ErrorResponse.FieldError> fields = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> new ErrorResponse.FieldError(f.getField(), f.getDefaultMessage()))
                .toList();
        ErrorCode code = ErrorCode.VALIDATION_FAILED;
        ErrorResponse body = new ErrorResponse(code.name(), code.defaultMessage(), fields, null,
                Instant.now(), request.getRequestURI());
        return ResponseEntity.status(code.status()).body(body);
    }

    /** JSON hỏng hoặc sai kiểu (ví dụ role không nằm trong danh sách cho phép): chỉ ra trường nếu biết. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        if (ex.getCause() instanceof MismatchedInputException mismatch && !mismatch.getPath().isEmpty()) {
            String field = mismatch.getPath().get(mismatch.getPath().size() - 1).getFieldName();
            if (field != null) {
                return validationFailed(field, request);
            }
        }
        return respond(ErrorCode.VALIDATION_FAILED, request);
    }

    /** Tham số trên URL sai kiểu, ví dụ ?role=OWNER. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {
        return validationFailed(ex.getName(), request);
    }

    private ResponseEntity<ErrorResponse> validationFailed(String field, HttpServletRequest request) {
        ErrorCode code = ErrorCode.VALIDATION_FAILED;
        ErrorResponse body = new ErrorResponse(code.name(), code.defaultMessage(),
                List.of(new ErrorResponse.FieldError(field, "Giá trị không hợp lệ")), null, Instant.now(),
                request.getRequestURI());
        return ResponseEntity.status(code.status()).body(body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErrorResponse> handleAccessDenied(HttpServletRequest request) {
        return respond(ErrorCode.FORBIDDEN, request);
    }

    @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class})
    ResponseEntity<ErrorResponse> handleNotFound(HttpServletRequest request) {
        return respond(ErrorCode.NOT_FOUND, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        // Chỉ log loại lỗi và đường dẫn; không log body request (có thể chứa mật khẩu, FR-033)
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return respond(ErrorCode.INTERNAL_ERROR, request);
    }

    private ResponseEntity<ErrorResponse> respond(ErrorCode code, HttpServletRequest request) {
        return ResponseEntity.status(code.status()).body(ErrorResponse.of(code, request.getRequestURI()));
    }
}
