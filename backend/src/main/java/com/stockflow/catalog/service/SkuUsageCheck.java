package com.stockflow.catalog.service;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Chỗ cắm cho các tính năng có chứng từ (research R4). SKU đã có chứng từ thì không đổi được mã, đơn vị tính và
 * không xóa được (FR-018, FR-020). SKU đã được khóa để ghi khi hỏi trước lúc sửa hoặc xóa.
 */
public interface SkuUsageCheck {

    boolean isUsed(Long skuId);

    /** Hỏi cho cả danh sách; bean đọc database nên ghi đè để chỉ chạy một truy vấn. */
    default Set<Long> usedAmong(Collection<Long> skuIds) {
        return skuIds.stream().filter(this::isUsed).collect(Collectors.toSet());
    }
}
