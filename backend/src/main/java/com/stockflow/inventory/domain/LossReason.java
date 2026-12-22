package com.stockflow.inventory.domain;

/** Lý do kho đến nhận thiếu (FR-018). OTHER bắt buộc có ghi chú. */
public enum LossReason {
    MISSING,
    DAMAGED,
    SHORT_SHIPPED,
    OTHER
}
