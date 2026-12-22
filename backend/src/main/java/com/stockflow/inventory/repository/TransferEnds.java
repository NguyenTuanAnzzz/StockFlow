package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.TransferStatus;

/** Phần của phiếu chuyển đủ để kiểm quyền, đọc mà không nạp phiếu vào bộ nhớ Hibernate (research R3, R6). */
public record TransferEnds(Long fromWarehouseId, Long toWarehouseId, TransferStatus status) {
}
