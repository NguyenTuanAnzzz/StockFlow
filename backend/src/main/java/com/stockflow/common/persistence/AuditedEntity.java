package com.stockflow.common.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * Năm cột chung của warehouse, product, sku, supplier (data-model.md, research R6, R7).
 * Service gán người làm một cách tường minh từ CurrentUser, không dùng Spring Data Auditing.
 */
@MappedSuperclass
public abstract class AuditedEntity {

    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_by", nullable = false)
    private Long updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Optimistic locking: hai người cùng sửa thì người lưu sau nhận STALE_DATA (FR-028). */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public void markCreated(Long userId, Instant now) {
        this.createdBy = userId;
        this.createdAt = now;
        this.updatedBy = userId;
        this.updatedAt = now;
    }

    public void markUpdated(Long userId, Instant now) {
        this.updatedBy = userId;
        this.updatedAt = now;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
