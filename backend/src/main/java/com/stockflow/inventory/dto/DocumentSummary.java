package com.stockflow.inventory.dto;

import com.stockflow.common.persistence.UserRef;
import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.DocumentStatus;
import java.time.Instant;
import java.time.LocalDate;

/** Một dòng trong danh sách phiếu (contracts/stock-documents-api.md DocumentSummary). */
public record DocumentSummary(Long id, String code, DocumentKind kind, DocumentReason reason, DocumentStatus status,
        WarehouseRef warehouse, SupplierRef supplier, LocalDate documentDate, long lineCount,
        UserRef createdBy, Instant createdAt, UserRef confirmedBy, Instant confirmedAt) {
}
