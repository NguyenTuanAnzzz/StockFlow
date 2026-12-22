package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.DocumentStatus;
import java.time.Instant;

/** Một dòng thẻ kho ghép với phiếu gốc, đọc bằng một truy vấn. */
public record LedgerRow(Long id, int change, long balanceAfter, Long documentId, String documentCode,
        DocumentKind kind, DocumentStatus status, DocumentReason reason, Long confirmedBy, Instant confirmedAt) {
}
