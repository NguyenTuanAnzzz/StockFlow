package com.stockflow.warehouse.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/** Khóa ghép của warehouse_assignment (data-model.md, research R8). */
@Embeddable
public class WarehouseAssignmentId implements Serializable {

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    protected WarehouseAssignmentId() {
    }

    public WarehouseAssignmentId(Long warehouseId, Long userId) {
        this.warehouseId = warehouseId;
        this.userId = userId;
    }

    public Long getWarehouseId() {
        return warehouseId;
    }

    public Long getUserId() {
        return userId;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof WarehouseAssignmentId that
                && Objects.equals(warehouseId, that.warehouseId) && Objects.equals(userId, that.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(warehouseId, userId);
    }
}
