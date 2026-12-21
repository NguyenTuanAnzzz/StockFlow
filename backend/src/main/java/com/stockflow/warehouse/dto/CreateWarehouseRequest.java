package com.stockflow.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Body của POST /api/admin/warehouses. Ràng buộc theo data-model.md warehouse.code, warehouse.name,
 * warehouse.address. Mã được chuẩn hóa (trim, viết hoa) trước khi kiểm định dạng (research R3).
 */
public record CreateWarehouseRequest(
        @NotBlank(message = "Vui lòng nhập mã kho")
        @Pattern(regexp = "^[A-Z0-9-]{2,20}$",
                message = "Mã kho gồm 2 đến 20 ký tự: chữ cái không dấu, chữ số hoặc dấu gạch ngang")
        String code,

        @NotBlank(message = "Vui lòng nhập tên kho")
        @Size(max = 100, message = "Tên kho tối đa 100 ký tự")
        String name,

        @NotBlank(message = "Vui lòng nhập địa chỉ")
        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
        String address) {

    public CreateWarehouseRequest {
        code = code == null ? null : code.strip().toUpperCase(Locale.ROOT);
        name = name == null ? null : name.strip();
        address = address == null ? null : address.strip();
    }
}
