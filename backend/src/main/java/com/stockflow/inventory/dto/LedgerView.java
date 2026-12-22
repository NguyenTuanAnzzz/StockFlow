package com.stockflow.inventory.dto;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.common.api.PageResponse;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.inventory.domain.DocumentReason;
import java.time.Instant;

/**
 * Thẻ kho của một SKU ở một kho (contracts/stock-documents-api.md "LedgerView").
 *
 * @param openingBalance tồn ngay trước khoảng ngày đã chọn, không phụ thuộc trang đang xem
 * @param closingBalance tồn lúc khoảng ngày kết thúc
 */
public record LedgerView(WarehouseRef warehouse, SkuRef sku, long currentQuantity, long openingBalance,
        long closingBalance, PageResponse<Entry> entries) {

    public record SkuRef(Long id, String code, String productName, String variant, String unit) {

        public static SkuRef of(Sku sku) {
            return new SkuRef(sku.getId(), sku.getCode(), sku.getProduct().getName(), sku.getVariant(), sku.getUnit());
        }
    }

    /**
     * Mỗi dòng đến từ một phiếu: hoặc document cùng reason, hoặc transfer; phần kia là null.
     *
     * @param change dương là nhập, âm là xuất
     */
    public record Entry(Long id, int change, long balanceAfter, DocumentRef document, DocumentReason reason,
            TransferLedgerRef transfer, UserRef confirmedBy, Instant confirmedAt) {
    }
}
