package com.stockflow.inventory.domain;

import java.util.Set;

/** Loại nhập hoặc lý do xuất (data-model.md stock_document.reason, FR-014, FR-016). */
public enum DocumentReason {

    SUPPLIER(DocumentKind.RECEIPT),
    OPENING(DocumentKind.RECEIPT),
    CUSTOMER(DocumentKind.ISSUE),
    INTERNAL(DocumentKind.ISSUE),
    DAMAGED(DocumentKind.ISSUE),
    OTHER(DocumentKind.ISSUE),
    /** Phiếu bù, ngược chiều phiếu gốc nên có ở cả hai loại. */
    COMPENSATION(DocumentKind.RECEIPT, DocumentKind.ISSUE);

    private final Set<DocumentKind> kinds;

    DocumentReason(DocumentKind... kinds) {
        this.kinds = Set.of(kinds);
    }

    public boolean allowedFor(DocumentKind kind) {
        return kinds.contains(kind);
    }

    /** "Lý do khác" và phiếu bù không nói lên điều gì nếu thiếu ghi chú (FR-017, FR-029). */
    public boolean requiresNote() {
        return this == OTHER || this == COMPENSATION;
    }

    /** COMPENSATION chỉ do hệ thống đặt khi tạo phiếu bù (FR-025). */
    public boolean selectableByStaff() {
        return this != COMPENSATION;
    }
}
