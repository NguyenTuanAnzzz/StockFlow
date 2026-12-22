package com.stockflow.common.error;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Chuyển mọi lỗi thành ErrorResponse; không bao giờ trả stack trace hay dữ liệu nhạy cảm. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Tên ràng buộc unique trong V2__warehouse_catalog.sql → mã lỗi trùng mã (research R3). */
    private static final Map<String, ErrorCode> UNIQUE_CODE_CONSTRAINTS = Map.of(
            "warehouse_code_unique", ErrorCode.WAREHOUSE_CODE_TAKEN,
            "sku_code_unique", ErrorCode.SKU_CODE_TAKEN);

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
            return validationFailed(fieldPath(mismatch.getPath()), request);
        }
        return respond(ErrorCode.VALIDATION_FAILED, request);
    }

    /** Cùng cách viết với lỗi validate của Spring, ví dụ lines[2].quantity (tính năng 3, research R11). */
    private static String fieldPath(List<JsonMappingException.Reference> path) {
        StringBuilder field = new StringBuilder();
        for (JsonMappingException.Reference step : path) {
            if (step.getFieldName() == null) {
                field.append('[').append(step.getIndex()).append(']');
            } else {
                field.append(field.isEmpty() ? "" : ".").append(step.getFieldName());
            }
        }
        return field.toString();
    }

    /** Tham số trên URL sai kiểu, ví dụ ?role=OWNER. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {
        return validationFailed(ex.getName(), request);
    }

    /** Thiếu tham số bắt buộc trên URL, ví dụ version khi xóa phiếu. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex,
            HttpServletRequest request) {
        return validationFailed(ex.getParameterName(), request);
    }

    private ResponseEntity<ErrorResponse> validationFailed(String field, HttpServletRequest request) {
        ErrorCode code = ErrorCode.VALIDATION_FAILED;
        ErrorResponse body = new ErrorResponse(code.name(), code.defaultMessage(),
                List.of(new ErrorResponse.FieldError(field, "Giá trị không hợp lệ")), null, Instant.now(),
                request.getRequestURI());
        return ResponseEntity.status(code.status()).body(body);
    }

    /** Hai người cùng sửa: version gửi lên đã cũ (FR-028, research R6). */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ErrorResponse> handleStale(HttpServletRequest request) {
        return respond(ErrorCode.STALE_DATA, request);
    }

    /** Đợi khóa quá lâu hoặc bị database hủy vì khóa chéo: chưa ghi gì, thử lại được (tính năng 3, research R4). */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<ErrorResponse> handleBusy(HttpServletRequest request) {
        return respond(ErrorCode.RESOURCE_BUSY, request);
    }

    /**
     * Hai request tạo cùng mã song song thì service không bắt được, database thì có (SC-005).
     * Chỉ đổi các ràng buộc mã đã biết; vi phạm khác là lỗi lập trình, trả 500.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorResponse> handleIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            String message = t.getMessage();
            if (message == null) {
                continue;
            }
            for (Map.Entry<String, ErrorCode> entry : UNIQUE_CODE_CONSTRAINTS.entrySet()) {
                if (message.contains(entry.getKey())) {
                    ErrorCode code = entry.getValue();
                    ErrorResponse body = new ErrorResponse(code.name(), code.defaultMessage(),
                            List.of(new ErrorResponse.FieldError("code", code.defaultMessage())), null,
                            Instant.now(), request.getRequestURI());
                    return ResponseEntity.status(code.status()).body(body);
                }
            }
        }
        return handleUnexpected(ex, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErrorResponse> handleAccessDenied(HttpServletRequest request) {
        return respond(ErrorCode.FORBIDDEN, request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorResponse> handleNotFound(HttpServletRequest request) {
        return respond(ErrorCode.NOT_FOUND, request);
    }

    /** Đường dẫn có nhưng không nhận method này, ví dụ DELETE nhà cung cấp (FR-025). Header Allow liệt kê method nhận. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request) {
        ErrorCode code = ErrorCode.METHOD_NOT_ALLOWED;
        return ResponseEntity.status(code.status()).headers(ex.getHeaders())
                .body(ErrorResponse.of(code, request.getRequestURI()));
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
