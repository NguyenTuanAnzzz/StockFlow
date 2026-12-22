package com.stockflow.inventory.dto;

import com.stockflow.inventory.domain.DocumentReason;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Body của PATCH /api/stock-documents/{id}: toàn bộ phần sửa được của phiếu (research R10). Không có kind và
 * warehouseId vì hai thứ này không đổi sau khi tạo (FR-006).
 */
public record UpdateDocumentRequest(
        @NotNull(message = "Vui lòng chọn loại nhập hoặc lý do xuất")
        DocumentReason reason,

        Long supplierId,

        @NotNull(message = "Vui lòng chọn ngày")
        LocalDate documentDate,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @NotNull(message = "Thiếu danh sách dòng hàng")
        @Size(max = 200, message = "Phiếu có tối đa 200 dòng")
        List<@NotNull(message = "Dòng hàng không được trống") @Valid DocumentLineRequest> lines,

        @NotNull(message = "Thiếu phiên bản dữ liệu, hãy tải lại trang")
        Long version) {

    public UpdateDocumentRequest {
        note = note == null || note.isBlank() ? null : note.strip();
    }
}
