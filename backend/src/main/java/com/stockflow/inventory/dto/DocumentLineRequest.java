package com.stockflow.inventory.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Một dòng hàng (data-model.md stock_document_line.quantity). quantity là BigDecimal vì Jackson cắt 1.5 thành 1 khi
 * đọc vào int, phiếu sẽ lưu sai mà không báo lỗi (research R11).
 */
public record DocumentLineRequest(
        @NotNull(message = "Vui lòng chọn SKU")
        Long skuId,

        @NotNull(message = DocumentLineRequest.QUANTITY)
        @DecimalMin(value = "1", message = DocumentLineRequest.QUANTITY)
        @DecimalMax(value = "1000000", message = DocumentLineRequest.QUANTITY)
        @Digits(integer = 7, fraction = 0, message = DocumentLineRequest.QUANTITY)
        BigDecimal quantity) {

    static final String QUANTITY = "Số lượng là số nguyên từ 1 đến 1.000.000";
}
