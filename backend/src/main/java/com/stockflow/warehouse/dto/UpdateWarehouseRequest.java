package com.stockflow.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body của PATCH /api/admin/warehouses/{id}. Không có code: mã kho không đổi (FR-002); trường code gửi lên bị bỏ qua.
 * version là bản client đã đọc (research R6).
 */
public record UpdateWarehouseRequest(
        @NotBlank(message = "Vui lòng nhập tên kho")
        @Size(max = 100, message = "Tên kho tối đa 100 ký tự")
        String name,

        @NotBlank(message = "Vui lòng nhập địa chỉ")
        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
        String address,

        @NotNull(message = "Thiếu phiên bản dữ liệu, hãy tải lại trang")
        Long version) {

    public UpdateWarehouseRequest {
        name = name == null ? null : name.strip();
        address = address == null ? null : address.strip();
    }
}
