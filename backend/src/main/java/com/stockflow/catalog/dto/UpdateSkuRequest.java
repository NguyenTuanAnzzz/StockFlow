package com.stockflow.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Body của PATCH /api/skus/{id} (data-model.md sku.code, sku.variant, sku.unit). Không có productId: SKU không
 * chuyển sang sản phẩm khác (FR-019). version là bản client đã đọc (research R6).
 */
public record UpdateSkuRequest(
        @NotBlank(message = "Vui lòng nhập mã SKU")
        @Pattern(regexp = "^[A-Z0-9-]{3,40}$",
                message = "Mã SKU gồm 3 đến 40 ký tự: chữ cái không dấu, chữ số hoặc dấu gạch ngang")
        String code,

        @NotBlank(message = "Vui lòng nhập mô tả biến thể")
        @Size(max = 100, message = "Mô tả biến thể tối đa 100 ký tự")
        String variant,

        @NotBlank(message = "Vui lòng nhập đơn vị tính")
        @Size(max = 20, message = "Đơn vị tính tối đa 20 ký tự")
        String unit,

        @NotNull(message = "Thiếu phiên bản dữ liệu, hãy tải lại trang")
        Long version) {

    public UpdateSkuRequest {
        code = code == null ? null : code.strip().toUpperCase(Locale.ROOT);
        variant = variant == null ? null : variant.strip();
        unit = unit == null ? null : unit.strip();
    }
}
