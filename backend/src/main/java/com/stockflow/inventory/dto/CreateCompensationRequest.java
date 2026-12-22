package com.stockflow.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Body của POST /api/stock-documents/{id}/compensations. Loại phiếu, kho và lý do do hệ thống đặt theo phiếu gốc
 * (FR-025). Ghi chú bắt buộc kiểm ở DocumentDraftWriter, cùng chỗ với lúc sửa (FR-029).
 */
public record CreateCompensationRequest(
        /* Bỏ trống thì là hôm nay theo giờ Việt Nam (FR-009). */
        LocalDate documentDate,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @NotNull(message = "Thiếu danh sách dòng hàng")
        @Size(max = 200, message = "Phiếu có tối đa 200 dòng")
        List<@NotNull(message = "Dòng hàng không được trống") @Valid DocumentLineRequest> lines) {

    public CreateCompensationRequest {
        note = note == null || note.isBlank() ? null : note.strip();
    }
}
