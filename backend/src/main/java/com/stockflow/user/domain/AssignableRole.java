package com.stockflow.user.domain;

/**
 * Vai trò Admin được phép gán cho người khác: chỉ Quản lý kho và Nhân viên kho (FR-003, FR-003a, FR-006).
 * Dùng kiểu riêng để "ADMIN" bị từ chối ngay khi đọc JSON, không cần kiểm thêm ở service.
 */
public enum AssignableRole {
    MANAGER,
    STAFF;

    public Role toRole() {
        return Role.valueOf(name());
    }
}
