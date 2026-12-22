package com.stockflow.inventory.dto;

import com.stockflow.common.persistence.UserRef;
import com.stockflow.inventory.domain.TransferStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Chi tiết một phiếu chuyển (contracts/stock-transfers-api.md TransferView). canShip, canReceive, canReturn chỉ để giao
 * diện hiện đúng nút; server vẫn kiểm lại ở mọi yêu cầu (FR-010). canShip cũng là quyền sửa, hủy, xóa.
 */
public record TransferView(Long id, String code, TransferStatus status, WarehouseRef fromWarehouse,
        WarehouseRef toWarehouse, LocalDate documentDate, String note, String returnReason,
        List<TransferLineView> lines, boolean canShip, boolean canReceive, boolean canReturn, Long version,
        UserRef createdBy, Instant createdAt, UserRef updatedBy, Instant updatedAt,
        UserRef shippedBy, Instant shippedAt, UserRef receivedBy, Instant receivedAt,
        UserRef returnedBy, Instant returnedAt, UserRef cancelledBy, Instant cancelledAt) {
}
