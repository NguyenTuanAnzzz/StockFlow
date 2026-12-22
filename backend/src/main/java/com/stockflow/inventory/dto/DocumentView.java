package com.stockflow.inventory.dto;

import com.stockflow.common.persistence.UserRef;
import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.DocumentStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Chi tiết một phiếu (contracts/stock-documents-api.md DocumentView). */
public record DocumentView(Long id, String code, DocumentKind kind, DocumentReason reason, DocumentStatus status,
        WarehouseRef warehouse, SupplierRef supplier, LocalDate documentDate, String note,
        List<DocumentLineView> lines, DocumentRef compensates, List<DocumentRef> compensations, Long version,
        UserRef createdBy, Instant createdAt, UserRef updatedBy, Instant updatedAt,
        UserRef confirmedBy, Instant confirmedAt, UserRef cancelledBy, Instant cancelledAt) {
}
