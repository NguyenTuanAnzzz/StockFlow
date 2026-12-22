package com.stockflow.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body của PATCH /api/products/{id}. version là bản client đã đọc (research R6). */
public record UpdateProductRequest(
        @NotBlank(message = "Vui lòng nhập tên sản phẩm")
        @Size(max = 150, message = "Tên sản phẩm tối đa 150 ký tự")
        String name,

        @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự")
        String description,

        @NotNull(message = "Thiếu phiên bản dữ liệu, hãy tải lại trang")
        Long version) {

    public UpdateProductRequest {
        name = name == null ? null : name.strip();
        description = description == null || description.isBlank() ? null : description.strip();
    }
}
