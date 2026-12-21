package com.stockflow.warehouse.dto;

import com.stockflow.common.persistence.UserRef;
import com.stockflow.warehouse.domain.WarehouseStatus;
import java.time.Instant;

/** WarehouseView trong contracts/warehouse-catalog-api.md. */
public record WarehouseView(
        Long id,
        String code,
        String name,
        String address,
        WarehouseStatus status,
        long memberCount,
        Long version,
        UserRef createdBy,
        Instant createdAt,
        UserRef updatedBy,
        Instant updatedAt) {
}
