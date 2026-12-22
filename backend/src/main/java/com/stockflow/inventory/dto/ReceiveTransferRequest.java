package com.stockflow.inventory.dto;

import com.stockflow.inventory.domain.LossReason;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Body của POST /api/stock-transfers/{id}/receive (data-model.md stock_transfer_line.received_quantity,
 * stock_transfer_line.loss_reason, stock_transfer_line.loss_note). Đủ SKU, số thực nhận không quá số đã chuyển và lý do
 * khớp với phần thiếu kiểm ở TransferReceivingService, vì cần phiếu.
 */
public record ReceiveTransferRequest(
        @NotNull(message = "Thiếu danh sách dòng hàng")
        @Size(max = 200, message = "Phiếu có tối đa 200 dòng")
        List<@NotNull(message = "Dòng hàng không được trống") @Valid Line> lines) {

    /** receivedQuantity là BigDecimal để 1.5 bị từ chối thay vì bị cắt thành 1, như {@link DocumentLineRequest}. */
    public record Line(
            @NotNull(message = "Vui lòng chọn SKU")
            Long skuId,

            @NotNull(message = QUANTITY)
            @DecimalMin(value = "0", message = QUANTITY)
            @Digits(integer = 7, fraction = 0, message = QUANTITY)
            BigDecimal receivedQuantity,

            LossReason lossReason,

            @Size(max = 200, message = "Ghi chú hao hụt tối đa 200 ký tự")
            String lossNote) {

        static final String QUANTITY = "Số thực nhận là số nguyên từ 0 đến số đã chuyển";

        public Line {
            lossNote = lossNote == null || lossNote.isBlank() ? null : lossNote.strip();
        }
    }
}
