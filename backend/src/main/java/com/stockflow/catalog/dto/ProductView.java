package com.stockflow.catalog.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.common.persistence.UserRef;
import java.time.Instant;
import java.util.List;

/** ProductView trong contract. skus chỉ có ở GET /api/products/{id}; chỗ khác null và không xuất hiện trong JSON. */
public record ProductView(Long id, String name, String description, CatalogStatus status, long skuCount,
        Long version, UserRef createdBy, Instant createdAt, UserRef updatedBy, Instant updatedAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<SkuView> skus) {
}
