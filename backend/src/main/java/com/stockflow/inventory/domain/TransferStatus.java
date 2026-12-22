package com.stockflow.inventory.domain;

/** Trạng thái phiếu chuyển (data-model.md stock_transfer.status). RECEIVED, RETURNED và CANCELLED là trạng thái cuối. */
public enum TransferStatus {
    DRAFT,
    IN_TRANSIT,
    RECEIVED,
    RETURNED,
    CANCELLED
}
