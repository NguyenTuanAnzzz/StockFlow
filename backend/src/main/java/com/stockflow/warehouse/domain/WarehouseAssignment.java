package com.stockflow.warehouse.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/** Một Quản lý kho hoặc Nhân viên kho được phân vào một kho (FR-006). Không có thuộc tính nào khác để sửa. */
@Entity
@Table(name = "warehouse_assignment")
public class WarehouseAssignment {

    @EmbeddedId
    private WarehouseAssignmentId id;

    @Column(name = "assigned_by", nullable = false, updatable = false)
    private Long assignedBy;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    protected WarehouseAssignment() {
    }

    public WarehouseAssignment(Long warehouseId, Long userId, Long assignedBy, Instant assignedAt) {
        this.id = new WarehouseAssignmentId(warehouseId, userId);
        this.assignedBy = assignedBy;
        this.assignedAt = assignedAt;
    }

    public WarehouseAssignmentId getId() {
        return id;
    }

    public Long getAssignedBy() {
        return assignedBy;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }
}
