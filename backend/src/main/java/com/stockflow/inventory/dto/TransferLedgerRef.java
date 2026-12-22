package com.stockflow.inventory.dto;

import com.stockflow.inventory.domain.TransferLeg;

/** Phiếu chuyển sinh ra một dòng thẻ kho. otherWarehouse là kho ở đầu kia, chỉ lộ mã và tên (FR-012, FR-025). */
public record TransferLedgerRef(Long id, String code, TransferLeg leg, WarehouseRef otherWarehouse) {
}
