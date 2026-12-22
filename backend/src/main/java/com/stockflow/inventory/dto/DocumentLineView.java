package com.stockflow.inventory.dto;

/**
 * @param stockQuantity tồn hiện tại của SKU ở kho của phiếu, để tham khảo (FR-019)
 * @param originalQuantity số lượng trên phiếu gốc; null nếu không phải phiếu bù
 * @param compensatedQuantity tổng đã bù bởi các phiếu bù đã xác nhận
 */
public record DocumentLineView(Long skuId, String skuCode, String productName, String variant, String unit,
        boolean usable, int quantity, long stockQuantity, Integer originalQuantity, long compensatedQuantity) {
}
