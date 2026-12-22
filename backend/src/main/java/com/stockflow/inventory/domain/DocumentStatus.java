package com.stockflow.inventory.domain;

/** Chỉ đi từ DRAFT sang CONFIRMED hoặc CANCELLED, không quay lại (FR-005). */
public enum DocumentStatus {
    DRAFT,
    CONFIRMED,
    CANCELLED
}
