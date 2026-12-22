package com.stockflow.inventory.dto;

import com.stockflow.inventory.domain.LossReason;

/**
 * @param stockQuantity tồn hiện tại ở kho đi, chỉ có khi phiếu là nháp; null ở trạng thái khác, vì khi đó người của kho
 *     đến cũng xem được phiếu mà không được xem tồn của kho đi (FR-012, FR-016)
 * @param receivedQuantity null cho tới khi nhận hàng
 * @param lossQuantity số chuyển trừ số thực nhận; null cho tới khi nhận hàng
 */
public record TransferLineView(Long skuId, String skuCode, String productName, String variant, String unit,
        boolean usable, int quantity, Long stockQuantity, Integer receivedQuantity, Integer lossQuantity,
        LossReason lossReason, String lossNote) {
}
