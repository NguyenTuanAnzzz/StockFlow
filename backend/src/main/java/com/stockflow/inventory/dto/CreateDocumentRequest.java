package com.stockflow.inventory.dto;

import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Body của POST /api/stock-documents (data-model.md stock_document.note, stock_document.document_date).
 * Quy tắc cần nhiều trường hoặc cần database (loại khớp phiếu, nhà cung cấp, trùng SKU) kiểm ở StockDocumentService.
 */
public record CreateDocumentRequest(
        @NotNull(message = "Thiếu loại phiếu")
        DocumentKind kind,

        @NotNull(message = "Vui lòng chọn loại nhập hoặc lý do xuất")
        DocumentReason reason,

        @NotNull(message = "Vui lòng chọn kho")
        Long warehouseId,

        Long supplierId,

        /* Bỏ trống thì là hôm nay theo giờ Việt Nam (FR-009). */
        LocalDate documentDate,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @NotNull(message = "Thiếu danh sách dòng hàng")
        @Size(max = 200, message = "Phiếu có tối đa 200 dòng")
        List<@NotNull(message = "Dòng hàng không được trống") @Valid DocumentLineRequest> lines) {

    public CreateDocumentRequest {
        note = note == null || note.isBlank() ? null : note.strip();
    }
}
