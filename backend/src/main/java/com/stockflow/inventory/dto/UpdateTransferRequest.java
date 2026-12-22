package com.stockflow.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Body của PATCH /api/stock-transfers/{id}: toàn bộ phần sửa được của phiếu nháp (data-model.md stock_transfer.note,
 * stock_transfer.document_date, stock_transfer_line.quantity). Không có fromWarehouseId vì kho đi không đổi sau khi tạo
 * (FR-004).
 */
public record UpdateTransferRequest(
        @NotNull(message = "Vui lòng chọn kho đến")
        Long toWarehouseId,

        @NotNull(message = "Vui lòng chọn ngày")
        LocalDate documentDate,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @NotNull(message = "Thiếu danh sách dòng hàng")
        @Size(max = 200, message = "Phiếu có tối đa 200 dòng")
        List<@NotNull(message = "Dòng hàng không được trống") @Valid DocumentLineRequest> lines,

        @NotNull(message = "Thiếu phiên bản dữ liệu, hãy tải lại trang")
        Long version) {

    public UpdateTransferRequest {
        note = note == null || note.isBlank() ? null : note.strip();
    }
}
