package com.stockflow.catalog.dto;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.common.persistence.UserRef;
import java.time.Instant;

/** Nhà cung cấp trả về client (contracts/warehouse-catalog-api.md SupplierView). */
public record SupplierView(
        Long id,
        String name,
        String phone,
        String address,
        CatalogStatus status,
        Long version,
        UserRef createdBy,
        Instant createdAt,
        UserRef updatedBy,
        Instant updatedAt) {
}
