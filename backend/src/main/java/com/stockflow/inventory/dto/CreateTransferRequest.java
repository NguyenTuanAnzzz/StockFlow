package com.stockflow.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Body của POST /api/stock-transfers (data-model.md stock_transfer.note, stock_transfer.document_date,
 * stock_transfer_line.quantity). Quy tắc cần nhiều trường hoặc cần database kiểm ở TransferService.
 */
public record CreateTransferRequest(
        @NotNull(message = "Vui lòng chọn kho đi")
        Long fromWarehouseId,

        @NotNull(message = "Vui lòng chọn kho đến")
        Long toWarehouseId,

        /* Bỏ trống thì là hôm nay theo giờ Việt Nam. */
        LocalDate documentDate,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @NotNull(message = "Thiếu danh sách dòng hàng")
        @Size(max = 200, message = "Phiếu có tối đa 200 dòng")
        List<@NotNull(message = "Dòng hàng không được trống") @Valid DocumentLineRequest> lines) {

    public CreateTransferRequest {
        note = note == null || note.isBlank() ? null : note.strip();
    }
}
