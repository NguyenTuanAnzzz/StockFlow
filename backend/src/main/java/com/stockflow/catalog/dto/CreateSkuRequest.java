package com.stockflow.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Body của POST /api/products/{id}/skus (data-model.md sku.code, sku.variant, sku.unit).
 * Mã được trim, viết hoa trước khi kiểm định dạng (research R3).
 */
public record CreateSkuRequest(
        @NotBlank(message = "Vui lòng nhập mã SKU")
        @Pattern(regexp = "^[A-Z0-9-]{3,40}$",
                message = "Mã SKU gồm 3 đến 40 ký tự: chữ cái không dấu, chữ số hoặc dấu gạch ngang")
        String code,

        @NotBlank(message = "Vui lòng nhập mô tả biến thể")
        @Size(max = 100, message = "Mô tả biến thể tối đa 100 ký tự")
        String variant,

        @NotBlank(message = "Vui lòng nhập đơn vị tính")
        @Size(max = 20, message = "Đơn vị tính tối đa 20 ký tự")
        String unit) {

    public CreateSkuRequest {
        code = code == null ? null : code.strip().toUpperCase(Locale.ROOT);
        variant = variant == null ? null : variant.strip();
        unit = unit == null ? null : unit.strip();
    }
}
