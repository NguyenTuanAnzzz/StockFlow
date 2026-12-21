package com.stockflow.common.persistence;

/** Người tạo, người sửa trong response: chỉ id và họ tên (contract tính năng 2, "Đối tượng dùng chung"). */
public record UserRef(Long id, String fullName) {
}
