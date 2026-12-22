package com.stockflow.inventory.dto;

import com.stockflow.common.persistence.UserRef;
import com.stockflow.inventory.domain.TransferStatus;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Một dòng trong danh sách phiếu chuyển (contracts/stock-transfers-api.md TransferSummary).
 *
 * @param lossTotal tổng hao hụt; 0 khi chưa nhận hoặc nhận đủ
 */
public record TransferSummary(Long id, String code, TransferStatus status, WarehouseRef fromWarehouse,
        WarehouseRef toWarehouse, LocalDate documentDate, long lineCount, long lossTotal,
        UserRef createdBy, Instant createdAt, Instant shippedAt, Instant receivedAt) {
}
