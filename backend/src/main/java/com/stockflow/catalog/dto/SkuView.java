package com.stockflow.catalog.dto;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.common.persistence.UserRef;
import java.time.Instant;

/** SkuView trong contract. usable: dùng được cho chứng từ mới; used: đã có chứng từ, khóa mã và đơn vị tính. */
public record SkuView(Long id, Long productId, String productName, String code, String variant, String unit,
        CatalogStatus status, boolean usable, boolean used, Long version,
        UserRef createdBy, Instant createdAt, UserRef updatedBy, Instant updatedAt) {
}
