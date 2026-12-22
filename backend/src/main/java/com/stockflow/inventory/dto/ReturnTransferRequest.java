package com.stockflow.inventory.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body của POST /api/stock-transfers/{id}/return (data-model.md stock_transfer.return_reason). */
public record ReturnTransferRequest(
        @NotBlank(message = "Vui lòng ghi lý do nhận lại hàng")
        @Size(max = 500, message = "Lý do tối đa 500 ký tự")
        String reason) {

    public ReturnTransferRequest {
        reason = reason == null ? null : reason.strip();
    }
}
