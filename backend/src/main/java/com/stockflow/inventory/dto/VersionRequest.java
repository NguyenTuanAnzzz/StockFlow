package com.stockflow.inventory.dto;

import jakarta.validation.constraints.NotNull;

/** Bản phiếu mà người dùng đang nhìn thấy; bản cũ thì từ chối thay vì xác nhận nhầm (FR-023). */
public record VersionRequest(
        @NotNull(message = "Thiếu phiên bản dữ liệu, hãy tải lại trang")
        Long version) {
}
