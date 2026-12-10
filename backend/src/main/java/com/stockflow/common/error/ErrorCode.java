package com.stockflow.common.error;

import org.springframework.http.HttpStatus;

/** Mọi mã lỗi trả về client (contracts/auth-api.md). */
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ"),
    PASSWORD_POLICY(HttpStatus.BAD_REQUEST, "Mật khẩu phải dài 8 đến 64 ký tự, có cả chữ và số"),
    PASSWORD_REUSED(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu cũ"),
    CURRENT_PASSWORD_WRONG(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng"),

    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không đúng"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Bạn cần đăng nhập"),
    REFRESH_INVALID(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại"),

    ACCOUNT_LOCKED(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa, liên hệ Admin"),
    LOGIN_BLOCKED(HttpStatus.FORBIDDEN, "Đăng nhập sai quá nhiều lần, vui lòng thử lại sau"),
    TEMP_PASSWORD_EXPIRED(HttpStatus.FORBIDDEN, "Mật khẩu tạm đã hết hạn, liên hệ Admin"),
    PASSWORD_CHANGE_REQUIRED(HttpStatus.FORBIDDEN, "Bạn cần đổi mật khẩu trước khi tiếp tục"),
    CSRF_INVALID(HttpStatus.FORBIDDEN, "Yêu cầu không hợp lệ, vui lòng tải lại trang"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này"),

    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy đường dẫn"),

    EMAIL_TAKEN(HttpStatus.CONFLICT, "Email đã được sử dụng"),
    ADMIN_PROTECTED(HttpStatus.CONFLICT, "Không thể thực hiện thao tác này với tài khoản Admin"),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Có lỗi xảy ra, vui lòng thử lại");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
