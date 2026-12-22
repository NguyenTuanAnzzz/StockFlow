package com.stockflow.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body của PATCH /api/suppliers/{id}. version là bản client đã đọc (research R6). */
public record UpdateSupplierRequest(
        @NotBlank(message = "Vui lòng nhập tên nhà cung cấp")
        @Size(max = 150, message = "Tên nhà cung cấp tối đa 150 ký tự")
        String name,

        @NotBlank(message = "Vui lòng nhập số điện thoại")
        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự, kể cả dấu phân cách")
        @Pattern(regexp = CreateSupplierRequest.PHONE_REGEX, message = CreateSupplierRequest.PHONE_MESSAGE)
        String phone,

        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
        String address,

        @NotNull(message = "Thiếu phiên bản dữ liệu, hãy tải lại trang")
        Long version) {

    public UpdateSupplierRequest {
        name = name == null ? null : name.strip();
        phone = phone == null || phone.isBlank() ? null : phone.strip();
        address = address == null || address.isBlank() ? null : address.strip();
    }
}
