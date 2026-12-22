package com.stockflow.catalog.service;

/**
 * Chỗ cắm cho các tính năng có chứng từ (research R4). SKU đã có chứng từ thì không đổi được mã, đơn vị tính và
 * không xóa được (FR-018, FR-020). Tính năng 2 chưa có bean nào cài interface này, nên mọi SKU là "chưa dùng".
 */
public interface SkuUsageCheck {

    boolean isUsed(Long skuId);
}
