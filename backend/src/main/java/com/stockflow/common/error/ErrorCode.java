package com.stockflow.common.error;

import org.springframework.http.HttpStatus;

/** Mọi mã lỗi trả về client (auth-api.md, warehouse-catalog-api.md, stock-documents-api.md). */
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
    WAREHOUSE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy kho"),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm"),
    SKU_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy SKU"),
    SUPPLIER_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy nhà cung cấp"),
    DOCUMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy phiếu"),

    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Thao tác này không được hỗ trợ"),

    EMAIL_TAKEN(HttpStatus.CONFLICT, "Email đã được sử dụng"),
    ADMIN_PROTECTED(HttpStatus.CONFLICT, "Không thể thực hiện thao tác này với tài khoản Admin"),
    WAREHOUSE_CODE_TAKEN(HttpStatus.CONFLICT, "Mã kho đã được sử dụng"),
    SKU_CODE_TAKEN(HttpStatus.CONFLICT, "Mã SKU đã được sử dụng"),
    WAREHOUSE_NOT_EMPTY(HttpStatus.CONFLICT, "Chưa thể ngừng hoạt động kho"),
    SKU_IN_USE(HttpStatus.CONFLICT, "SKU đã có trên chứng từ, không thể đổi mã, đơn vị tính hoặc xóa"),
    PRODUCT_HAS_SKUS(HttpStatus.CONFLICT, "Sản phẩm còn SKU, hãy xóa SKU trước"),
    STALE_DATA(HttpStatus.CONFLICT, "Dữ liệu đã được người khác thay đổi, hãy tải lại"),
    DOCUMENT_NOT_DRAFT(HttpStatus.CONFLICT, "Phiếu không còn là nháp nên không thay đổi được"),
    DOCUMENT_EMPTY(HttpStatus.CONFLICT, "Phiếu chưa có dòng hàng nào"),
    CATALOG_INACTIVE(HttpStatus.CONFLICT, "Phiếu có SKU, sản phẩm hoặc nhà cung cấp đã ngừng sử dụng"),
    INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "Không đủ hàng để xuất"),
    OPENING_NOT_FIRST(HttpStatus.CONFLICT, "SKU đã có biến động ở kho này, không nhập tồn ban đầu được nữa"),
    COMPENSATION_NOT_ALLOWED(HttpStatus.CONFLICT, "Không tạo được phiếu bù cho phiếu này"),
    COMPENSATION_EXCEEDED(HttpStatus.CONFLICT, "Tổng số lượng bù vượt số lượng trên phiếu gốc"),
    TRANSFER_NOT_IN_TRANSIT(HttpStatus.CONFLICT, "Phiếu không còn ở trạng thái Đang chuyển"),
    WAREHOUSE_INACTIVE(HttpStatus.CONFLICT, "Kho đến đã ngừng hoạt động"),
    RESOURCE_BUSY(HttpStatus.CONFLICT, "Người khác đang xử lý cùng dữ liệu, vui lòng thử lại"),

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
